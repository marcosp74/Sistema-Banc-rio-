# Ativar a sincronização Android com o Supabase

O app continua salvando no SQLite do aparelho. A sincronização é opcional e envia somente lançamentos novos, depois que a opção é ativada em **Conta e acesso**. O título e o texto originais das notificações e o histórico antigo não são enviados.

## 1. Permitir contas anônimas de demonstração

No painel Supabase, abra **Authentication** e procure as opções de provedores/login. Ative **Anonymous sign-ins**. O app usa uma conta anônima do Supabase em segundo plano para que as políticas RLS identifiquem o dono dos lançamentos. Não é a mesma coisa que uma senha; não pede e-mail ou PIN ao Supabase.

Essa conta fica ligada aos dados do app neste aparelho. Se os dados do app forem apagados ou ele for instalado em outro aparelho, a conta anônima não pode ser recuperada. Este modo serve para a demonstração do projeto; não é uma solução de conta permanente.

## 2. Colocar a URL e a chave pública no projeto

No painel, vá a **Project Settings → API Keys**. Copie a **Project URL** e a chave **publishable** (ou a chave antiga **anon public**). Nunca use `service_role`, `secret`, senha do banco ou token pessoal no app.

No Android Studio, abra o arquivo `local.properties` que fica na pasta principal do projeto e acrescente estas linhas, preenchendo os dois valores:

```properties
SUPABASE_URL=https://SEU-PROJETO.supabase.co
SUPABASE_PUBLISHABLE_KEY=SUA_CHAVE_PUBLICA
```

Esse arquivo já é ignorado pelo Git. Não copie essas linhas para um arquivo que será enviado ao GitHub. Depois clique em **Sync Project with Gradle Files**.

## 3. Usar

Abra o app, entre em **Opções → Conta e acesso**, ative **Sincronizar novos lançamentos com o Supabase** e permita uma nova notificação de demonstração. Apenas lançamentos recebidos depois de ativar a opção são enviados. No Supabase, abra **Table Editor → expenses** para conferir os registros.

Se a sincronização falhar por falta de internet, os lançamentos ficam no SQLite e uma tentativa posterior poderá enviá-los. O app nunca envia os textos originais da notificação.
