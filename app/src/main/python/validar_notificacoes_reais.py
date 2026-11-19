import json
from pathlib import Path
from collections import Counter

from interpretador import interpretar_notificacao


def executar_validacao():

    arquivo = (
            Path.cwd() / "notificacoes_nubank_validacao.jsonl"
    )

    if not arquivo.exists():
        print("ERRO: arquivo de validacao nao encontrado.")
        return

    resultados = []
    identificadores = set()
    repetidos = 0
    vazios = 0
    erros = 0

    with open(arquivo, "r", encoding="utf-16") as f:

        for numero, linha in enumerate(f, start=1):

            if not linha.strip():
                continue

            try:
                notificacao = json.loads(linha)
                identificador = notificacao.get("identificador")

                titulo_atual = notificacao.get("titulo") or ""
                texto_atual = notificacao.get("texto") or ""

                if not titulo_atual.strip() and not texto_atual.strip():
                    vazios += 1

                if identificador:
                    if identificador in identificadores:
                        repetidos += 1
                    else:
                        identificadores.add(identificador)
                titulo = str(notificacao.get("titulo", ""))
                texto = str(notificacao.get("texto", ""))

                conteudo = f"{titulo} {texto}".lower()
                import re

                palavras_seguras = {
                    "pagamento", "recebimento", "receber", "recebeu",
                    "recebido", "recebida", "recebimentos",
                    "pix", "transferencia", "transferência",
                    "transferido", "transferida",
                    "fatura", "cartao", "cartão", "limite",
                    "disponivel", "disponível", "saldo",
                    "compra", "aprovada", "aprovado",
                    "cancelada", "cancelado", "pendente",
                    "realizado", "realizada", "enviado", "enviada",
                    "voce", "você", "seu", "sua", "de", "do",
                    "da", "para", "em", "no", "na", "por",
                    "um", "uma", "foi", "com", "no", "e"
                    "recebemos", "confirmamos",
                    "confirmado", "confirmada",
                    "processado", "processada",
                    "efetuado", "efetuada",
                    "valor", "boleto", "conta",
                    "nubank", "pagamento",
                    "realizado", "realizada",
                    "automatico", "automático",
                    "comprovante", "pago", "paga",
                    "quitado", "quitada",
                    "mensal", "fatura", "vencida",
                    "vence", "hoje", "ontem"
                }

                palavras = re.findall(r"[a-záàâãéêíóôõúç]+", conteudo)

                texto_anonimizado = " ".join(
                    palavra if palavra in palavras_seguras
                    else f"[OUTRO:{len(palavra)}]"
                    for palavra in palavras
                )

                print(f"Texto anonimizado {numero}: {texto_anonimizado}")

                indicadores = {
                "compra": "compra" in conteudo,
                "aprovacao": "aprov" in conteudo,
                "cancelamento": "cancel" in conteudo,
                "limite": "limite" in conteudo,
                "liberacao": "liberad" in conteudo,
                "analise": "analis" in conteudo,
                "pendencia": "pendente" in conteudo,
                "cartao": "cartão" in conteudo or "cartao" in conteudo,
                "transacao": "transação" in conteudo or "transacao" in conteudo,
                "pagamento": "pagamento" in conteudo,
                "gasto": "gast" in conteudo,
                "recebimento": "receb" in conteudo,
                "pix": "pix" in conteudo,
                "fatura": "fatura" in conteudo,
                "saldo": "saldo" in conteudo,
                "compra_aprovada": "aprovada" in conteudo or "aprovado" in conteudo,
                "possui_moeda": "r$" in conteudo,
                "possui_digitos": any(c.isdigit() for c in conteudo),
                "recebeu": "recebeu" in conteudo,
                "recebido": "recebido" in conteudo,
                "recebida": "recebida" in conteudo,
                "pagou": "pagou" in conteudo,
                "enviado": "enviado" in conteudo,
                "enviada": "enviada" in conteudo,
                "transferencia": "transfer" in conteudo,
                "debito": "débito" in conteudo or "debito" in conteudo,
                "credito": "crédito" in conteudo or "credito" in conteudo,
                "fatura_fechada": "fechada" in conteudo,
                "fatura_disponivel": "disponível" in conteudo or "disponivel" in conteudo,
                "vencimento": "vencimento" in conteudo,
                "limite_disponivel": "disponível" in conteudo or "disponivel" in conteudo,
                "pix_recebido": "pix" in conteudo and "receb" in conteudo,
                "pix_enviado": "pix" in conteudo and "envi" in conteudo

                }

                print(
                    f"Diagnostico {numero}: "
                    f"tamanho_titulo={len(titulo)} | "
                    f"tamanho_texto={len(texto)} | "
                    + " | ".join(
                        f"{nome}={'sim' if presente else 'nao'}"
                        for nome, presente in indicadores.items()
                    )
                )

                resultado = interpretar_notificacao(
                    notificacao.get("titulo", ""),
                    notificacao.get("texto", "")
                )

                resultados.append(resultado)

                tem_valor = resultado["valor"] is not None
                tem_estabelecimento = (
                        resultado["estabelecimento"] is not None
                )

                print(
                    f"Registro {numero}: "
                    f"tipo={resultado['tipo']} | "
                    f"status={resultado['status']} | "
                    f"valor_extraido={'sim' if tem_valor else 'nao'} | "
                    f"estabelecimento_extraido="
                    f"{'sim' if tem_estabelecimento else 'nao'}"
                )

            except (json.JSONDecodeError, KeyError, TypeError):
                erros += 1
                print(f"Registro {numero}: erro de leitura")

    print("\n--- RESUMO DA VALIDACAO ---")
    print("Registros interpretados:", len(resultados))
    print("Erros de leitura:", erros)

    print("\nClassificacoes:")

    for tipo, quantidade in Counter(
            r["tipo"] for r in resultados
    ).items():
        print(f"{tipo}: {quantidade}")

    print("\nStatus:")

    for status, quantidade in Counter(
            r["status"] for r in resultados
    ).items():
        print(f"{status}: {quantidade}")

    print("\nVALIDACAO CONCLUIDA!")
    print("Registros vazios:", vazios)
    print("Identificadores repetidos:", repetidos)
    print("Identificadores distintos:", len(identificadores))

if __name__ == "__main__":
    executar_validacao()
