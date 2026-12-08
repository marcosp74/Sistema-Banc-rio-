import unittest
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
CAMINHO_HISTORICO = "notificacoes_nubank.jsonl"
CAMINHO_BANCO = "starcode42.db"
CAMINHO_CONTA = "meu_controle_account.xml"
CAMINHO_PREFERENCIAS = "starcode42_preferences.xml"


class TestRegrasDeBackup(unittest.TestCase):
    def test_backup_legacy_exclui_historico_e_banco_local(self):
        raiz = ET.parse(
            ROOT / "app" / "src" / "main" / "res" / "xml" / "backup_rules.xml"
        ).getroot()

        exclusoes = raiz.findall("exclude")
        self.assertEqual(
            [(item.get("domain"), item.get("path")) for item in exclusoes],
            [
                ("file", CAMINHO_HISTORICO),
                ("database", CAMINHO_BANCO),
                ("sharedpref", CAMINHO_CONTA),
                ("sharedpref", CAMINHO_PREFERENCIAS)
            ]
        )

    def test_manifest_mantem_backup_ativo_e_aponta_para_as_duas_regras(self):
        raiz = ET.parse(
            ROOT / "app" / "src" / "main" / "AndroidManifest.xml"
        ).getroot()
        aplicacao = raiz.find("application")

        self.assertEqual(aplicacao.get("{http://schemas.android.com/apk/res/android}allowBackup"), "true")
        self.assertEqual(aplicacao.get("{http://schemas.android.com/apk/res/android}fullBackupContent"), "@xml/backup_rules")
        self.assertEqual(aplicacao.get("{http://schemas.android.com/apk/res/android}dataExtractionRules"), "@xml/data_extraction_rules")

    def test_regras_android_12_mais_excluem_cloud_e_device_transfer(self):
        raiz = ET.parse(
            ROOT
            / "app"
            / "src"
            / "main"
            / "res"
            / "xml"
            / "data_extraction_rules.xml"
        ).getroot()

        for secao in ("cloud-backup", "device-transfer"):
            with self.subTest(secao=secao):
                exclusao = raiz.find(
                    f"{secao}/exclude[@domain='file'][@path='{CAMINHO_HISTORICO}']"
                )
                self.assertIsNotNone(exclusao)
                for caminho in (CAMINHO_CONTA, CAMINHO_PREFERENCIAS):
                    exclusao = raiz.find(
                        f"{secao}/exclude[@domain='sharedpref'][@path='{caminho}']"
                    )
                    self.assertIsNotNone(exclusao)


if __name__ == "__main__":
    unittest.main(verbosity=2)
