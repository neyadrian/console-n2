# Testes de ponta a ponta

Scripts Playwright que operam o painel implantado como um usuário faria, a partir do Windows. Alteram o ambiente real (reiniciam serviços, criam e excluem uma VM, emitem certificados): rodar só no laboratório.

```powershell
py -m venv .venv; .\.venv\Scripts\pip install playwright paramiko
$env:CONSOLE_URL = "https://192.168.56.10:8443"
$env:CONSOLE_SENHA = "<senha das contas de teste admin/operador/leitor>"
.\.venv\Scripts\python t01_funcional.py ..\..\evidencias\telas
```

Usam o Microsoft Edge instalado (`channel="msedge"`). Os scripts aceitam o certificado da CA do laboratório sem importá-la (`ignore_https_errors`), porque o objetivo é testar o painel; a validação TLS é testada separadamente em T-PKI.

| Script | Testes ([testes.md](../../docs/testes.md)) | Efeito no ambiente |
| --- | --- | --- |
| `t01_funcional.py` | Sessão, cabeçalhos, SSH, tarefas/idempotência/concorrência, logs, auditoria/CSV, usuários, e-mail, permissões, PKI, VDI, dashboard | Reinicia vsftpd; cria um usuário operador de teste; envia um e-mail |
| `t02_ssh_recuperacao.py` | Parar e iniciar SSH pelo agente | SSH fica parado ~15 s |
| `t03_configuracao.py` | Alteração, recusa e restauração de configuração | Reinicia ssh e vsftpd; restaure os valores ao final |
| `t04_pki_falha.py` | `nome`: teste TLS ok/nome errado; `reemitir`: nova emissão | Emite certificado `descartavel` |
| `t05_pki_renovacao.py` | Renovação de seriais | Novos seriais; Apache recarregado se usar o certificado |
| `t06_vdi_solicitacao.py` | Solicitação assíncrona, envio duplo, prontidão | Cria uma VM |
| `t07_vdi_ciclo.py` | Ligar, desligar, excluir | Exclui a VM do operador |
| `t08_bloqueio_login.py` | Bloqueio após 5 falhas | Bloqueia a origem por 10 min (reiniciar o painel libera) |

Teste de carga do serviço exclusivo: [`infra/experimentos/tls_bench.py`](../../infra/experimentos/tls_bench.py).
