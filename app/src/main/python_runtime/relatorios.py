"""Consultas de despesas sobre o histórico JSONL do aplicativo."""

import json
import os
from decimal import Decimal, InvalidOperation


_CENTAVO = Decimal("0.01")
_ERRO_HISTORICO = "Histórico de notificações inválido; relatório cancelado."
_STATUS_SAIDA = {
    "compra": {"aprovada"},
    "compra_credito": {"aprovada"},
    "compra_debito": {"aprovada"},
    "pagamento_fatura": {"recebido", "pago"}
}


def _erro_historico():
    raise OSError(_ERRO_HISTORICO) from None


def _ler_valor_monetario(valor):
    if not isinstance(valor, str):
        _erro_historico()

    try:
        decimal = Decimal(valor)
    except InvalidOperation:
        _erro_historico()

    if not decimal.is_finite() or decimal < 0:
        _erro_historico()

    try:
        quantizado = decimal.quantize(_CENTAVO)
    except InvalidOperation:
        _erro_historico()

    if quantizado != decimal:
        _erro_historico()

    return quantizado


def gerar_relatorio_diario_json(
        caminho_arquivo,
        inicio_epoch_ms,
        fim_epoch_ms,
        limite_diario=None
):
    """Retorna saídas aprovadas/confirmadas em um intervalo local.

    O intervalo é semiaberto: início incluído e fim excluído. Os limites são
    calculados pelo Android para respeitar o fuso horário local do dispositivo.
    A função somente lê o histórico e nunca inclui o conteúdo bruto da
    notificação no resultado.
    """
    if (type(inicio_epoch_ms) is not int
            or type(fim_epoch_ms) is not int
            or fim_epoch_ms <= inicio_epoch_ms):
        raise ValueError("Intervalo de relatório inválido.")

    limite = None
    if limite_diario is not None:
        limite = _ler_valor_monetario(str(limite_diario))

    registros = []
    if os.path.exists(caminho_arquivo):
        try:
            arquivo = open(caminho_arquivo, "r", encoding="utf-8")
        except OSError:
            raise

        with arquivo:
            for linha in arquivo:
                if not linha.strip():
                    _erro_historico()

                try:
                    registro = json.loads(linha)
                except json.JSONDecodeError:
                    _erro_historico()

                if not isinstance(registro, dict):
                    _erro_historico()

                identificador = registro.get("identificador")
                instante = registro.get("data_recebimento")
                if (not isinstance(identificador, str)
                        or not identificador
                        or type(instante) is not int):
                    _erro_historico()

                registros.append(registro)

    return gerar_relatorio_registros_json(
        json.dumps(registros, ensure_ascii=False), inicio_epoch_ms,
        fim_epoch_ms, limite_diario
    )


def gerar_relatorio_registros_json(registros_json, inicio_epoch_ms,
                                   fim_epoch_ms, limite_diario=None):
    """Aplica as regras do relatório a uma lista de registros enviada pelo SQLite."""
    if (type(inicio_epoch_ms) is not int or type(fim_epoch_ms) is not int
            or fim_epoch_ms <= inicio_epoch_ms):
        raise ValueError("Intervalo de relatório inválido.")
    try:
        registros = json.loads(registros_json)
    except (TypeError, json.JSONDecodeError):
        _erro_historico()
    if not isinstance(registros, list):
        _erro_historico()
    limite = None if limite_diario is None else _ler_valor_monetario(str(limite_diario))
    total = Decimal("0.00")
    despesas = []
    for registro in registros:
        if not isinstance(registro, dict):
            _erro_historico()
        identificador = registro.get("identificador")
        instante = registro.get("data_recebimento")
        if not isinstance(identificador, str) or not identificador or type(instante) is not int:
            _erro_historico()
        if not inicio_epoch_ms <= instante < fim_epoch_ms:
            continue
        tipo, status = registro.get("tipo"), registro.get("status")
        if not isinstance(tipo, str) or not isinstance(status, str):
            _erro_historico()
        if status not in _STATUS_SAIDA.get(tipo, set()):
            continue
        valor = registro.get("valor")
        if valor is None:
            continue
        valor_decimal = _ler_valor_monetario(valor)
        if valor_decimal == 0:
            continue
        estabelecimento = registro.get("estabelecimento")
        if estabelecimento is not None and not isinstance(estabelecimento, str):
            _erro_historico()
        total += valor_decimal
        item_saida = {"data_recebimento": instante, "tipo": tipo,
                      "valor": format(valor_decimal, ".2f"),
                      "estabelecimento": estabelecimento}
        localizacao = registro.get("localizacao")
        if localizacao is not None:
            if not isinstance(localizacao, dict):
                _erro_historico()
            try:
                latitude, longitude = float(localizacao["latitude"]), float(localizacao["longitude"])
            except (KeyError, TypeError, ValueError):
                _erro_historico()
            if (not -90 <= latitude <= 90 or not -180 <= longitude <= 180
                    or latitude != latitude or longitude != longitude):
                _erro_historico()
            item_saida["localizacao"] = {"latitude": latitude, "longitude": longitude}
        despesas.append(item_saida)
    resultado = {
        "total": format(total, ".2f"),
        "quantidade": len(despesas),
        "despesas": despesas,
        "limite_ultrapassado": limite is not None and total > limite
    }
    return json.dumps(resultado, ensure_ascii=False, allow_nan=False)
