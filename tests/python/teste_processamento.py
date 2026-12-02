import builtins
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


class TestReceberNotificacao(unittest.TestCase):
    def setUp(self):
        self.diretorio_temporario = tempfile.TemporaryDirectory()
        self.caminho_arquivo = Path(self.diretorio_temporario.name) / "teste.jsonl"

    def tearDown(self):
        self.diretorio_temporario.cleanup()

    def receber(self, titulo, texto, identificador="id-ficticio-1", data=1000, localizacao=None):
        return processamento.receber_notificacao(
            "com.nu.production",
            titulo,
            texto,
            data,
            identificador,
            str(self.caminho_arquivo),
            json.dumps(localizacao) if localizacao is not None else None
        )

    def ler_registros(self):
        with self.caminho_arquivo.open("r", encoding="utf-8") as arquivo:
            return [json.loads(linha) for linha in arquivo if linha.strip()]

    def test_linha_json_invalida_preserva_arquivo_e_aborta_atualizacao(self):
        linha_invalida = b'{linha ficticia invalida com dado sensivel de teste'
        conteudo_original = (
            b'{"identificador":"registro-valido","titulo":"Titulo ficticio"}\n'
            + linha_invalida
            + b"\n"
        )
        self.caminho_arquivo.write_bytes(conteudo_original)

        with patch.object(processamento.os, "replace") as substituir:
            with self.assertRaises(OSError) as erro:
                self.receber(
                    "Novo titulo ficticio",
                    "Novo texto ficticio",
                    identificador="novo-identificador"
                )

        substituir.assert_not_called()
        self.assertEqual(self.caminho_arquivo.read_bytes(), conteudo_original)
        self.assertNotIn(linha_invalida.decode("utf-8"), str(erro.exception))
        self.assertEqual(
            list(Path(self.diretorio_temporario.name).iterdir()),
            [self.caminho_arquivo]
        )

    def test_linhas_json_validas_sao_preservadas_ao_adicionar_registro(self):
        registro_existente = {
            "identificador": "registro-existente",
            "pacote": "com.nu.production",
            "titulo": "Titulo ficticio existente",
            "texto": "Texto ficticio existente",
            "data_recebimento": 900,
            "tipo": "nao_identificado",
            "valor": None,
            "estabelecimento": None,
            "status": "nao_identificado"
        }
        self.caminho_arquivo.write_text(
            json.dumps(registro_existente, ensure_ascii=False) + "\n",
            encoding="utf-8"
        )

        self.receber(
            "Novo titulo ficticio",
            "Novo texto ficticio",
            identificador="novo-identificador"
        )

        registros = self.ler_registros()
        self.assertEqual(len(registros), 2)
        self.assertEqual(registros[0], registro_existente)
        self.assertEqual(registros[1]["identificador"], "novo-identificador")

    def assert_campos_originais(self, registro, titulo, texto, identificador):
        self.assertEqual(registro["pacote"], "com.nu.production")
        self.assertEqual(registro["titulo"], titulo)
        self.assertEqual(registro["texto"], texto)
        self.assertEqual(registro["data_recebimento"], 1000)
        self.assertEqual(registro["identificador"], identificador)
        self.assertEqual(registro["tipo"], "nao_identificado")
        self.assertEqual(registro["valor"], None)
        self.assertEqual(registro["estabelecimento"], None)
        self.assertEqual(registro["status"], "nao_identificado")

    def test_texto_vazio_recebe_classificacao_padrao(self):
        self.receber("", "")

        registro = self.ler_registros()[0]
        self.assertEqual(registro["titulo"], "")
        self.assertEqual(registro["texto"], "")
        self.assertEqual(registro["tipo"], "nao_identificado")
        self.assertEqual(registro["status"], "nao_identificado")

    def test_texto_desconhecido_e_preservado_com_fallback_do_interpretador(self):
        titulo = "Aviso de teste"
        texto = "Evento ficticio sem regra conhecida"

        self.receber(titulo, texto)

        registro = self.ler_registros()[0]
        self.assertEqual(registro["titulo"], titulo)
        self.assertEqual(registro["texto"], texto)
        self.assertEqual(registro["tipo"], "nao_identificado")
        self.assertEqual(registro["status"], "nao_identificado")

    def test_caracteres_especiais_sao_preservados(self):
        titulo = "Alerta ñ 漢字 🌟"
        texto = 'ação & <teste> "aspas" — fim'

        self.receber(titulo, texto)

        registro = self.ler_registros()[0]
        self.assertEqual(registro["titulo"], titulo)
        self.assertEqual(registro["texto"], texto)

    def test_excecao_simulada_usa_fallback_sem_expor_detalhes_no_log(self):
        detalhe_simulado = "detalhe ficticio que nao deve ir ao log"

        with self.assertLogs("processamento", level="WARNING") as capturado:
            with patch(
                    "interpretador.interpretar_notificacao",
                    side_effect=RuntimeError(detalhe_simulado)
            ):
                self.receber("Titulo ficticio", "Texto ficticio")

        log = "\n".join(capturado.output)
        self.assertIn("classificação de fallback", log)
        self.assertNotIn(detalhe_simulado, log)

    def test_notificacao_original_e_armazenada_mesmo_com_excecao(self):
        titulo = "Titulo original ficticio"
        texto = "Texto original ficticio com caracteres: ç & 🌱"

        with patch(
                "interpretador.interpretar_notificacao",
                side_effect=ValueError("falha simulada")
        ):
            self.receber(titulo, texto, identificador="id-original")

        registro = self.ler_registros()[0]
        self.assert_campos_originais(
            registro,
            titulo,
            texto,
            "id-original"
        )

    def test_falha_de_importacao_preserva_notificacao_original(self):
        titulo = "Titulo importacao ficticio"
        texto = "Texto importacao ficticio"
        importar = builtins.__import__

        def importar_com_falha(nome, *args, **kwargs):
            if nome == "interpretador":
                raise ImportError("falha ficticia de importacao")
            return importar(nome, *args, **kwargs)

        with patch("builtins.__import__", side_effect=importar_com_falha):
            self.receber(titulo, texto, identificador="id-importacao")

        registro = self.ler_registros()[0]
        self.assert_campos_originais(
            registro,
            titulo,
            texto,
            "id-importacao"
        )

    def test_retorno_com_tipo_invalido_usa_fallback_e_preserva_originais(self):
        titulo = "Titulo tipo invalido"
        texto = "Texto tipo invalido"
        resultado_invalido = {
            "tipo": 42,
            "status": "aprovada",
            "valor": None,
            "estabelecimento": None
        }

        with patch(
                "interpretador.interpretar_notificacao",
                return_value=resultado_invalido
        ):
            self.receber(titulo, texto, identificador="id-tipo-invalido")

        registro = self.ler_registros()[0]
        self.assert_campos_originais(
            registro,
            titulo,
            texto,
            "id-tipo-invalido"
        )

    def test_retorno_nao_serializavel_usa_fallback_e_preserva_originais(self):
        titulo = "Titulo serializacao ficticio"
        texto = "Texto serializacao ficticio"
        resultado_nao_serializavel = {
            "tipo": "compra",
            "status": "aprovada",
            "valor": object(),
            "estabelecimento": None
        }

        with patch(
                "interpretador.interpretar_notificacao",
                return_value=resultado_nao_serializavel
        ):
            self.receber(titulo, texto, identificador="id-serializacao")

        registro = self.ler_registros()[0]
        self.assert_campos_originais(
            registro,
            titulo,
            texto,
            "id-serializacao"
        )

    def test_falha_de_gravacao_e_propaga_e_remove_temporario(self):
        with patch.object(
                processamento.os,
                "replace",
                side_effect=OSError("falha ficticia de armazenamento")
        ):
            with self.assertRaises(OSError):
                self.receber("Titulo armazenamento", "Texto armazenamento")

        self.assertEqual(list(Path(self.diretorio_temporario.name).iterdir()), [])

    def test_mesmo_identificador_atualiza_sem_duplicar(self):
        self.receber("Titulo inicial", "Texto inicial", data=1000)
        self.receber("Titulo atualizado", "Texto atualizado", data=2000)

        registros = self.ler_registros()
        self.assertEqual(len(registros), 1)
        self.assertEqual(registros[0]["titulo"], "Titulo atualizado")
        self.assertEqual(registros[0]["texto"], "Texto atualizado")
        self.assertEqual(registros[0]["data_recebimento"], 2000)
        self.assertEqual(registros[0]["identificador"], "id-ficticio-1")

    def test_localizacao_e_guardada_somente_para_compra_aprovada(self):
        localizacao = {"latitude": -23.55, "longitude": -46.63, "precisao": 25}
        self.receber("Compra aprovada", "Compra aprovada no valor de R$ 12,00",
                     identificador="compra-aprovada", localizacao=localizacao)
        self.receber("Compra recusada", "Compra não realizada no valor de R$ 12,00",
                     identificador="compra-recusada", localizacao=localizacao)
        registros = self.ler_registros()
        self.assertEqual(registros[0]["localizacao"], localizacao)
        self.assertNotIn("localizacao", registros[1])


if __name__ == "__main__":
    unittest.main(verbosity=2)
