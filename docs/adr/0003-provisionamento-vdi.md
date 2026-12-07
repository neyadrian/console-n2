# ADR 0003 – Provisionamento de desktops: clones vinculados por agente no host

**Situação:** aceita (revisada em 07/12/2026: provisionamento assíncrono)

## Contexto

As VMs precisam rodar no VirtualBox do host físico (Windows), mas o backend está no Debian virtualizado. A criação deve ser automática, respeitar cota e capacidade, não duplicar clones em repetição e sobreviver a reinícios.

## Alternativas

1. **VBoxManage remoto por SSH no Windows.** Exigiria OpenSSH Server no Windows e comandos montados pelo backend: shell livre no host.
2. **VirtualBox Web Service (vboxwebsrv/SOAP).** API completa, porém ampla demais para expor à VM, com autenticação própria complexa.
3. **Agente HTTP mínimo no host**, rodando na conta dona das VMs, com operações fechadas (`inventario`, `criar`, `status`, `ligar`, `desligar`, `excluir`) e validação de nome, perfil, UUID e caminhos.

Para a cópia: clone completo (minutos, ~10 GiB por VM; excedeu o tempo do VBoxManage no teste) ou **clone vinculado** a partir de um snapshot da base (segundos, disco de diferenças).

## Decisão

Agente HTTP (alternativa 3) com clones vinculados ao snapshot `base-snap`. No backend, a solicitação reserva a vaga em bloco sincronizado (cota 1/usuário, capacidade 2/host), grava a instância EM_CRIACAO com a chave de idempotência e responde; o clone roda em uma thread dedicada. Prontidão só com IP do Kea e porta 3389 respondendo. Na inicialização, o backend reconcilia as instâncias ativas com o agente.

## Justificativa

- Superfície mínima no host: nenhuma string do navegador vira argumento sem validação; processos com lista de argumentos.
- Rede host-only dedicada para o canal backend–agente, com origem e token verificados.
- Clone vinculado cabe no orçamento de disco e fica pronto em ~2 min (boot + XRDP).
- Requisição assíncrona: a página não fica presa 3 minutos e o envio duplo não cria outra VM.

## Consequências

- Clones dependem da base e do snapshot: a base não pode ser apagada enquanto houver clones; nova versão da base exige novo snapshot e só vale para novas instâncias.
- O snapshot da base passou a ter uma ISO anexada; o agente ejeta ISOs dos clones para permitir a exclusão segura.
- Um único host: sem alta disponibilidade; capacidade 2 é configuração, não limite medido.
