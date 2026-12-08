import json
import logging
import os
import tempfile
import threading

_lock = threading.Lock()
_logger = logging.getLogger(__name__)

_CLASSIFICACAO_FALLBACK = {
    "tipo": "nao_identificado",
    "valor": None,
    "estabelecimento": None,
    "status": "nao_identificado"
}

_TIPOS_CLASSIFICACAO = {
    "tipo": (str,),
    "status": (str,),
    "valor": (str, type(None)),
    "estabelecimento": (str, type(None))
}


def _validar_classificacao(dados_interpretados):
    if not isinstance(dados_interpretados, dict):
        raise TypeError("O interpretador deve retornar um dicionário.")

    json.dumps(dados_interpretados, ensure_ascii=False, allow_nan=False)

    if set(dados_interpretados) != set(_CLASSIFICACAO_FALLBACK):
        raise ValueError("O interpretador retornou campos inesperados.")

    classificacao = {
        campo: dados_interpretados[campo]
        for campo in _CLASSIFICACAO_FALLBACK
    }

    for campo, tipos_esperados in _TIPOS_CLASSIFICACAO.items():
        if type(classificacao[campo]) not in tipos_esperados:
            raise TypeError("O interpretador retornou um tipo inválido.")

    return classificacao


def receber_notificacao(
        pacote,
        titulo,
        texto,
        data_recebimento,
        identificador,
        caminho_arquivo,
        localizacao_json=None
):
    """
    Armazena uma notificação ou atualiza seu registro
    caso o identificador já exista.
    """

    registro = {
        "pacote": str(pacote),
        "titulo": str(titulo or ""),
        "texto": str(texto or ""),
        "data_recebimento": int(data_recebimento),
        "identificador": str(identificador)
    }

    # Interpreta a notificação sem alterar os dados originais.
    try:
        from interpretador import interpretar_notificacao

        dados_interpretados = interpretar_notificacao(
            registro["titulo"],
            registro["texto"]
        )
        classificacao = _validar_classificacao(dados_interpretados)
    except Exception:
        _logger.warning(
            "Falha no interpretador; aplicada classificação de fallback."
        )
        classificacao = _CLASSIFICACAO_FALLBACK.copy()

    registro.update(classificacao)

    # A localização é guardada somente para compras aprovadas e em formato
    # reduzido; nenhum dado de posição é associado a outros tipos de aviso.
    if (classificacao["tipo"] in {"compra", "compra_credito", "compra_debito"}
            and classificacao["status"] == "aprovada" and localizacao_json):
        try:
            localizacao = json.loads(localizacao_json)
            latitude = float(localizacao["latitude"])
            longitude = float(localizacao["longitude"])
            precisao = float(localizacao["precisao"])
            if (set(localizacao) == {"latitude", "longitude", "precisao"}
                    and all(map(lambda n: n == n and abs(n) != float("inf"),
                                (latitude, longitude, precisao)))
                    and -90 <= latitude <= 90 and -180 <= longitude <= 180
                    and 0 <= precisao <= 10000):
                registro["localizacao"] = {
                    "latitude": latitude, "longitude": longitude,
                    "precisao": precisao
                }
        except (TypeError, ValueError, KeyError, json.JSONDecodeError):
            pass

    with _lock:
        registros = {}

        # Carrega os registros já existentes.
        if os.path.exists(caminho_arquivo):
            with open(caminho_arquivo, "r", encoding="utf-8") as arquivo:
                for linha in arquivo:
                    if not linha.strip():
                        raise OSError(
                            "Histórico de notificações inválido; atualização cancelada."
                        ) from None

                    try:
                        item = json.loads(linha)
                    except json.JSONDecodeError:
                        raise OSError(
                            "Histórico de notificações inválido; atualização cancelada."
                        ) from None

                    if not isinstance(item, dict):
                        raise OSError(
                            "Histórico de notificações inválido; atualização cancelada."
                        ) from None

                    chave = item.get("identificador")
                    if not isinstance(chave, str) or not chave:
                        raise OSError(
                            "Histórico de notificações inválido; atualização cancelada."
                        ) from None

                    registros[chave] = item

        # Adiciona ou substitui pelo identificador.
        registros[registro["identificador"]] = registro

        # Grava primeiro em arquivo temporário.
        pasta = os.path.dirname(caminho_arquivo)

        fd, temporario = tempfile.mkstemp(
            dir=pasta,
            prefix="notificacoes_",
            suffix=".tmp"
        )

        try:
            with os.fdopen(fd, "w", encoding="utf-8") as arquivo:
                for item in registros.values():
                    json.dump(item, arquivo, ensure_ascii=False)
                    arquivo.write("\n")

                arquivo.flush()
                os.fsync(arquivo.fileno())

            # Substitui o arquivo anterior.
            os.replace(temporario, caminho_arquivo)

        finally:
            if os.path.exists(temporario):
                os.remove(temporario)

    return "Notificação armazenada ou atualizada com sucesso!"


def preparar_registro_notificacao(
        pacote, titulo, texto, data_recebimento, identificador,
        localizacao_json=None
):
    """Classifica e devolve um registro JSON sem gravar em arquivo."""
    registro = {
        "pacote": str(pacote),
        "titulo": str(titulo or ""),
        "texto": str(texto or ""),
        "data_recebimento": int(data_recebimento),
        "identificador": str(identificador)
    }
    try:
        from interpretador import interpretar_notificacao
        classificacao = _validar_classificacao(
            interpretar_notificacao(registro["titulo"], registro["texto"])
        )
    except Exception:
        _logger.warning("Falha no interpretador; aplicada classificação de fallback.")
        classificacao = _CLASSIFICACAO_FALLBACK.copy()
    registro.update(classificacao)

    if (classificacao["tipo"] in {"compra", "compra_credito", "compra_debito"}
            and classificacao["status"] == "aprovada" and localizacao_json):
        try:
            localizacao = json.loads(localizacao_json)
            latitude = float(localizacao["latitude"])
            longitude = float(localizacao["longitude"])
            precisao = float(localizacao["precisao"])
            if (set(localizacao) == {"latitude", "longitude", "precisao"}
                    and all(map(lambda n: n == n and abs(n) != float("inf"),
                                (latitude, longitude, precisao)))
                    and -90 <= latitude <= 90 and -180 <= longitude <= 180
                    and 0 <= precisao <= 10000):
                registro["localizacao"] = {
                    "latitude": latitude, "longitude": longitude,
                    "precisao": precisao
                }
        except (TypeError, ValueError, KeyError, json.JSONDecodeError):
            pass
    return json.dumps(registro, ensure_ascii=False, allow_nan=False)
