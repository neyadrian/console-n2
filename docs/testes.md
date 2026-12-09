# Plano e resultados dos testes

Ambiente: Debian-Servidor e Windows (host) do laboratório, versão desta entrega, 05–07/12/2026. Testes de navegador executados com os scripts de [`tests/e2e`](../tests/e2e) (Playwright + Edge, a partir do Windows) e comandos diretos no Debian. Resultado **OK** significa obtido = esperado; desvios estão descritos.

## Automatizados no build

| ID | Teste | Resultado |
| --- | --- | --- |
| T-BUILD-01 | `mvnw package`: compila e roda `AppApplicationTests.contextLoads`, que sobe o contexto Spring e aplica as migrações Flyway V1/V2 num SQLite vazio | OK (07/12, JDK 21, alvo 17) |

## Sessão, segurança e auditoria

| ID | Requisito | Preparação / passos | Esperado | Obtido | Evidência |
| --- | --- | --- | --- | --- | --- |
| T-SEG-01 | RNF-SEG-01 | GET `/dashboard` autenticado; ler cabeçalhos e cookie | HSTS, CSP, `X-Correlation-Id`; cookie Secure/HttpOnly/Strict | OK | `evidencias/t01-funcional.txt` item 1 |
| T-SEG-02 | RNF-SEG-01 | `curl http://192.168.56.10:8080/login` | 302 para `https://…:8443/login` | OK | [implantacao.md](implantacao.md) §6 |
| T-SEG-03 | RNF-SEG-05 | Pela chave do painel (`console-exec`): `sudo -n bash -c id`, `sudo -n cat /etc/shadow`, `n2-priv` com operação/argumento inválidos; depois DNS, DHCP, configuração, PKI e hostname pelo painel | Shell root negado ("a password is required"); inválidos com código 2 sem alteração; operações do painel OK; processo web como `console-n2` sem sudo | OK (08/12) | `evidencias/sudo-restrito.txt` |
| T-SES-01 | RF-SES-03 | 5 logins errados de `leitor`, depois senha correta de `leitor` e de `admin` | 1–5 "inválidos"; 6 e 7 `?bloqueado` com mensagem | OK | `evidencias/login-bloqueio.txt`, `login-bloqueado.png` |
| T-SES-02 | RF-SES-02 | Logout; acessar página e API | Página → login; API → 401 | OK | `evidencias/sessao-propriedade.txt` |
| T-PERM-01 | §7 | `leitor`: POST `/servicos/operar`, GET `/auditoria` | Recusado, ACESSO_NEGADO auditado | OK | t01 item 8 |
| T-PERM-02 | §7 | `operador`: GET `/usuarios` | Recusado | OK | t01 item 7 |
| T-PERM-03 | RF-MAIL-02 | Operador com caixa `suporte` abre `?conta=aluno` | Recusa auditada | OK | t01 item 7 |
| T-PERM-04 | RF-VDI-05 | Operador tenta excluir VM DISPONIVEL; operar VM de outro usuário | Recusa por estado; recusa por proprietário | OK: `EXCLUIR RECUSADO` (estado) e `LIGAR RECUSADO` em `LAB-ADMIN-F755A5` (proprietário); a VM do admin nem aparece na lista do operador | `evidencias/sessao-propriedade.txt` |
| T-AUD-01 | RF-AUD-02 | Filtro `resultado=RECUSADO`; exportar CSV `usuario=admin` | Lista filtrada; CSV 200 `text/csv` com cabeçalho | OK (70 linhas) | t01 item 5, `telas/auditoria.png` |
| T-AUD-02 | RF-AUD-01 | Buscar pelo `correlationId` de uma tarefa | Solicitação e resultado com o mesmo identificador | OK | `telas/tarefa.png` |
| T-USR-01 | RF-USR-01 | Admin cria operador com caixa `suporte`; login com ele; desativar | Conta funcional; após desativar, login recusado | OK | t01 itens 6–7, `sessao-propriedade.txt`, `telas/usuarios.png` |

## Serviços existentes

| ID | Requisito | Passos | Esperado | Obtido | Evidência |
| --- | --- | --- | --- | --- | --- |
| T-SRV-01 | RF-SRV-01 | Reiniciar vsftpd pelo painel | Tarefa CONCLUIDA, antes/depois `active` | OK (362 ms) | `telas/tarefa.png` |
| T-SRV-02 | RF-SRV-02 | Dois POST com a mesma `chave` | Mesmo `/tarefas/1` | OK | t01 item 3 |
| T-SRV-03 | RF-SRV-02 | Dois POST com chaves diferentes simultâneos | Segundo recusado | OK | t01 item 3 |
| T-SRV-04 | RF-SRV-04 | `MaxAuthTries` 6→5; 99; `max_clients` 50→40; restaurar | Aplicado com nova conexão SSH; 99 recusado; restaurado | OK | `evidencias/config-servicos.txt`, `servicos-config.png` |
| T-SSH-01 | RF-SSH-01 | Tela Acesso SSH | "chave pública (id_ed25519)", impressão digital `ssh-ed25519` verificada | OK | `telas/ssh.png` |
| T-SSH-02 | RF-SSH-03, RF-MON-02 | Parar SSH pelo painel; aguardar 12 s; iniciar | Tarefa CONCLUIDA `active→inactive`; 3 falhas de coleta e serviços "Desconhecido"; start `inactive→active`; coleta volta | OK (178 ms / 283 ms) | `evidencias/ssh-recuperacao.txt`, `ssh-parado-dashboard.png` |
| T-LOG-01 | RF-LOG-01 | Logs apache2, vsftpd, postfix nível erro, texto "console", pki, fonte inválida | Paginado, mais recentes primeiro; fonte inválida vira `geral` | OK | `telas/logs.png` |
| T-MAIL-01 | RF-MAIL-01 | Operador envia de `suporte` para `aluno@empresa.test` | SMTP aceito, cópia em `suporte/Sent`, encontrado em `aluno/INBOX` | OK (`N2-20261207133814-201d`) | `telas/email.png` |
| T-MAIL-02 | RF-MAIL-01 | Pelo painel: `suporte` envia para `aluno`, `aluno` lê e responde; logout e nova sessão; conferir as 4 pastas no painel e com `doveadm` | Mensagem e resposta persistem em Recebidas e Enviados das duas caixas; fila vazia | OK (09/12): assunto `Teste N2 20261209094623`, 1 mensagem em cada pasta | `evidencias/base/t-base.txt`, `base/email-*.png` |
| T-FTP-01 | RF-FTP-01 | Arquivo novo enviado pelo painel (backend → vsftpd por FTP); baixar pelo painel; buscar na publicação HTTP do Apache pela rede lab | Mesmo SHA-256 no original, no painel, no download e no Apache | OK (09/12): `t10-20261209094623.txt`, SHA-256 `fa8f6ca8…5cb02` nos quatro; HTTP 200 em `/arquivos/` pela rede lab (403 pela host-only, como configurado) | `evidencias/base/t-base.txt`, `base/ftp-upload.png` |
| T-MON-01 | RF-MON-01 | Visão geral por 1 min | Coleta a cada 4 s, horário e origem exibidos | OK | `telas/dashboard.png` |
| T-NAV-01 | RF-NAV-01 | Abrir **Servidores** como admin, operador e leitor; celular 390 px | Debian com canal SSH `console-exec`, impressão digital verificada, agente e 7/7 serviços; host com agente VDI online e vagas; servidor selecionado na barra; sem rolagem horizontal | OK (08/12) | `evidencias/telas/servidores.png` |
| T-NOT-01 | RF-NOT-01 | Gerar falhas e transições (T-VDI-07, VDI pronta); abrir o sino e **Notificações** com os três perfis; marcar como vistas | Admin vê 62 eventos em 7 dias, operador 18 (só os próprios e o RECONCILIAR das suas VMs); contador zera após "marcar como vistas"; sem erros de console | OK (08/12) | `evidencias/telas/notificacoes.png`, `notif-sino.png` |

## DNS e DHCP

Executados em 05/12/2026 pelo painel e pelo Ubuntu (registro em [`historico/auditoria-dez-2026.md`](historico/auditoria-dez-2026.md), seção "Alterações de DNS e DHCP pelo painel").

| ID | Requisito | Passos | Esperado | Obtido |
| --- | --- | --- | --- | --- |
| T-DNS-01 | RF-DNS-01 | Criar A descartável, consultar, alterar, restaurar, remover | Valor aplicado no BIND com serial novo | OK |
| T-DNS-02 | RF-DNS-03 | Consultar nome removido | NXDOMAIN | OK |
| T-DNS-03 | RF-DNS-02 | IPv4 fora da sub-rede; editar `console` | Recusado, zona intacta | OK |
| T-DNS-04 | §8.1 | Ubuntu: `resolvectl query site.empresa.test` e Firefox `http://site.empresa.test` sem entrada em `/etc/hosts` | Resolve pelo DNS recebido do DHCP; HTTP 200 | OK |
| T-DHCP-01 | RF-DHCP-01 | Ubuntu renova por Netplan | `.20` de `.10`, DNS `.10`; concessão aparece no painel | OK |
| T-DHCP-02 | RF-DHCP-02 | Reserva descartável: criar, atualizar, restaurar, remover; IP em conflito | Aplicada com `kea-dhcp4 -t`; conflito recusado | OK |

## Laboratório virtual

| ID | Requisito | Passos | Esperado | Obtido | Evidência |
| --- | --- | --- | --- | --- | --- |
| T-VDI-01 | RF-VDI-02/03, RNF-DES-02 | Operador solicita BASICO; reenvia com a mesma chave | Resposta imediata; SOLICITADA + REPETIDA; um único clone | OK: 0,6 s, `LAB-OPERADOR-5B1835` | Auditoria, `vdi-disponivel.png` |
| T-VDI-02 | RF-VDI-04 | Acompanhar até DISPONIVEL | IP do Kea + 3389 aberta antes de mostrar o comando RDP | OK: ~110 s, `192.168.100.100` | `vdi-disponivel.png` |
| T-VDI-03 | RF-VDI-03 | Admin (já com 1 VM) solicita outra | Recusa por cota | OK | Auditoria `VDI:COTA` |
| T-VDI-04 | RF-VDI-05 | Desligar, ligar (reconfere capacidade), desligar, excluir | Transições confirmadas pelo VirtualBox; clone removido | OK após correção (ver abaixo): ligar 5,1 s, desligar 12 s, excluir 0,8 s | `VBoxManage list vms` sem o clone |
| T-VDI-05 | RF-VDI-06 | Reiniciar o backend com VM registrada | Evento RECONCILIAR com o estado confirmado | OK: `LAB-ADMIN-F755A5` INICIANDO → DESLIGADA | Auditoria 07/12 13:36:21 |
| T-VDI-06 | RF-VDI-07 | Ubuntu: `xfreerdp3 /v:<ip> /u:vboxuser /p:<senha> /cert:ignore`, abrir um aplicativo, sair | Desktop gráfico | OK (manual, 07/12): `LAB-OPERADOR` em `192.168.100.101`, sessão GNOME no display :10 | `vdi-rdp-ubuntu.txt`, `vdi-rdp-ubuntu.png` |
| T-VDI-07 | RF-VDI-06, enunciado T-VDI-03 | Matar o agente VDI (1) com a solicitação a caminho e (2) durante o `clonevm`; religar pela tarefa agendada; proprietário exclui | EM_CRIACAO com RESULTADO_DESCONHECIDO enquanto o agente está fora; depois FALHA (sem VM) ou INTERROMPIDA (clone parcial); exclusão remove só o clone e a pasta da operação; auditoria preservada | OK (08/12) após correção do agente (cadastro preso em "criando") | `evidencias/vdi/interrupcao-agente.txt` |
| T-VDI-08 | RF-VDI-01, §8 passo 10 | AVANCADO pelo admin com amostragem do host a cada 2 s; conferir `nproc`, `free`, `hostnamectl` no convidado; comparar com BASICO | Recursos do perfil no convidado; tempos e consumo medidos por fonte | OK (08/12): AVANCADO pronta em 139 s (BASICO 138 s), 2 vCPU / 3,8 GiB visíveis; memória real do host 1,3 GB por VM em regime | `evidencias/vdi/carga-perfis.txt`, `carga-host-08-12.csv` |
| T-VDI-09 | RF-VDI-01, §8 passo 6 | Solicitar instância e conferir no convidado `hostnamectl`, `/etc/machine-id`, `ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub` | Hostname = nome da instância; machine-id e chaves de host diferentes da base e de outra instância | OK (08/12): `lab-operador-d91c39` e `lab-admin-e27582` com machine-ids distintos; chave SSH gerada no 1º boot | `evidencias/vdi-identidade.txt` |
| T-VDI-10 | RF-VDI-08 | Operador solicita BASICO; abrir **Laboratório virtual** a cada 6 s | Atribuído "1 vCPU · 2048 MiB" ao lado do medido: CPU do processo no host, RAM no host e no convidado, disco próprio; RECONCILIAR INICIANDO → DISPONIVEL na auditoria | OK (08/12): CPU 0,4–0,5 % do host, 1 283–1 293 MB no host, 548–552 de 1 974 MB no convidado, disco próprio 2 MB; pronta em 139 s | `evidencias/telas/vdi-medido.png`, `evidencias/vdi/carga-perfis.txt` |

Desvios encontrados e corrigidos em T-VDI-04: o desligamento devolvia 503 porque `showvminfo` falha por instantes durante o ACPI; a exclusão era recusada porque o snapshot da base passou a ter a ISO do Guest Additions anexada e os clones a herdavam. O agente agora tolera a falha transitória (até 30 s) e ejeta ISOs na criação e antes de excluir.

Desvios encontrados em T-VDI-06: (1) a primeira solicitação ficou em EM_CRIACAO com "Agente respondeu HTTP 503" porque `VBoxManage snapshot ... list` falhou uma vez (VBoxSVC ocupado com a GUI do VirtualBox aberta); o painel marcou FALHA após 4 min, como previsto. O agente passou a repetir até 3 vezes os comandos só de leitura (`showvminfo`, `snapshot list`, `list`, `guestproperty`) e a registrar o erro do VirtualBox; a nova solicitação ficou DISPONIVEL. (2) A senha digitada na caixa de login do XRDP chegou diferente ao PAM (`password check failed`); passando a senha no comando (`/p:`) a sessão abriu. (3) O XRDP abre a sessão padrão da imagem (GNOME), não o XFCE.

## Serviço exclusivo (PKI)

| ID | Requisito | Passos | Esperado | Obtido | Evidência |
| --- | --- | --- | --- | --- | --- |
| T-PKI-01 | RF-PKI-01 | Emitir `descartavel.empresa.test` | Novo serial VALIDO | OK (1004) | `pki/falha-3-reemissao.txt` |
| T-PKI-02 | RF-PKI-01 | Renovar 1004 e 1002 (em uso no Apache) | Novos 1005 e 1006; antigos REVOGADO; Apache recarregado | OK | `pki/renovacao.txt`, `pki-renovado.png` |
| T-PKI-03 | RF-PKI-02 | Teste TLS `console.empresa.test:8443` e `site.empresa.test:443` | `Verify return code: 0 (ok)` | OK | `pki/falha-1-nome.txt`, `tls-ok.png` |
| T-PKI-04 | RF-PKI-02 | Teste TLS `site.empresa.test:8443` (nome errado) | `62 (hostname mismatch)` | OK | `tls-nome-errado.png` |
| T-PKI-05 | RF-PKI-02 | Servidor temporário com certificado revogado 1001, com e sem CRL | Sem CRL: 0; com CRL: `23 (certificate revoked)` | OK | `pki/falha-2-revogado.txt` |
| T-PKI-06 | RF-PKI-03 | `tls_bench.py`, 3 rodadas × 12 cenários × 320 requisições | Sem erros; diferença mensurável | OK | `pki/tls_bench.csv`, [servico-exclusivo-pki.md](servico-exclusivo-pki.md) |
| T-PKI-07 | RF-PKI-02 | Cliente Ubuntu importa `ca-root.crt` no sistema (`update-ca-certificates`) e no Firefox e abre `https://console.empresa.test:8443` | Sem alerta | OK (manual, 07/12): `1 added`, Firefox sem alerta após remover exceção antiga | `pki/ubuntu-confianca.txt`, `pki-ubuntu-confianca.png` |

## Implantação e recuperação

| ID | Passos | Esperado | Obtido | Evidência |
| --- | --- | --- | --- | --- |
| T-IMP-01 | `instalar.sh` sobre o Debian existente | Agente sem root, chave SSH, `known_hosts`, certificado, `console.env`, migração do banco | OK; 3 usuários e 65 eventos preservados | `journalctl` (migração V1/V2) |
| T-IMP-02 | JAR anterior sobre cópia do banco migrado | Sobe, login, auditoria | OK | `evidencias/rollback-banco.txt` |
| T-IMP-03 | `git clone` em diretório limpo + `mvnw package` | Build e teste de contexto | OK | Seção "Reprodução" de [implantacao.md](implantacao.md) |

## Não testado nesta versão

- Duas instâncias VDI simultâneas (capacidade 2 configurada, não medida).
- Expiração absoluta de 8 h (verificada por leitura de código; a de inatividade usa o mecanismo padrão do Tomcat).
