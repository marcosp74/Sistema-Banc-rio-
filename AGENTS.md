# Instruções para o projeto starcode42

Estas instruções se aplicam a todo o projeto.

## Arquitetura e análise

- O projeto usa Kotlin para integração e funcionalidades específicas do Android e Python com Chaquopy para processamento de dados.
- Os módulos Python de runtime ficam em `app/src/main/python_runtime`, que é o source set Python configurado para o app. Não coloque ferramentas de validação, backups ou testes nesse diretório.
- `processamento.py` mantém a captura e o armazenamento; `interpretador.py` classifica notificações; `relatorios.py` consulta o histórico e calcula saídas aprovadas/confirmadas por intervalo, incluindo compras no crédito/débito e pagamentos de fatura.
- Antes de modificar um arquivo, leia e analise sua implementação atual, seus chamadores, dependências e efeitos colaterais relevantes.
- Priorize Python quando for tecnicamente adequado. Mantenha em Kotlin a integração com APIs e recursos nativos do Android.
- Preserve a arquitetura Kotlin + Chaquopy + Python, a menos que o usuário autorize explicitamente uma mudança.

## Alterações e backups

- Faça backup de arquivos existentes antes de alterações relevantes. Armazene backups com nome identificável e data/hora dentro da pasta do projeto, sem sobrescrever backups anteriores.
- Nunca faça backup, cópia ou movimentação de arquivos que possam conter notificações reais, dados financeiros ou histórico do usuário. Esses dados são imutáveis para esta automação.
- Modifique apenas os arquivos necessários à tarefa autorizada. Não altere arquivos fora da pasta do projeto sem autorização específica.
- Não instale dependências, ferramentas ou programas externos sem autorização específica.
- Não altere permissões do celular, configurações do Android, permissões NTFS ou configurações permanentes do Windows sem autorização específica.

## Dados e privacidade

- Nunca leia, abra, copie, exiba, altere, mova ou apague arquivos JSONL que possam conter notificações reais, incluindo históricos de validação. Não use esses arquivos em testes.
- Nunca exponha títulos, textos, valores, identificadores ou qualquer outro conteúdo real de notificações em logs, relatórios, comentários ou respostas.
- Não execute transações bancárias reais para testar o aplicativo.
- Use somente dados fictícios e diretórios temporários nos testes automatizados. Evite registrar conteúdo de notificações; logs devem conter apenas estado técnico e mensagens genéricas.
- Não desinstale o aplicativo, não limpe dados do aplicativo, não apague arquivos de notificações e não modifique o histórico real do usuário.

## Verificação

- Mantenha testes automatizados em `tests/python`, fora do source set `app/src/main/python_runtime`, para que não sejam empacotados no APK pelo Chaquopy. O diretório legado `app/src/main/python` também não deve receber novos testes.
- Após cada alteração, execute os testes Python pertinentes. Execute a suíte existente do interpretador com:

  ```powershell
  python .\tests\python\teste_interpretador.py
  ```

- Execute os testes de processamento com:

  ```powershell
  python -m unittest discover -s .\tests\python -p "teste_*.py" -v
  ```

- A suíte `unittest discover` também executa os testes de relatórios, integridade do histórico e regras de backup.

- Para cada arquivo Python modificado, execute `py_compile`:

  ```powershell
  python -m py_compile .\caminho\para\arquivo.py
  ```

- Após alterações que afetem o aplicativo Android, execute:

  ```powershell
  .\gradlew.bat :app:assembleDebug
  ```

- Não execute `clean`, instalação ou desinstalação como parte dessas verificações. Uma instalação ou operação no dispositivo exige autorização específica do usuário.
- Não execute `:app:connectedDebugAndroidTest` sem verificar seus efeitos: neste projeto o runner tentou remover os pacotes `star.code42` e `star.code42.test` antes da instalação. Preserve a instalação e os dados do aplicativo principal.
- Se uma verificação falhar, investigue a causa sem acessar dados reais. Corrija falhas dentro do escopo autorizado e repita as verificações pertinentes até obter sucesso ou identificar um impedimento. Não tente contornar restrições de ambiente, permissões ou segurança sem autorização.
- Nunca oculte falhas, invente resultados ou declare verificações aprovadas sem executá-las. Diferencie claramente verificações não executadas, falhas de ambiente e falhas do projeto.

## Relatório de conclusão

Ao concluir cada tarefa, informe:

- arquivos modificados;
- backups criados ou, quando nenhum era necessário, que nenhum foi criado;
- comandos executados;
- testes e verificações aprovados;
- falhas e impedimentos;
- pendências conhecidas.

