# ADR 0001 – Comunicação do backend com o servidor gerenciado

**Situação:** aceita (revisada em 07/12/2026)

## Contexto

O backend precisa consultar métricas, ler logs, alterar arquivos de configuração e controlar o ciclo de vida dos serviços do Debian. O enunciado exige conta técnica de privilégio mínimo, identidade do servidor verificada e um caminho de controle que não dependa do SSH (para poder religá-lo).

## Alternativas

1. **Só SSH** com a conta `vboxuser` e `sudo`. Simples, já existia; parar o SSH corta o próprio canal.
2. **Só agente HTTP** com todas as operações. Um único canal autenticado, mas o agente passaria a editar zonas, Kea, certificados: código privilegiado maior, rodando como root.
3. **Híbrido:** SSH (chave + `known_hosts`) para leitura e para operações de configuração validadas; agente HTTP mínimo, sem root, só para `start/stop/restart/is-active` de uma lista fixa.

## Decisão

Alternativa 3.

## Justificativa

- O agente cobre exatamente o caso que o SSH não cobre (religar o SSH) e mais nada; roda como `console-agent` com permissão polkit apenas para essas unidades e verbos.
- Leitura de métricas e logs por SSH não precisa de privilégio (grupos `adm` e `systemd-journal`).
- Uma única sessão SSH por ciclo de coleta mantém o custo baixo em 1 vCPU.
- A identidade do servidor é verificada (`StrictHostKeyChecking=yes`) e a chave do painel só é aceita a partir do próprio Debian.

## Consequências

- Dois canais para manter (token do agente e chave SSH), ambos gerados pelo `instalar.sh`.
- As operações de configuração passam pela conta `console-exec`, cujo único `sudo` é o programa `n2-priv` com lista fixa de operações (08/12/2026; ver [seguranca.md](../seguranca.md#limitações)). O painel em si roda como `console-n2`, sem sudo.
- Recuperação do SSH testada pelo painel (T-SSH-02).
