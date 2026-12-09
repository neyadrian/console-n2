# Segurança, permissões e auditoria

## Matriz de permissões

Verificada a cada requisição em duas camadas: regras de rota em `SecurityConfig` e verificações por recurso nos serviços (proprietário da VM, caixas de e-mail atribuídas, escopo da auditoria, parar SSH). Esconder botões é apenas conveniência.

| Ação | Administrador | Operador | Leitor |
| --- | --- | --- | --- |
| Visão geral, métricas, estado de serviços, DNS, DHCP, PKI, tarefas | Sim | Sim | Sim |
| Logs técnicos | Sim | Sim | Sim |
| Iniciar/reiniciar/parar serviços | Sim | Sim (exceto parar SSH) | Não |
| Alterar e restaurar configurações de serviços | Sim | Não | Não |
| Hostname do servidor | Sim | Não | Não |
| Enviar arquivo FTP | Sim | Sim | Não |
| Enviar e ler e-mail | Só caixas atribuídas | Só caixas atribuídas | Não |
| Registros DNS e reservas DHCP | Sim | Sim | Não |
| Solicitar desktop virtual | Sim | Sim | Não |
| Operar desktop virtual | Todos | Somente os próprios | Não |
| Emitir, renovar e revogar certificados | Sim | Sim | Não |
| Inicializar a CA | Sim | Não | Não |
| Usuários e permissões | Sim | Não | Não |
| Auditoria | Global + exportação | Próprias ações + exportação | Não |

Toda recusa (rota ou recurso) gera evento `RECUSADO` ou `ACESSO_NEGADO`.

## Autenticação e sessão

| Controle | Implementação |
| --- | --- |
| Hash de senha | BCrypt custo 12 |
| Tentativas | 5 falhas em 10 min bloqueiam o usuário **e** o endereço de origem por 10 min (`LimitadorLogin`). Bloqueio auditado. Estado em memória: reiniciar o backend zera. |
| Inatividade | 15 min (`server.servlet.session.timeout`) |
| Expiração absoluta | 8 h desde a criação da sessão (`FiltroSessao`); a requisição que chega vencida não é executada |
| Logout | Invalida a sessão, apaga o cookie, auditado |
| Fixação de sessão | Novo identificador a cada login |
| Cookie | `JSESSIONID; Secure; HttpOnly; SameSite=Strict` (conferido no navegador) |
| CSRF | Token em todo POST, inclusive `/api` |
| Cabeçalhos | HSTS 1 ano, CSP `default-src 'self'` (scripts, estilos e fontes só de `self`, servidos de `static/vendor/`; nenhum script inline; o painel funciona sem internet), `frame-ancestors 'none'`, `Referrer-Policy: same-origin` |
| HTTPS | TLS no Tomcat (8443) com certificado `console.empresa.test` emitido pela CA do laboratório (SAN DNS + IPs `.10` e `56.10`). 8080 só redireciona. |
| Mensagens | Login errado mostra mensagem genérica; páginas de erro sem stack trace |

## Segredos

| Segredo | Onde fica | Permissão | Quem lê |
| --- | --- | --- | --- |
| Senhas FTP e das caixas, token dos agentes, senha do keystore (não há senha de sudo) | `/etc/console-n2/console.env` | `root:console-n2 0640` | systemd (EnvironmentFile) e o processo do painel |
| Chave SSH do painel (conta `console-exec`) | `/etc/console-n2/ssh/id_ed25519` | `root:console-n2 0640` | Painel |
| Keystore TLS | `/etc/console-n2/tls/console.p12` (+ `.senha` 0600 root) | `0640` | Painel |
| Token do agente de serviços | `/etc/console-agent/agent.env` | `root 0600` | systemd |
| Token do agente VDI | `%LOCALAPPDATA%\ConsoleN2\VdiAgent\config.json` | perfil do usuário Windows | Agente |
| Chave da CA | `/etc/pki/ca-n2/private/ca-root.key` | `root 0600` | `openssl` dentro do `n2-priv` |

- `application.properties` versionado não contém nenhum valor sensível; o modelo comentado é `app/application.properties.example` e `infra/debian/console-agent/agent.env.example`.
- O frontend nunca recebe segredos. `AuditoriaService.sanitizar` mascara pares `password|senha|token|secret|pass` `=`/`:` valor antes de gravar e limita o texto a 950 caracteres; corpos de e-mail, chaves e conteúdo de arquivos não são passados à auditoria.
- **Histórico do Git:** versões anteriores do repositório tinham a senha do `vboxuser`, do FTP e das caixas em `application.properties` e no README, e o token antigo do agente no código. Remover dos arquivos atuais não apaga o histórico. Providência: trocar essas senhas nas VMs (`passwd vboxuser`, `passwd ftpuser`, `doveadm pw` / senha das contas de e-mail), atualizar `/etc/console-n2/console.env` e reiniciar `console-n2`. O token antigo do agente já foi substituído por um novo gerado em `instalar.sh`. **Feito em 07/12/2026:** senhas de `vboxuser`, `ftpuser`, `aluno` e `suporte` trocadas no Debian, `console.env` atualizado, e senhas de `admin`, `operador` e `leitor` redefinidas no painel; as antigas foram testadas e são recusadas. A senha da imagem `BASE-LINUX-v1` (usada pelos clones VDI) não foi trocada.

## Entradas e comandos

- Serviços, ações, fontes de log, parâmetros de configuração, perfis VDI e ações VDI vêm de listas fechadas, conferidas no backend e de novo nos agentes.
- Os agentes executam processos com lista de argumentos, sem shell.
- Os scripts que o backend envia por SSH são montados só com valores validados por expressão regular (nomes DNS, IPv4, MAC, seriais hexadecimais, inteiros em faixa). Texto livre do usuário (busca de logs, filtros da auditoria) é tratado em Java e nunca chega ao shell.
- Thymeleaf codifica toda saída (`th:text`); logs são exibidos como texto.
- JPA com parâmetros nomeados; nenhuma consulta concatenada.
- Caminhos: upload e download usam só o nome final do arquivo (tudo antes da última `/` é descartado e caracteres fora de `[a-zA-Z0-9._-]` viram `_`), dentro do diretório FTP fixo.
- Exportação CSV neutraliza células que começam com `=`, `+`, `-` ou `@`.

## Auditoria

Cada evento: `instante`, `usuario`, `perfil`, `recurso` (ex.: `SERVICO:vsftpd`, `VDI:LAB-OPERADOR-5B1835`, `PKI:SERIAL-1002`), `acao`, `resultado` (SUCESSO, RECUSADO, FALHA, SOLICITADA, REPETIDA, RESULTADO_DESCONHECIDO), `correlation_id` e `detalhes_sanitizados` (até 1000 caracteres).

Registrado: login (sucesso, falha, bloqueio), logout, expiração, acesso negado, consultas de logs e de auditoria, exportações, todas as operações e alterações, recusas de validação, reconciliações automáticas (`SISTEMA`).

Correlação: o `FiltroSessao` cria um UUID por requisição (ou aceita `X-Correlation-Id` válido) e o expõe no cabeçalho de resposta e no MDC do log. Tarefas e instâncias VDI guardam o identificador da requisição que as criou; os eventos do executor em segundo plano usam o mesmo valor, então a busca por ele na auditoria mostra a solicitação e o resultado juntos.

Proteção: a entidade tem todas as colunas `updatable=false`; o painel não tem rota de edição ou exclusão. Isso **não** torna o registro inviolável: quem tem acesso ao arquivo `console_n2.db` (root ou `console-n2` no Debian) pode alterá-lo. Para evidência externa, exportar CSV periodicamente para outro local.

Retenção: ver [arquitetura.md](arquitetura.md#retenção).

## Rede de administração

- Agente de serviços escuta só em `192.168.100.10` e aceita origem local.
- Agente VDI escuta só na host-only e aceita somente `192.168.56.10`.
- Chave SSH do painel restrita por `from="192.168.100.10,127.0.0.1"`, sem encaminhamento de agente, porta ou X11.
- BIND sem recursão fora de `rede-lab`; Kea só em `enp0s3`.
- Fluxos legados sem TLS (FTP, SMTP 25, IMAP 143) ficam na rede interna `lab` e na host-only, que não são roteadas para a rede física.

## Limitações

1. **Operações privilegiadas restritas (resolvido em 08/12/2026).** Antes, o painel rodava como `vboxuser` e usava o `sudo` irrestrito dessa conta com a senha guardada no `console.env`. Agora:
   - o processo web roda como `console-n2` (conta de sistema sem shell e sem sudo), em `/opt/console-n2` com o banco em `/var/lib/console-n2`, `ProtectSystem=strict` e `ProtectHome=true`;
   - o SSH do painel entra como `console-exec` (só chave, `from=` restrito, sem PTY nem encaminhamentos; `PasswordAuthentication no` para ela no sshd);
   - o único comando que `console-exec` pode rodar como root é `/usr/local/lib/console-n2/n2-priv` (`/etc/sudoers.d/console-n2`, `NOPASSWD`), que tem uma lista fixa de operações (`hostname-definir`, `rede`, `dhcp-concessoes`, `dhcp-reservas`, `config-ler-ssh`, `config-aplicar`, `config-restaurar`, `pki-*`) e valida de novo cada argumento (lista permitida, expressão regular, faixa). O painel não envia scripts;
   - não há mais senha de sudo no `console.env`; a chave do painel foi retirada de `~vboxuser/.ssh/authorized_keys`.
   Teste (`evidencias/sudo-restrito.txt`): `sudo -n bash -c id` e `sudo -n cat /etc/shadow` pela conta técnica → "a password is required"; operações inválidas → código 2 sem alteração; DNS, DHCP, configuração, PKI, hostname, logs e métricas funcionando pelo painel. Risco que resta: quem obtém a chave do painel pode executar as operações da lista (as mesmas que o painel já oferece), não um shell root.
2. Limitador de login em memória (reinício zera; não compartilhado entre instâncias, o que não ocorre aqui).
3. Keystore do painel não é renovado automaticamente quando o certificado 1003 é renovado pela tela de PKI; refazer com `instalar.sh` (apagar `/etc/console-n2/tls/console.p12` antes).
4. Os clientes (Windows, Ubuntu) precisam importar `ca-root.crt` para que o navegador confie no painel; sem isso aparece o aviso de certificado.
