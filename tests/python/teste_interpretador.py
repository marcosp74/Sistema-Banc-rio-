import sys
from pathlib import Path

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "python_runtime")
)

from interpretador import eh_movimentacao_confirmada, interpretar_notificacao


def executar_testes():

    casos = [
        {
            "nome": "Compra aprovada",
            "titulo": "Compra aprovada",
            "texto": "Compra de R$ 125,90 aprovada em MERCADO EXEMPLO",
            "tipo": "compra",
            "status": "aprovada",
            "valor": "125.90",
            "estabelecimento": "MERCADO EXEMPLO"
        },
        {
            "nome": "Compra cancelada",
            "titulo": "Compra cancelada",
            "texto": "Compra de R$ 89,90 foi cancelada",
            "tipo": "compra",
            "status": "cancelada",
            "valor": "89.90",
            "estabelecimento": None
        },
        {
            "nome": "Liberação de limite",
            "titulo": "Limite liberado",
            "texto": "Limite da compra de R$ 50,00 foi liberado",
            "tipo": "liberacao_limite",
            "status": "processamento",
            "valor": "50.00",
            "estabelecimento": None
        },
        {
            "nome": "Notificação sem valor",
            "titulo": "Compra aprovada",
            "texto": "Compra aprovada em LOJA EXEMPLO",
            "tipo": "compra",
            "status": "aprovada",
            "valor": None,
            "estabelecimento": "LOJA EXEMPLO"
        },
        {
            "nome": "Compra em análise",
            "titulo": "Compra em análise",
            "texto": "Compra de R$ 75,00 em análise",
            "tipo": "compra",
            "status": "pendente",
            "valor": "75.00",
            "estabelecimento": None
        },
        {
            "nome": "Valor com milhar",
            "titulo": "Compra aprovada",
            "texto": "Compra de R$ 1.250,90 aprovada",
            "tipo": "compra",
            "status": "aprovada",
            "valor": "1250.90",
            "estabelecimento": None
        },
        {
            "nome": "Estabelecimento iFood",
            "titulo": "Compra aprovada",
            "texto": "Compra de R$ 45,90 aprovada em iFood",
            "tipo": "compra",
            "status": "aprovada",
            "valor": "45.90",
            "estabelecimento": "iFood"
        },
        {
            "nome": "Estabelecimento Uber",
            "titulo": "Compra aprovada",
            "texto": "Compra de R$ 32,50 aprovada em UBER",
            "tipo": "compra",
            "status": "aprovada",
            "valor": "32.50",
            "estabelecimento": "UBER"
        },

        {
            "nome": "Compra de valor elevado",
            "titulo": "Compra aprovada",
            "texto": "Compra de R$ 1.250,90 aprovada em LOJA EXEMPLO",
            "tipo": "compra",
            "status": "aprovada",
            "valor": "1250.90",
            "estabelecimento": "LOJA EXEMPLO"
        },
        {
            "nome": "Estabelecimento com nome composto",
            "titulo": "Compra aprovada",
            "texto": "Compra de R$ 180,00 aprovada em POSTO IPIRANGA",
            "tipo": "compra",
            "status": "aprovada",
            "valor": "180.00",
            "estabelecimento": "POSTO IPIRANGA"
        },
        {
            "nome": "Notificação com dois valores",
            "titulo": "Compra aprovada",
            "texto": "Compra aprovada em MERCADO EXEMPLO no valor de R$ 80,00. Limite disponível: R$ 1.200,00",
            "tipo": "compra",
            "status": "aprovada",
            "valor": "80.00",
            "estabelecimento": "MERCADO EXEMPLO"
        },
        {
            "nome": "Compra aguardando confirmação",
            "titulo": "Confirme sua compra",
            "texto": "Você está fazendo uma compra de R$ 80,00? Para continuar, abra o App e confirme as informações.",
            "tipo": "compra",
            "status": "nao_confirmada",
            "valor": "80.00",
            "estabelecimento": None
        },
        {
            "nome": "Pagamento de fatura recebido",
            "titulo": "Pagamento recebido",
            "texto": "Recebemos o pagamento da fatura do seu cartão",
            "tipo": "pagamento_fatura",
            "status": "recebido",
            "valor": None,
            "estabelecimento": None
        },
        {
            "nome": "Pagamento associado a compra",
            "titulo": "Nubank",
            "texto": "Seu pagamento no valor de R$ 125,90",
            "tipo": "compra",
            "status": "nao_confirmada",
            "valor": "125.90",
            "estabelecimento": None
        },
        {
            "nome": "Compra aprovada no crédito",
            "titulo": "Compra aprovada no crédito",
            "texto": "Compra de R$ 60,00 aprovada no crédito em LOJA TESTE",
            "tipo": "compra_credito",
            "status": "aprovada",
            "valor": "60.00",
            "estabelecimento": "LOJA TESTE"
        },
        {
            "nome": "Compra aprovada no débito",
            "titulo": "Compra aprovada no débito",
            "texto": "Compra de R$ 17,90 aprovada no débito em FARMACIA TESTE",
            "tipo": "compra_debito",
            "status": "aprovada",
            "valor": "17.90",
            "estabelecimento": "FARMACIA TESTE"
        },
        {
            "nome": "Pagamento confirmado de fatura",
            "titulo": "Pagamento da fatura confirmado",
            "texto": "Pagamento da fatura confirmado no valor de R$ 150,00",
            "tipo": "pagamento_fatura",
            "status": "pago",
            "valor": "150.00",
            "estabelecimento": None
        },
        {
            "nome": "Fatura disponível não é pagamento realizado",
            "titulo": "Fatura disponível",
            "texto": "Fatura disponível para pagamento de R$ 200,00",
            "tipo": "nao_identificado",
            "status": "nao_identificado",
            "valor": "200.00",
            "estabelecimento": None
        },
        {
            "nome": "Compra realizada confirmada",
            "titulo": "Compra realizada",
            "texto": "Compra realizada no valor de R$ 12,00",
            "tipo": "compra",
            "status": "aprovada",
            "valor": "12.00",
            "estabelecimento": None
        },
        {
            "nome": "Compra realizada no crédito sem acento",
            "titulo": "Compra no credito realizada",
            "texto": "Compra no credito realizada no valor de R$ 25,00",
            "tipo": "compra_credito",
            "status": "aprovada",
            "valor": "25.00",
            "estabelecimento": None
        },
        {
            "nome": "Compra realizada no débito sem acento",
            "titulo": "Compra no debito realizada",
            "texto": "Compra no debito realizada no valor de R$ 2,00",
            "tipo": "compra_debito",
            "status": "aprovada",
            "valor": "2.00",
            "estabelecimento": None
        },
        {
            "nome": "Compra explicitamente não realizada",
            "titulo": "Compra não realizada",
            "texto": "A compra não foi realizada; confirme no aplicativo",
            "tipo": "compra",
            "status": "nao_confirmada",
            "valor": None,
            "estabelecimento": None
        }

    ]

    for caso in casos:

        resultado = interpretar_notificacao(
            caso["titulo"],
            caso["texto"]
        )

        assert resultado["tipo"] == caso["tipo"], caso["nome"]
        assert resultado["status"] == caso["status"], caso["nome"]
        assert resultado["valor"] == caso["valor"], caso["nome"]
        assert (
                resultado["estabelecimento"] == caso["estabelecimento"]
        ), caso["nome"]

        print("APROVADO:", caso["nome"])

    assert eh_movimentacao_confirmada("Compra aprovada", "Compra aprovada em LOJA EXEMPLO")
    assert eh_movimentacao_confirmada(
        "Pagamento recebido", "Recebemos o pagamento da fatura"
    )
    assert eh_movimentacao_confirmada("Pix enviado", "Pix enviado para DESTINO")
    assert not eh_movimentacao_confirmada("Compra em análise", "Compra de R$ 10,00 em análise")
    assert not eh_movimentacao_confirmada("Compra cancelada", "Compra de R$ 10,00 cancelada")
    assert not eh_movimentacao_confirmada("Pix pendente", "Pix pendente de confirmação")
    print("APROVADO: alertas consideram movimentações confirmadas sem valor")

    print("TODOS OS TESTES FORAM APROVADOS!")


if __name__ == "__main__":
    executar_testes()
