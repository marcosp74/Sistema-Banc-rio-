# Starcode42 — Meu Controle

Aplicativo Android de controle financeiro desenvolvido para um projeto acadêmico. O app processa notificações financeiras e permite consultar lançamentos e relatórios.

## Tecnologias por camada

- **Front-end:** Kotlin, AndroidX e Material Design.
- **Processamento:** Python integrado ao Android por Chaquopy.
- **Banco local:** SQLite no aparelho.
- **Banco em nuvem opcional:** Supabase Postgres, com autenticação anônima e políticas RLS.
- **Build:** Gradle com Kotlin DSL.

## Persistência de dados

O SQLite mantém os dados no aparelho. Se a pessoa habilitar a sincronização nas configurações, novos lançamentos classificados podem ser enviados ao Supabase. O fluxo de sincronização não envia o texto original das notificações nem importa o histórico antigo.

A integração em nuvem precisa da URL do projeto e da chave publicável do Supabase. Consulte `database/README-supabase-android.md` para configurar o app. Não publique `local.properties`, senha do banco ou chaves secretas.

## Arquivos de banco de dados

- `app/src/main/java/star/code42/ExpenseDatabase.kt`: armazenamento local e consulta dos lançamentos.
- `app/src/main/java/star/code42/SupabaseCloudSync.kt`: sincronização opcional com o Supabase.
- `database/`: instruções, referência do esquema remoto e consultas de verificação.
- `docs/Topicos_6_7_Arquitetura_Banco_Starcode42.pdf`: material para os tópicos 6 e 7.
- `docs/Documentacao_Banco_Starcode42_Explicada.pdf`: resumo técnico da implementação.
- `docs/MER_Banco_Starcode42.png`: diagrama de entidades e relações.

## Cuidados ao compartilhar

O arquivo `local.properties` é local e não deve ser enviado ao GitHub. Para compartilhar o projeto Supabase, convide cada integrante pela própria conta, com a permissão adequada; não compartilhe senhas de conta.