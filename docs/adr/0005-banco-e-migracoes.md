# ADR 0005 – SQLite com migrações Flyway

**Situação:** aceita (migrações introduzidas em 07/12/2026)

## Contexto

O painel guarda usuários, auditoria, tarefas, instâncias VDI e versões de configuração. Roda num único processo em uma VM de 2 GiB. Até a fase 1 o esquema era criado pelo Hibernate (`ddl-auto=update`), sem histórico de mudanças nem caminho de retorno.

## Alternativas

1. **PostgreSQL** no Debian. Robusto, mas mais um serviço para operar e ~100 MiB de RAM numa VM já em 70 % de uso.
2. **SQLite + `ddl-auto=update`.** Sem controle de versão do esquema; não remove nem renomeia nada e esconde diferenças.
3. **SQLite + Flyway**, com o esquema descrito em SQL versionado.

## Decisão

Alternativa 3, com `ddl-auto=none`, `baseline-on-migrate` (para adotar o banco já existente) e V1 escrita com `CREATE TABLE IF NOT EXISTS` idêntico ao esquema em produção.

## Justificativa

- Um arquivo, sem serviço extra; backup é copiar o arquivo com o painel parado.
- Migrações versionadas no Git documentam e reproduzem o esquema; o teste de contexto do build aplica todas a um banco vazio.
- Migrações só aditivas até aqui permitem voltar ao JAR anterior sem restaurar o banco (testado).

## Consequências

- Escrita serializada pelo SQLite: suficiente para um painel com poucos usuários e executores com no máximo 3 threads.
- `ALTER TABLE` limitado no SQLite: remover/renomear colunas exige recriar a tabela numa migração.
- Restaurar o banco é sempre acompanhado do JAR correspondente.
