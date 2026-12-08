# Agente VDI do Windows

O agente roda na conta Windows que administra o VirtualBox. No laboratório, escuta em `192.168.56.1:8095` e aceita requisições do Debian `192.168.56.10` com o cabeçalho `X-Vdi-Token`. A comunicação roda na rede host-only. Os desktops usam a rede interna `lab` e recebem IP do Kea.

## Configuração

Copie `vdi_agent.py` para `%LOCALAPPDATA%\ConsoleN2\VdiAgent` e crie `config.json` no mesmo diretório. Use o UUID da imagem registrada, obtido com `VBoxManage list vms`, e gere um token aleatório com `py -c "import secrets; print(secrets.token_hex(32))"`. Guarde o valor na configuração local.

```json
{
  "virtualBox": "C:\\Program Files\\Oracle\\VirtualBox\\VBoxManage.exe",
  "uuidBase": "bef3c5a5-8ee2-4c69-b051-1c7763d87e0e",
  "uuidSnapshot": "ac9e08a6-b025-436c-a314-9b3663219583",
  "pastaInstancias": "D:\\VirtualBox VMs\\ConsoleN2-VDI",
  "endereco": "192.168.56.1",
  "porta": 8095,
  "origem": "192.168.56.10",
  "token": "<token hexadecimal de 64 caracteres>"
}
```

Crie a tarefa `ConsoleN2-VdiAgent` no Agendador de Tarefas, com gatilho no logon da conta responsável pelas VMs. Use o executável `pythonw.exe` dessa conta e os argumentos `"<caminho completo de vdi_agent.py>" --config "<caminho completo de config.json>"`. Configure execução com a sessão aberta, sem elevação, sem limite de duração e com uma única instância, **atraso de 1 minuto no gatilho** e **reinício em caso de falha (10 tentativas a cada 1 minuto)**: no logon a placa host-only `192.168.56.1` pode ainda não existir e o agente sai com erro 1. Inicie a tarefa.

No Debian, o mesmo token vai em `VDI_AGENT_TOKEN` (e o endereço em `VDI_AGENT_URL=http://192.168.56.1:8095`) no arquivo `/etc/console-n2/console.env`, criado por `infra/debian/instalar.sh`. Depois de editar, `sudo systemctl restart console-n2`. Na aba Laboratório virtual, o agente deve aparecer online. O log do Windows fica em `%LOCALAPPDATA%\ConsoleN2\VdiAgent\agente.log`.

Para atualizar o agente: copiar o novo `vdi_agent.py` sobre o instalado, `Stop-ScheduledTask ConsoleN2-VdiAgent`, encerrar o `pythonw.exe` que ainda estiver com `vdi_agent` na linha de comando e `Start-ScheduledTask ConsoleN2-VdiAgent`.

## Operação e recuperação

- O agente cria clones vinculados ao snapshot da base desligada, com UUID, MAC e discos de alterações próprios. Preserve a imagem-base, o snapshot e o cadastro em `instancias\` dentro da pasta do agente. O limite é de duas instâncias cadastradas, com perfis de 1 vCPU/2 GiB e 2 vCPUs/4 GiB. A admissão confere memória livre e espaço na unidade.
- O desligamento usa ACPI e espera até 30 s (falhas momentâneas do `showvminfo` durante o desligamento são toleradas). A exclusão requer que o clone esteja desligado e que sua configuração e seus discos estejam na pasta exclusiva da instância; ISOs (por exemplo, Guest Additions herdado do snapshot) são ejetadas na criação e antes da exclusão. A base e as demais VMs estão fora desse cadastro.
- Em caso de provisionamento interrompido, confira o UUID do registro, o VirtualBox e o log antes de tentar novamente. Um cadastro parcial ocupa uma vaga até ser reconciliado. O painel responde à solicitação na hora e cria o clone em segundo plano; se o agente não confirmar, a instância fica EM_CRIACAO com o erro registrado e a consulta de estado reconcilia (vira FALHA se a VM não existir após 4 min). Ao reiniciar, o painel consulta o agente para todas as instâncias ativas. Se o próprio agente for encerrado no meio de uma clonagem, na partida seguinte ele marca o cadastro como `interrompida` (log: "marcada para limpeza"); o painel mostra INTERROMPIDA e a exclusão pelo proprietário remove só o clone parcial e a pasta dele (`evidencias/vdi/interrupcao-agente.txt`).
- `status` de uma VM ligada traz o consumo medido por `VBoxManage metrics` (período de 5 s): CPU do processo da VM no host, RAM residente, RAM em uso no convidado e disco próprio. A CPU vista pelo convidado não é usada: com as Guest Additions deste kernel ela marca 100 % de kernel com a VM ociosa.
