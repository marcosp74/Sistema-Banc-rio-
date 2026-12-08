# Banco de dados do Starcode42

## Situação atual

O app mantém o SQLite no aparelho como banco principal e possui sincronização opcional com o Supabase, que usa PostgreSQL. Portanto, os dados locais não são enviados todos de uma vez: a sincronização ativada no app envia somente novos lançamentos classificados.

A integração Android foi compilada e verificada com registros fictícios. A tabela `public.expenses` recebeu lançamentos de demonstração. O app também foi conferido no painel do Supabase.

## Organização por camadas

| Camada | Tecnologia | Responsabilidade | Situação |
|---|---|---|---|
| Apresentação | Android, Kotlin e layouts XML | Telas e interação | Implementada |
| Regras e relatórios | Kotlin + Python via Chaquopy | Classificação e cálculo dos relatórios | Implementada |
| Acesso a dados | `ExpenseRepository.kt` e `ExpenseDatabase.kt` | Repositório e gravação local | Implementada |
| Banco local | SQLite via `SQLiteOpenHelper` | Histórico no próprio aparelho | Implementado |
| Preferências | `SharedPreferences` | Opções e cadastro local do app | Implementada; separada da conta Supabase |
| Sincronização | Kotlin, HTTPS, Supabase Auth e REST API | Envio opcional de novos lançamentos | Implementada |
| Banco remoto | Supabase PostgreSQL com RLS | Guardar despesas associadas à sessão do usuário | Implementado e conferido |
| Versionamento | GitHub | Código, SQL e documentação; não armazena automaticamente os dados do app | Preparado para revisão do grupo |

## Fluxo de dados e privacidade

- O app grava primeiro no SQLite local. A sincronização com a nuvem é opcional e depende da configuração do projeto e da opção em **Conta e acesso**.
- O app usa uma sessão anônima do Supabase para obter um identificador de usuário. O token de renovação é protegido pelo Android Keystore.
- Para a tabela remota `expenses`, são enviados campos classificados: identificador de origem, data, tipo, situação, valor, estabelecimento e coordenadas quando disponíveis.
- O texto original da notificação e o histórico local antigo não são enviados pelo fluxo de sincronização.
- Os registros locais continuam no aparelho mesmo se o Supabase estiver indisponível; a sincronização pode tentar novamente depois.
- O cadastro e PIN existentes no app continuam locais. Não são o login do Supabase.
- Sessões anônimas são adequadas para a demonstração, mas não servem como identidade recuperável entre aparelhos. Perder os dados do app pode significar perder a sessão anônima.
- A URL e a chave pública de acesso ficam em `local.properties`, arquivo ignorado pelo Git. A chave secreta `service_role` e a senha do banco nunca devem ser colocadas no app nem compartilhadas.

## Tabelas e segurança

No painel do Supabase, foram encontradas estas tabelas no esquema `public`:

- `expenses`: despesas sincronizadas pelo app.
- `profiles`: perfil ligado ao identificador do Supabase Auth.
- `daily_limits`: limite diário associado ao identificador do usuário.

A consulta de conferência encontrou políticas RLS nas três tabelas, disponíveis para a função `authenticated`. As regras observadas restringem cada linha ao usuário autenticado: `expenses.user_id = auth.uid()`, `daily_limits.user_id = auth.uid()` e `profiles.id = auth.uid()`. O app Android atual sincroniza lançamentos em `expenses`; ele não sincroniza automaticamente `profiles` nem `daily_limits`.

O arquivo `verify-supabase.sql` contém consultas de leitura para conferir colunas e políticas diretamente no projeto. O arquivo `supabase-schema-reference.sql` guarda o SQL de referência das tabelas e das políticas. Antes de reaplicar ou tratar esse arquivo como migração oficial, compare o resultado das consultas de verificação com o banco remoto atual. Não execute o script de referência novamente em um banco que já tenha as tabelas.

## Banco local e modelo

O esquema SQLite efetivo está descrito em `schema-proposal.sql` e implementado em `ExpenseDatabase.kt`. O histórico legado é importado para o SQLite uma única vez; o arquivo original não é apagado. Cadastro e preferências não são tabelas SQLite.

Modelo local: `notification_records` guarda lançamentos e `storage_metadata` guarda o marcador de importação. Modelo remoto: usuários do Supabase Auth se relacionam com `profiles`, `expenses` e `daily_limits`; as linhas são isoladas por RLS.

## Configuração e demonstração

Veja `README-supabase-android.md` para configurar a URL e chave pública, ativar a sincronização e verificar um lançamento fictício na tabela `expenses`. Não publique `local.properties` nem compartilhe valores de chaves.

## O que pode ser enviado ao grupo

O código, os scripts SQL sem segredos e esta documentação podem ser revisados pelo grupo. GitHub guarda esses arquivos, mas não sincroniza por si só os dados do aplicativo. A publicação no repositório compartilhado fica para depois da revisão dos colegas.
