# Interfaces e contratos

## Painel (backend Spring)

Base: `https://<debian>:8443`. Autenticação por sessão (formulário `/login`). Toda requisição POST exige o campo `_csrf` da página. Rotas de página respondem HTML e, em erro de negócio, redirecionam com mensagem; rotas `/api/**` respondem JSON e devolvem **401** sem sessão e **403** sem permissão (sem redirecionar).

Cada resposta traz `X-Correlation-Id`. Um cliente pode enviar o próprio `X-Correlation-Id` (8–64 caracteres `[A-Za-z0-9-]`); o valor é usado na auditoria daquela requisição.

### API JSON

| Método e rota | Perfis | Resposta |
| --- | --- | --- |
| `GET /api/monitor` | todos | Última coleta do Debian (ver abaixo). Nunca dispara uma coleta nova: o coletor roda a cada 4 s em segundo plano. |
| `GET /api/tarefas/{id}` | todos | `{id, alvo, acao, status, emAndamento, estadoAntes, estadoDepois, duracaoMs, mensagem}`; 404 se não existir |

Campos de `/api/monitor`:

| Campo | Significado |
| --- | --- |
| `agora`, `intervaloMs` | Horário da resposta e intervalo do coletor (4000) |
| `fonte` | `SSH console-exec@192.168.100.10 · /proc/stat, /proc/meminfo, df, systemctl` – origem das medidas |
| `sshOk`, `falhasConsecutivas`, `erro` | Resultado da última tentativa de coleta |
| `ultimaColetaValida` | Horário da última coleta bem-sucedida (o painel marca desatualizado após 3 ciclos sem ela) |
| `cpuPct` | % de CPU ocupada, delta de `/proc/stat` em 500 ms |
| `ramPct`, `ramUsadaMb`, `ramTotalMb` | Memória sem cache (`MemTotal - MemAvailable`) |
| `discoPct` | Ocupação de `/` |
| `uptimeSeg`, `hostname` | Do Debian |
| `services` | Mapa unidade → `active`/`inactive`/`failed`/`unknown`; `unknown` quando a coleta falhou |
| `http` | `{alvo, status, latenciaMs, medidoEm}`: GET em `http://192.168.100.10/` feito **a partir do Debian** (latência do Apache local, não da aplicação inteira) |

### Rotas de página e operação

| Rota | Método | Perfis | Parâmetros e validação | Resultado |
| --- | --- | --- | --- | --- |
| `/servicos/operar` | POST | admin, operador (parar `ssh`: admin) | `servico` ∈ {apache2, vsftpd, postfix, dovecot, ssh, bind9, kea-dhcp4-server}; `acao` ∈ {start, stop, restart}; `chave` `^[A-Za-z0-9-]{8,64}$` | 302 para `/tarefas/{id}`. Mesma chave → mesma tarefa. Serviço com tarefa em andamento → recusa. |
| `/servicos/configurar` | POST | admin | `servico`,`parametro` na lista; `valor` inteiro na faixa (vsftpd `max_clients` 1–500; Postfix `message_size_limit` 1–100 MB; Dovecot `mail_max_userip_connections` 1–100; SSH `MaxAuthTries` 1–20) | Backup, aplica, valida (`sshd -t`, `postconf`, `doveconf`), reinicia, confere `is-active`; falha → restaura e RECUSADO |
| `/servicos/configurar/restaurar` | POST | admin | `versaoId` | Aplica o valor anterior pelo mesmo fluxo |
| `/dns/operar/salvar`, `/remover`, `/restaurar` | POST | admin, operador | nome, tipo A/CNAME/TXT, valor | Zona validada com `named-checkzone`, serial avançado e conferido |
| `/dhcp/operar/reservar`, `/remover`, `/restaurar` | POST | admin, operador | MAC, IPv4 da sub-rede fora da faixa dinâmica, nome | Configuração testada com `kea-dhcp4 -t` antes de aplicar |
| `/vdi/solicitar` | POST | admin, operador | `perfil` BASICO/AVANCADO, `chave` | Responde em < 1 s; clone assíncrono |
| `/vdi/operar` | POST | proprietário ou admin | `id`, `acao` ∈ {ligar, desligar, excluir} conforme o estado | Confirmação do agente |
| `/pki/operar/inicializar` | POST | admin | — | Cria a CA se não existir |
| `/pki/emitir` | POST | admin, operador | `cn` `^[a-zA-Z0-9.-]{3,64}$`, SAN DNS/IP opcionais, `dias` 30–825, `instalarApache` | Certificado assinado; Apache testado antes de reiniciar |
| `/pki/renovar`, `/pki/revogar` | POST | admin, operador | `serial` hexadecimal | CRL regenerada e publicada |
| `/pki?testeHost=&testePorta=` | GET | todos | host `^[a-zA-Z0-9.-]+$`, porta 443 ou 8443 | Saída do `openssl s_client` com cadeia, nome e CRL |
| `/email?conta=&pasta=&uid=&responder=` | GET | todos, só caixas atribuídas | `conta` atribuída ao usuário, `pasta` ∈ {INBOX, Sent}, `uid` IMAP numérico | Lista as 30 últimas; abrir marca como lida (auditoria `LER_MENSAGEM`, sem corpo); `responder` pré-preenche destinatário, `Re:` e citação |
| `/email/enviar` | POST | admin, operador com a caixa atribuída | `remetente` atribuído, `destinatario` e-mail válido, assunto ≤ 150, texto ≤ 5000; resposta: `emRespostaA` e `referencias` no formato `<id>` | Três evidências separadas; resposta leva `In-Reply-To`/`References` (auditoria `RESPONDER`) |
| `/arquivos/upload` | POST | admin, operador | Arquivo ≤ 25 MB, nome sem caminho | FTP + SHA-256 comparado |
| `/ssh/hostname`, `/ssh/restore` | POST | admin | Hostname RFC 1123 | `hostnamectl` |
| `/usuarios/criar`, `/{id}/atualizar`, `/{id}/senha` | POST | admin | perfil na lista, caixas na lista, senha 8–72 | Auditado |
| `/logs` | GET | todos | `service` na lista, `lines` 100/500/1000/2000, `nivel` todos/aviso/erro, `q` ≤ 80, `pagina` | 50 linhas por página |
| `/auditoria`, `/auditoria/exportar.csv` | GET | admin (tudo), operador (próprias) | `usuario`, `resultado`, `q`, `pagina` | CSV `;` com fórmulas neutralizadas |
| `/servidores` | GET | todos | — | Debian gerenciado (teste SSH, agente, serviços, métricas) e host de virtualização (inventário do agente VDI) |
| `/notificacoes` | GET | todos (admin: todos os eventos; demais: os próprios) | — | Alertas atuais e eventos de 7 dias derivados da auditoria |
| `/notificacoes/vistas` | POST | todos | `voltar` (caminho interno `^/[a-z0-9/-]{0,60}$`) | Marca as notificações como vistas na sessão e volta à página |

### Repetição de solicitações

- Formulários que alteram estado carregam uma `chave` gerada no navegador (`crypto.getRandomValues`) no primeiro envio. Reenvio do mesmo formulário reutiliza a chave; o backend devolve a tarefa/instância já registrada e audita como `REPETIDA`.
- O botão é desabilitado após o envio.
- Após POST o servidor sempre redireciona (PRG); atualizar a página não reenvia a ação.

### Códigos e mensagens

Páginas: sucesso e erro aparecem como alerta textual. A API usa 200, 401, 403, 404. Mensagens de erro não expõem stack trace (`server.error.include-stacktrace=never`).

## Agente de serviços (Debian)

Código: [`infra/debian/console-agent/agent.py`](../infra/debian/console-agent/agent.py).

| Item | Valor |
| --- | --- |
| Endereço | `http://192.168.100.10:8090/` |
| Autenticação | Cabeçalho `X-Agent-Token` (64 hex), comparação `hmac.compare_digest` |
| Origem aceita | `127.0.0.1`, `192.168.100.10` (variável `CONSOLE_AGENT_ORIGENS`) |
| Corpo | `{"servico": "<lista>", "acao": "start|stop|restart|is-active"}`, máximo 1024 bytes |
| Execução | `systemctl --no-ask-password <acao> <servico>` com lista de argumentos, timeout 30 s; autorização por polkit |

| HTTP | Corpo | Quando |
| --- | --- | --- |
| 200 | `{"sucesso": true, "estadoAtual": "active", "detalhe": ""}` | Executado (ou consulta `is-active`) |
| 400 | `{"sucesso": false, "erro": "..."}` | JSON inválido, serviço ou ação fora da lista |
| 403 | `{"sucesso": false, "erro": "origem não autorizada" \| "token inválido"}` | |
| 405 | | GET |
| 500 | `{"sucesso": false, "estadoAtual": "...", "detalhe": "<stderr>"}` | `systemctl` retornou erro |
| 504 | `{"sucesso": false, "estadoAtual": "unknown", ...}` | `systemctl` não terminou em 30 s |

Do lado do painel (`DebianAgentService`): conexão 4 s, resposta 25 s. Timeout ou erro de rede → `ResultadoDesconhecidoException`; o `TarefaService` então consulta `is-active` e só marca CONCLUIDA se o estado esperado for confirmado.

## Agente VDI (Windows)

Código: [`infra/windows/vdi_agent.py`](../infra/windows/vdi_agent.py).

| Item | Valor |
| --- | --- |
| Endereço | `http://192.168.56.1:8095` |
| Autenticação | `X-Vdi-Token` (64 hex), `hmac.compare_digest`; origem única `192.168.56.10` |
| Concorrência | Uma alteração por vez (`criar/ligar/desligar/excluir`); outra simultânea recebe 409. `status` não bloqueia. |
| Timeout de leitura do socket | 6 s |

| Rota | Corpo | Resposta 200 |
| --- | --- | --- |
| `GET /inventario` | — | `{cpusHost, ramLivreMb, discoLivreGb, vmsAtivas, baseDisponivel}` |
| `POST /` `criar` | `{acao, nome: "LAB-<A-Z0-9>{1,32}-<6 hex>", cpus: 1\|2, ramMb: 2048\|4096}` | `{uuid}` |
| `POST /` `status` | `{acao, nome, uuid}` | `{uuid, estado: criando\|interrompida\|running\|poweroff\|aborted\|saved, mac, ip}`; com `running`, também `consumo: {cpuHostPct, ramHostMb, ramConvidadoUsadaMb, ramConvidadoTotalMb, discoMb, periodoS: 5, fonte: "VBoxManage metrics"}` (vazio até fechar o 1º período de 5 s) |
| `POST /` `ligar` / `desligar` / `excluir` | `{acao, nome, uuid}` | `{uuid, estado}` |

Na partida, o agente marca como `interrompida` todo cadastro que ficou em `criando` (agente encerrado no meio da clonagem). `excluir` de uma instância `interrompida` desliga o clone parcial, se ele foi registrado, e remove só o clone e a pasta dela.

| HTTP | Quando |
| --- | --- |
| 400 | Ação, nome ou perfil inválido; JSON incompleto |
| 403 | Origem ou token |
| 404 | Instância sem cadastro no agente |
| 409 | Estado incompatível, base ligada, capacidade insuficiente, mídia fora da pasta, outra alteração em curso |
| 503 | VirtualBox não confirmou (o painel trata como resultado desconhecido e reconcilia por `status`) |

Timeouts usados pelo painel: `criar` 175 s (em segundo plano), `ligar/desligar/excluir` 45 s, `status` 5 s, inventário 4 s.

## Camada SSH

`SshService` é o único ponto que abre SSH.

- Autenticação: `publickey` com `/etc/console-n2/ssh/id_ed25519`; `password` só como alternativa se a chave faltar.
- Host: `StrictHostKeyChecking=yes` com `/etc/console-n2/ssh/known_hosts`; sem o arquivo a conexão é recusada.
- `executar(cmd, entrada, timeout)` devolve `{codigo, saida, erro, duracaoMs}`; código `-1` falha de conexão, `-2` timeout.
- `priv(operacao, args...)` executa `sudo -n /usr/local/lib/console-n2/n2-priv <operacao> '<arg>'...`. O painel não envia scripts nem senha: só o nome de uma operação da lista fixa e argumentos já validados, que o `n2-priv` valida de novo (código 2 = recusado, sem alteração).
- Logs: somente as fontes do mapa `LOGS` (geral, apache2, vsftpd, postfix, dovecot, ssh, bind9, kea-dhcp4-server, console-agent, pki), lidos sem sudo pelos grupos `adm` e `systemd-journal`, no máximo 2000 linhas.
