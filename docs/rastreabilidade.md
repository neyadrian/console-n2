# Rastreabilidade

Versão de todas as linhas: tag `entrega-final-n2` (ver [implantacao.md](implantacao.md#9-identificação-da-versão-entregue)). Testes e evidências descritos em [testes.md](testes.md); evidências em `evidencias/`.

| Requisito | Componente | Teste | Evidência |
| --- | --- | --- | --- |
| RF-SES-01 | `SecurityConfig`, `login.html` | T-SEG-01, T-PERM-* | `t01-funcional.txt` |
| RF-SES-02 | `FiltroSessao`, `SecurityConfig.logout`, `server.servlet.session.*` | T-SES-02 | `sessao-propriedade.txt` |
| RF-SES-03 | `LimitadorLogin`, `FiltroSessao` | T-SES-01 | `login-bloqueio.txt`, `login-bloqueado.png` |
| RF-USR-01 | `UsuarioController`, `UsuarioService`, `usuarios.html` | T-USR-01 | `telas/usuarios.png`, `sessao-propriedade.txt` |
| RF-MON-01 | `DebianMetricsService`, `MonitorApiController`, `dashboard.js` | T-MON-01 | `telas/dashboard.png` |
| RF-MON-02 | `dashboard.js` (3 ciclos), `servicos.html` (desconhecido) | T-SSH-02 | `ssh-parado-dashboard.png` |
| RF-NAV-01 | `ServidoresController`, `servidores.html`, `chrome.html` (barra e menu) | T-NAV-01 | `telas/servidores.png` |
| RF-NOT-01 | `NotificacaoService`, `AuditoriaRepository.notificacoes`, `GlobalModelAdvice`, `notificacoes.html` | T-NOT-01 | `telas/notificacoes.png` |
| RF-SRV-01 | `TarefaService`, `DebianAgentService`, `console-agent` | T-SRV-01 | `telas/tarefa.png` |
| RF-SRV-02 | `TarefaService.solicitar`, `console.js` (chave) | T-SRV-02, T-SRV-03 | `t01-funcional.txt` item 3 |
| RF-SRV-03 | `TarefaService.executar/reconciliarAoIniciar` | Revisão de código; T-SSH-02 (verificação posterior) | `ssh-recuperacao.txt` |
| RF-SRV-04 | `ServicoConfigService`, `ConfiguracaoVersao` | T-SRV-04 | `config-servicos.txt`, `servicos-config.png` |
| RF-FTP-01 | `FtpService`, `FtpController` | T-FTP-01 | `base/t-base.txt`, `base/ftp-upload.png` |
| RF-MAIL-01 | `EmailService.enviar` | T-MAIL-01, T-MAIL-02 | `telas/email.png`, `base/t-base.txt`, `base/email-*.png` |
| RF-MAIL-02 | `EmailController`, `Usuario.caixasEmail` | T-PERM-03 | `t01-funcional.txt` item 7 |
| RF-SSH-01 | `SshService.testarConexao`, `/etc/console-n2/ssh` | T-SSH-01 | `telas/ssh.png` |
| RF-SSH-02 | `ServicoConfigService` (ssh) | T-SRV-04 | `config-servicos.txt` |
| RF-SSH-03 | `console-agent`, `TarefaService` | T-SSH-02 | `ssh-recuperacao.txt` |
| RF-DNS-01..03 | `DnsService`, `alterar_rede.py`, BIND | T-DNS-01..04 | [`historico/auditoria-dez-2026.md`](historico/auditoria-dez-2026.md) (05/12) |
| RF-DHCP-01..02 | `DhcpService`, `alterar_rede.py`, Kea | T-DHCP-01..02 | [`historico/auditoria-dez-2026.md`](historico/auditoria-dez-2026.md) (05/12) |
| RF-VDI-01 | `vdi.html`, `VdiService`, `config.json` do agente | T-VDI-01, T-VDI-08 | `vdi-disponivel.png`, `vdi/carga-perfis.txt` |
| RF-VDI-02 | `VdiService.provisionar`, `vdi_agent.py criar` | T-VDI-01 | `vdi-disponivel.png`, auditoria |
| RF-VDI-03 | `VdiService.solicitarNovaVm`, `InstanciaVdi.chaveSolicitacao` | T-VDI-01, T-VDI-03 | auditoria (SOLICITADA/REPETIDA, VDI:COTA) |
| RF-VDI-04 | `VdiService.atualizarProntidao` | T-VDI-02 | `vdi-disponivel.png` |
| RF-VDI-05 | `VdiService.operarInstancia`, `vdi_agent.py operar` | T-VDI-04, T-PERM-04 | `sessao-propriedade.txt` |
| RF-VDI-06 | `VdiService.reconciliarAoIniciar`, `VdiService.atualizarProntidao`, `vdi_agent.py` (`recuperar_interrompidas`) | T-VDI-05, T-VDI-07 | auditoria RECONCILIAR, `vdi/interrupcao-agente.txt` |
| RF-VDI-07 | XRDP na base, Kea | T-VDI-06 | `vdi-rdp-ubuntu.txt` |
| RF-VDI-08 | `vdi_agent.py` (`consumo`, VBoxManage metrics), `VdiService.consumoMedido`, `vdi.html` | T-VDI-10 | `telas/vdi-medido.png` |
| RF-PKI-01 | `PkiService` (inicializar/emitir/renovar/revogar) | T-PKI-01, T-PKI-02 | `pki/renovacao.txt`, `pki-renovado.png` |
| RF-PKI-02 | `PkiService.testarHandshakeTls` | T-PKI-03..05 | `pki/falha-*.txt`, `tls-*.png` |
| RF-PKI-03 | `infra/experimentos/tls_bench.py` | T-PKI-06 | `pki/tls_bench.csv`, `cpu_durante_carga.txt` |
| RF-LOG-01 | `LogsController`, `SshService.obterLogs` | T-LOG-01 | `telas/logs.png` |
| RF-AUD-01 | `AuditoriaService`, `FiltroSessao` (correlação) | T-AUD-02 | `telas/tarefa.png` |
| RF-AUD-02 | `AuditoriaController` | T-AUD-01, T-PERM-01 | `telas/auditoria.png` |
| RNF-SEG-01 | `ConectorHttpsConfig`, `application.properties`, `instalar.sh` passo 4 | T-SEG-01, T-SEG-02 | `t01-funcional.txt` item 1 |
| RNF-SEG-02 | `application.properties`, `console.env` | Revisão: `git grep` sem segredos na tag | — |
| RNF-SEG-03 | `SshService.abrirSessao` | T-SSH-01 | `telas/ssh.png` |
| RNF-SEG-04 | `agent.py`, `50-console-agent.rules` | T-SSH-02 (agente sem root executando) | `journalctl -u console-agent` |
| RNF-SEG-05 | `SshService.priv`, `infra/debian/console-n2/n2-priv`, `sudoers-console-n2`, `console-n2.service`, `instalar.sh` passo 2 | T-SEG-03 | `sudo-restrito.txt` |
| RNF-OPE-01 | `infra/debian/instalar.sh` | T-IMP-01 | — |
| RNF-OPE-02 | `db/migration` | T-BUILD-01, T-IMP-01, T-IMP-02 | `rollback-banco.txt` |
