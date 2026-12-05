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

Crie a tarefa `ConsoleN2-VdiAgent` no Agendador de Tarefas, com gatilho no logon da conta responsável pelas VMs. Use o executável `pythonw.exe` dessa conta e os argumentos `"<caminho completo de vdi_agent.py>" --config "<caminho completo de config.json>"`. Configure execução com a sessão aberta, sem elevação, sem limite de duração e com uma única instância. Inicie a tarefa.

No Debian, grave o mesmo token como `VDI_AGENT_TOKEN` em `/etc/console-n2/vdi.env`, com permissões `0600` e propriedade de root. Defina `VDI_AGENT_URL=http://192.168.56.1:8095` nesse arquivo. Inclua no drop-in `/etc/systemd/system/console-n2.service.d/vdi.conf`:

```ini
[Service]
EnvironmentFile=/etc/console-n2/vdi.env
```

Execute `sudo systemctl daemon-reload` e `sudo systemctl restart console-n2`. Na aba Laboratório virtual, o agente deve aparecer online. O log do Windows fica em `%LOCALAPPDATA%\ConsoleN2\VdiAgent\agente.log`.

## Operação e recuperação

- O agente cria clones vinculados ao snapshot da base desligada, com UUID, MAC e discos de alterações próprios. Preserve a imagem-base, o snapshot e o cadastro em `instancias\` dentro da pasta do agente. O limite é de duas instâncias cadastradas, com perfis de 1 vCPU/2 GiB e 2 vCPUs/4 GiB. A admissão confere memória livre e espaço na unidade.
- O desligamento usa ACPI. A exclusão requer que o clone esteja desligado e que sua configuração e suas mídias estejam na pasta exclusiva da instância. A base e as demais VMs estão fora desse cadastro.
- Em caso de provisionamento interrompido, confira o UUID do registro, o VirtualBox e o log antes de tentar novamente. Um cadastro parcial ocupa uma vaga até ser reconciliado. O painel usa uma requisição síncrona para criação e indica resultado desconhecido quando o agente deixa de responder.
