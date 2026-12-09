# Evidências

Resultados sanitizados dos testes de [docs/testes.md](../docs/testes.md). Capturas usam apenas contas e dados do laboratório; nenhuma contém senha ou token.

| Arquivo | Teste | Data |
| --- | --- | --- |
| `base/t-base.txt`, `base/*.png` | Base preservada: FTP (upload pelo painel, publicação Apache, SHA-256) e e-mail (envio, leitura, resposta e nova sessão), com conferência no Debian; visão geral sem CDN | 09/12/2026 |
| `t01-funcional.txt`, `telas/*.png` | Bateria funcional (sessão, tarefas, logs, auditoria, usuários, e-mail, permissões, VDI, visão geral) | 07/12/2026 |
| `sessao-propriedade.txt` | Logout, conta desativada, VM de outro usuário | 07/12/2026 |
| `login-bloqueio.txt`, `login-bloqueado.png` | Bloqueio após 5 tentativas | 07/12/2026 |
| `config-servicos.txt`, `servicos-config.png` | Alteração, recusa e restauração de configuração | 07/12/2026 |
| `ssh-recuperacao.txt`, `ssh-parado-dashboard.png` | Parar e religar o SSH pelo agente | 07/12/2026 |
| `vdi-disponivel.png` | Instância VDI pronta com comando RDP | 07/12/2026 |
| `rollback-banco.txt` | JAR anterior com banco migrado | 07/12/2026 |
| `pki/tls_bench.csv`, `tls_bench.log`, `tls_bench_resumo.md`, `cpu_durante_carga.txt` | Experimento HTTP × HTTPS | 07/12/2026 |
| `pki/falha-1-nome.txt`, `tls-ok.png`, `tls-nome-errado.png`, `tls-apache.png` | Teste de confiança e nome errado | 07/12/2026 |
| `pki/falha-2-revogado.txt` | Certificado revogado detectado pela CRL | 07/12/2026 |
| `pki/falha-3-reemissao.txt`, `pki-reemitido.png` | Reemissão | 07/12/2026 |
| `pki/renovacao.txt`, `pki-renovado.png` | Renovação com recarga do Apache | 07/12/2026 |
| `vdi-rdp-ubuntu.txt`, `vdi-rdp-ubuntu.png` | Sessão RDP do Ubuntu numa instância VDI | 07/12/2026 |
| `pki/ubuntu-confianca.txt`, `pki-ubuntu-confianca.png` | CA importada no Ubuntu e no Firefox | 07/12/2026 |
| `pki/ca-root.crt` | Certificado público da CA (não é segredo) | 07/12/2026 |
| `sudo-restrito.txt` | Painel sem sudo irrestrito: conta `console-exec` limitada ao `n2-priv` | 08/12/2026 |
| `vdi/carga-perfis.txt`, `vdi/carga-host-08-12.csv` | Tempo até prontidão e consumo do host com BASICO e AVANCADO | 08/12/2026 |
| `vdi/interrupcao-agente.txt` | Agente VDI interrompido e retomado (T-VDI-03 do enunciado) | 08/12/2026 |
| `vdi-identidade.txt` | Hostname, machine-id e chaves próprios em cada clone | 08/12/2026 |
