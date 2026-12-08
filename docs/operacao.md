# Manual operacional

Comandos no **Debian** como `vboxuser` (usa `sudo` quando indicado), salvo outra indicação.

## Iniciar, parar e reiniciar

| Componente | Comando |
| --- | --- |
| Painel | `sudo systemctl start\|stop\|restart console-n2` |
| Agente de serviços | `sudo systemctl start\|stop\|restart console-agent` |
| Serviços de rede | Pelo painel (Serviços) ou `sudo systemctl <ação> apache2\|vsftpd\|postfix\|dovecot\|ssh\|bind9\|kea-dhcp4-server` |
| Agente VDI (Windows, conta do VirtualBox) | `Stop-ScheduledTask ConsoleN2-VdiAgent; Start-ScheduledTask ConsoleN2-VdiAgent` |

O painel leva ~25 s para responder após iniciar (JVM em 1 vCPU).

## Consultar logs

| O quê | Onde |
| --- | --- |
| Painel (inclui correlação no MDC) | `journalctl -u console-n2 -f` |
| Agente de serviços | `journalctl -u console-agent -f` (cada ação: origem, serviço, código, estado) |
| Serviços de rede | Painel › Logs técnicos (filtro por fonte, gravidade e texto) ou `journalctl -u <unidade>` |
| CA | Painel › Logs › `pki` (`/etc/pki/ca-n2/index.txt`) |
| Agente VDI | `%LOCALAPPDATA%\ConsoleN2\VdiAgent\agente.log` |
| Ações dos usuários | Painel › Auditoria (filtrar por usuário, resultado, texto ou identificador de correlação) |

## Diagnóstico

| Sintoma | Verificar | Correção |
| --- | --- | --- |
| Visão geral mostra "desatualizado" e serviços "Desconhecido" | Acesso SSH › teste de conexão; `systemctl is-active ssh` | Se o SSH estiver parado: Serviços › ssh › Iniciar (usa o agente, não depende de SSH) |
| Acesso SSH › "host key" recusada | `/etc/console-n2/ssh/known_hosts` desatualizado (chave do servidor mudou) | Conferir a impressão digital no console da VM (`ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub`) e então `sudo ssh-keyscan 192.168.100.10 \| sudo tee /etc/console-n2/ssh/known_hosts` |
| Tarefa termina em FALHA "O agente recusou o token" | `DEBIAN_AGENT_TOKEN` no `console.env` ≠ `CONSOLE_AGENT_TOKEN` | Copiar o valor de `/etc/console-agent/agent.env`; reiniciar `console-n2` |
| Tarefa RESULTADO_DESCONHECIDO | `systemctl is-active <serviço>`; `journalctl -u console-agent` | Conferir o estado real antes de repetir; a tela de Serviços mostra o estado atual |
| Agente de serviços não sobe | `journalctl -u console-agent` | "CONSOLE_AGENT_TOKEN não definido": rodar `instalar.sh`; `Interactive authentication required`: regra polkit ausente (`/etc/polkit-1/rules.d/50-console-agent.rules`) |
| Laboratório virtual "Agente offline" | Windows: tarefa `ConsoleN2-VdiAgent` em execução, `netstat -ano \| findstr 8095` | Iniciar a tarefa; conferir token e `origem` no `config.json` |
| VM presa em EM_CRIACAO | `ultimo_erro` na tela; `VBoxManage list vms` | Após 4 min sem a VM no VirtualBox ela vira FALHA e pode ser excluída. Se o clone existir, a próxima consulta reconcilia. |
| Exclusão recusada "mídia fora da pasta" | `VBoxManage showvminfo <vm> --machinereadable \| findstr SATA IDE` | O agente ejeta ISOs; outro disco anexado manualmente precisa ser removido à mão |
| Navegador alerta certificado | Cliente não confia na CA | Importar `ca-root.crt` (ver [implantacao.md](implantacao.md#6-teste-de-saúde)) |
| Login "bloqueado" | 5 falhas em 10 min | Esperar 10 min ou reiniciar o painel |
| Painel não sobe após atualização | `journalctl -u console-n2 \| grep -A3 ERROR` | Variável faltando no `console.env` ou migração falhou: voltar à versão anterior ([implantacao.md](implantacao.md#8-retorno-à-versão-anterior)) |

## Restaurar configurações

| O quê | Como |
| --- | --- |
| Parâmetro de serviço (vsftpd, Postfix, Dovecot, SSH) | Painel › Serviços › histórico › Restaurar. Arquivo de backup também em `<arquivo>.console-n2.<carimbo>` |
| Zona DNS | Painel › DNS › Restaurar (versão anterior guardada pelo painel) |
| Reservas DHCP | Painel › DHCP › Restaurar |
| Hostname | Painel › Acesso SSH › Restaurar |
| Certificado do Apache | Painel › PKI: emitir de novo com "Ativar no Apache" ou renovar o serial em uso |
| Banco do painel | Parar `console-n2`, copiar `console_n2.db.<carimbo>` sobre `console_n2.db`, iniciar |

## Recuperar acesso

| Situação | Procedimento |
| --- | --- |
| SSH parado | Painel › Serviços › ssh › Iniciar (agente HTTP independente). Testado: parada e retomada em < 1 s cada, coleta normalizada no ciclo seguinte. |
| SSH e agente parados | Console da VM no VirtualBox: `sudo systemctl start ssh console-agent` |
| Senha do admin do painel perdida | No Debian: parar o painel; gerar hash `htpasswd -bnBC 12 "" '<nova>' \| tr -d ':\n' \| sed 's/^\$2y/\$2a/'`; `python3 -c "import sqlite3; c=sqlite3.connect('console_n2.db'); c.execute(\"update usuarios set password_hash=? where username='admin'\", ('<hash>',)); c.commit()"`; iniciar. (`htpasswd` vem do pacote `apache2-utils`.) |
| Todas as contas desativadas | Mesmo procedimento com `update usuarios set ativo=1 where username='admin'` |
| Chave SSH do painel comprometida | Apagar a linha `console-n2-painel` em `/var/lib/console-exec/.ssh/authorized_keys`, apagar `/etc/console-n2/ssh/id_ed25519*` e rodar `instalar.sh` |

## Repetir os testes

Roteiro em [testes.md](testes.md). Testes de navegador usados nesta entrega: scripts Playwright descritos ali, executados a partir do Windows contra `https://192.168.56.10:8443`. Teste de carga do serviço exclusivo: `python infra/experimentos/tls_bench.py --ca ca-root.crt` (ver [servico-exclusivo-pki.md](servico-exclusivo-pki.md)).
