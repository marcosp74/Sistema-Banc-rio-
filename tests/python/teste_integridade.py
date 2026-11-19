import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "python_runtime")
)

import processamento


class TestIntegridadeDoHistorico(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.path = Path(self.temp.name) / "synthetic.jsonl"

    def tearDown(self):
        self.temp.cleanup()

    def processar(self):
        return processamento.receber_notificacao(
            "com.nu.production",
            "Aviso fictício",
            "Texto sintético de teste",
            1_700_000_000_000,
            "synthetic-notification-id",
            str(self.path)
        )

    def test_arquivo_vazio_recebe_primeiro_registro(self):
        self.path.write_bytes(b"")

        self.processar()

        rows = [json.loads(line) for line in self.path.read_text(encoding="utf-8").splitlines()]
        self.assertEqual(len(rows), 1)
        self.assertEqual(rows[0]["identificador"], "synthetic-notification-id")

    def test_linha_vazia_interrompe_sem_substituir(self):
        original = b"\n"
        self.path.write_bytes(original)

        with patch.object(processamento.os, "replace") as replace:
            with self.assertRaises(OSError):
                self.processar()

        replace.assert_not_called()
        self.assertEqual(self.path.read_bytes(), original)

    def test_registro_sem_identificador_interrompe_sem_substituir(self):
        original = b'{"titulo":"titulo ficticio"}\n'
        self.path.write_bytes(original)

        with patch.object(processamento.os, "replace") as replace:
            with self.assertRaises(OSError):
                self.processar()

        replace.assert_not_called()
        self.assertEqual(self.path.read_bytes(), original)


if __name__ == "__main__":
    unittest.main(verbosity=2)
