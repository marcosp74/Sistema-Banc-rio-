import re
from decimal import Decimal


def _tipo_compra(texto_minusculo):
    padrao_debito = (
        r"\b(?:no|em|pelo|via)\s+(?:cart[aã]o\s+de\s+)?d[eé]bito\b|"
        r"\bcart[aã]o\s+(?:de\s+)?d[eé]bito\b|"
        r"\bcompra\s+(?:aprovada\s+)?(?:no\s+)?d[eé]bito\b"
    )
    if re.search(padrao_debito, texto_minusculo):
        return "compra_debito"

    padrao_credito = (
        r"\b(?:no|em|pelo|via)\s+(?:cart[aã]o\s+de\s+)?cr[eé]dito\b|"
        r"\bcart[aã]o\s+(?:de\s+)?cr[eé]dito\b|"
        r"\bcompra\s+(?:aprovada\s+)?(?:no\s+)?cr[eé]dito\b"
    )
    if re.search(padrao_credito, texto_minusculo):
        return "compra_credito"
    return "compra"


def _status_pagamento_fatura(texto_minusculo):
    if re.search(
            r"\brecebemos\b.*\bpagamento\b.*\bfatura\b",
            texto_minusculo
    ):
        return "recebido"

    pagamento_confirmado = re.search(
        r"\bpagamento\b.{0,100}\bfatura\b.{0,60}"
        r"\b(?:recebido|pago|paga|efetuado|efetuada|"
        r"realizado|realizada|confirmado|confirmada|aprovado|aprovada)\b",
        texto_minusculo
    )
    fatura_paga = re.search(
        r"\bfatura(?:\s+do\s+cart[aã]o)?\s+"
        r"(?:foi\s+)?(?:paga|quitada|liquidada)\b",
        texto_minusculo
    )
    if pagamento_confirmado or fatura_paga:
        return "pago"
    return None


def interpretar_notificacao(titulo, texto):
    """Classifica notificações sintéticas ou reais sem alterar seu conteúdo."""
    conteudo = f"{titulo or ''} {texto or ''}".strip()
    texto_minusculo = conteudo.lower()

    resultado = {
        "tipo": "nao_identificado",
        "valor": None,
        "estabelecimento": None,
        "status": "nao_identificado"
    }

    if not conteudo:
        return resultado

    padrao_valor = r"R\$\s*([\d.]+,\d{2})"
    valores = re.findall(padrao_valor, conteudo)
    if valores:
        valor_texto = valores[0]
        valor_normalizado = valor_texto.replace(".", "").replace(",", ".")
        resultado["valor"] = str(Decimal(valor_normalizado))

    status_fatura = _status_pagamento_fatura(texto_minusculo)
    if status_fatura:
        resultado["tipo"] = "pagamento_fatura"
        resultado["status"] = status_fatura
    elif "limite" in texto_minusculo and "liberad" in texto_minusculo:
        resultado["tipo"] = "liberacao_limite"
        resultado["status"] = "processamento"
    elif re.search(r"\bcancelad[oa]s?\b", texto_minusculo):
        resultado["tipo"] = _tipo_compra(texto_minusculo)
        resultado["status"] = "cancelada"
    elif re.search(
            r"\bem an[aá]lise\b|\bpendente\b",
            texto_minusculo
    ):
        resultado["tipo"] = _tipo_compra(texto_minusculo)
        resultado["status"] = "pendente"
    elif re.search(
            r"\bcompra\b.{0,80}\b(?:n[aã]o|nao)\s+(?:foi\s+)?"
            r"(?:realizada|efetuada|conclu[ií]da)\b",
            texto_minusculo
    ):
        resultado["tipo"] = _tipo_compra(texto_minusculo)
        resultado["status"] = "nao_confirmada"
    elif re.search(
            r"\bcompra\b.{0,80}\b(?:realizada|efetuada|"
            r"conclu[ií]da)\b",
            texto_minusculo
    ):
        resultado["tipo"] = _tipo_compra(texto_minusculo)
        resultado["status"] = "aprovada"
    elif re.search(r"\baprovad[oa]s?\b", texto_minusculo):
        resultado["tipo"] = _tipo_compra(texto_minusculo)
        resultado["status"] = "aprovada"
    elif re.search(r"\bseu pagamento no valor de\b", texto_minusculo):
        resultado["tipo"] = _tipo_compra(texto_minusculo)
        resultado["status"] = "nao_confirmada"
    elif "compra" in texto_minusculo:
        resultado["tipo"] = _tipo_compra(texto_minusculo)
        resultado["status"] = "nao_confirmada"

    padrao_estabelecimento = (
        r"\b(?:aprovada|aprovado)"
        r"(?:\s+no\s+(?:cr[eé]dito|d[eé]bito))?\s+em\s+"
        r"(.+?)"
        r"(?=\s+(?:para|no seu cart[aã]o|com final|foi|no valor)|[.,;]|$)"
    )
    estabelecimento = re.search(
        padrao_estabelecimento,
        conteudo,
        re.IGNORECASE
    )
    if estabelecimento:
        resultado["estabelecimento"] = estabelecimento.group(1).strip()

    return resultado


def eh_compra_aprovada(titulo, texto):
    resultado = interpretar_notificacao(titulo, texto)
    return (resultado.get("status") == "aprovada"
            and resultado.get("tipo") in {"compra", "compra_credito", "compra_debito"})


def eh_movimentacao_confirmada(titulo, texto):
    """Indica movimentações confirmadas sem depender de um valor monetário."""
    resultado = interpretar_notificacao(titulo, texto)
    situacoes_confirmadas = {
        "compra": {"aprovada"},
        "compra_credito": {"aprovada"},
        "compra_debito": {"aprovada"},
        "pagamento_fatura": {"recebido", "pago"}
    }
    if resultado.get("status") in situacoes_confirmadas.get(
            resultado.get("tipo"), set()):
        return True

    conteudo = f"{titulo or ''} {texto or ''}".lower()
    if re.search(r"\b(?:cancelad[oa]s?|pendente|em an[aá]lise|n[aã]o realizado)\b", conteudo):
        return False
    tipo_movimento = re.search(
        r"\b(?:pix|transfer[eê]ncia|ted|doc|saque|dep[oó]sito)\b", conteudo
    )
    movimento_confirmado = re.search(
        r"\b(?:enviad[oa]|recebid[oa]|realizad[oa]|conclu[ií]d[oa]|"
        r"efetuad[oa]|confirmad[oa]|aprovad[oa]|feito|feita|"
        r"creditad[oa]|debitad[oa]|fez|enviou|recebeu|transferiu|"
        r"sacou|depositou)\b",
        conteudo
    )
    return bool(tipo_movimento and movimento_confirmado)
