# Roteiro da apresentação (10 minutos)

Preparação (antes de começar):

- Ligar Debian e Ubuntu; conferir `systemctl is-active console-n2 console-agent` e o agente VDI online no painel.
- Deixar uma instância VDI já DISPONIVEL para o operador (o clone leva ~2 min) e abrir no Ubuntu a página de login do painel em `https://console.empresa.test:8443`.
- No Ubuntu, CA importada no Firefox; terminal aberto.
- Abas no Windows: Visão geral (admin), Auditoria, `docs/servico-exclusivo-pki.md`.

| Tempo | Conteúdo | O que mostrar |
| --- | --- | --- |
| 0:00–1:00 | Problema e arquitetura | Cenário do Campus Acopiara; diagrama de componentes de [arquitetura.md](arquitetura.md); três máquinas e dois agentes |
| 1:00–3:00 | DNS e DHCP | No painel (operador): criar `demo A 192.168.100.10`; no Ubuntu `resolvectl query demo.empresa.test`; remover → NXDOMAIN; DHCP: concessão do Ubuntu e reserva `.20` |
| 3:00–6:00 | Laboratório virtual | **Iniciar logo no começo da fatia**: operador solicita BASICO (resposta imediata, envio duplo vira REPETIDA). Enquanto cria, mostrar a instância de apoio DISPONIVEL e abrir `xfreerdp3 /v:<ip> /u:vboxuser /p:<senha> /cert:ignore` no Ubuntu (passar a senha no comando), abrir um aplicativo no desktop e rodar `hostnamectl; nproc; free -h` (hostname da instância, recursos do perfil). Na tabela, recursos atribuídos × medidos. Mostrar cota (segunda solicitação recusada) e excluir a instância de apoio |
| 6:00–8:00 | Serviço exclusivo | PKI: renovar o certificado do site; teste TLS ok, nome errado (`site.empresa.test:8443` → 62); tabela do experimento: keep-alive −12 a −25 %, conexão nova −50 a −66 %, handshake ≈ 4 ms de CPU |
| 8:00–9:00 | Autorização, auditoria, recuperação | Leitor tentando operar → recusa; sino de notificações e Auditoria filtrada por RECUSADO e pela correlação de uma tarefa; parar SSH pelo painel (dados ficam desatualizados, alerta no sino) e iniciar pelo agente; **Servidores**: painel como `console-n2`, SSH como `console-exec` só com `n2-priv` (`evidencias/sudo-restrito.txt`) |
| 9:00–10:00 | Repositório e limites | README, `docs/`, tag `n2-entrega` e hash; limitações: um host, segredos antigos no histórico já trocados |

Plano B: se o clone não ficar pronto a tempo, usar a instância de apoio; se o agente VDI cair, mostrar o estado "Agente offline", religar a tarefa `ConsoleN2-VdiAgent` e a reconciliação (INTERROMPIDA/FALHA → excluir) na auditoria, como em `evidencias/vdi/interrupcao-agente.txt`.
