import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "python_runtime")
)

from relatorios import gerar_relatorio_diario_json


class TestRelatorios(unittest.TestCase):
    def setUp(self):
        self.diretorio_temporario = tempfile.TemporaryDirectory()
        self.caminho = Path(self.diretorio_temporario.name) / "teste.jsonl"

    def tearDown(self):
        self.diretorio_temporario.cleanup()

    def gravar(self, registros):
        self.caminho.write_text(
            "".join(json.dumps(item, ensure_ascii=False) + "\n" for item in registros),
            encoding="utf-8"
        )

    def registro(self, identificador, instante, tipo, status, valor, estabelecimento=None):
        return {
            "identificador": identificador,
            "data_recebimento": instante,
            "tipo": tipo,
            "status": status,
            "valor": valor,
            "estabelecimento": estabelecimento
        }

    def relatorio(self, inicio=1000, fim=2000, limite=None):
        resultado = gerar_relatorio_diario_json(
            str(self.caminho), inicio, fim, limite
        )
        return json.loads(resultado)

    def test_soma_apenas_compras_aprovadas_no_intervalo(self):
        self.gravar([
            self.registro("a", 1000, "compra", "aprovada", "25.10", "Loja fictícia"),
            self.registro("b", 1500, "compra", "aprovada", "40.25"),
            self.registro("c", 1600, "compra", "cancelada", "90.00"),
            self.registro("d", 1700, "compra", "pendente", "80.00"),
            self.registro("e", 2000, "compra", "aprovada", "12.00")
        ])

        resultado = self.relatorio(limite="60.00")

        self.assertEqual(resultado["total"], "65.35")
        self.assertEqual(resultado["quantidade"], 2)
        self.assertTrue(resultado["limite_ultrapassado"])
        self.assertEqual(resultado["despesas"][0]["estabelecimento"], "Loja fictícia")

    def test_limite_nao_ultrapassado_e_intervalo_de_data_separado(self):
        self.gravar([
            self.registro("hoje", 1200, "compra", "aprovada", "42.50"),
            self.registro("outra-data", 2500, "compra", "aprovada", "100.00")
        ])

        resultado = self.relatorio(limite="50.00")

        self.assertEqual(resultado["total"], "42.50")
        self.assertFalse(resultado["limite_ultrapassado"])

    def test_credito_debito_e_pagamento_fatura_entram_no_resumo_com_tipo(self):
        self.gravar([
            self.registro("credito", 1100, "compra_credito", "aprovada", "60.00"),
            self.registro("debito", 1200, "compra_debito", "aprovada", "17.90"),
            self.registro("fatura", 1300, "pagamento_fatura", "recebido", "150.00"),
            self.registro("fatura-pendente", 1400, "pagamento_fatura", "pendente", "80.00")
        ])

        resultado = self.relatorio()

        self.assertEqual(resultado["total"], "227.90")
        self.assertEqual(resultado["quantidade"], 3)
        self.assertEqual(
            [item["tipo"] for item in resultado["despesas"]],
            ["compra_credito", "compra_debito", "pagamento_fatura"]
        )

    def test_arquivo_inexistente_retorna_resumo_vazio(self):
        resultado = self.relatorio()

        self.assertEqual(resultado["total"], "0.00")
        self.assertEqual(resultado["quantidade"], 0)
        self.assertEqual(resultado["despesas"], [])

    def test_jsonl_invalido_aborta_sem_expor_linha(self):
        linha_ficticia_invalida = '{linha ficticia invalida}'
        self.caminho.write_text(linha_ficticia_invalida + "\n", encoding="utf-8")

        with self.assertRaises(OSError) as erro:
            self.relatorio()

        self.assertNotIn(linha_ficticia_invalida, str(erro.exception))

    def test_limite_invalido_e_rejeitado(self):
        with self.assertRaises(OSError):
            self.relatorio(limite="NaN")

    def test_relatorio_inclui_localizacao_opcional_sem_alterar_registros_antigos(self):
        antigo = self.registro("antigo", 1100, "compra", "aprovada", "10.00")
        novo = self.registro("novo", 1200, "compra", "aprovada", "20.00")
        novo["localizacao"] = {"latitude": -23.55, "longitude": -46.63}
        self.gravar([antigo, novo])
        resultado = self.relatorio()
        self.assertNotIn("localizacao", resultado["despesas"][0])
        self.assertEqual(resultado["despesas"][1]["localizacao"], novo["localizacao"])


if __name__ == "__main__":
    unittest.main(verbosity=2)
