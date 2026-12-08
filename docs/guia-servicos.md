# Guia dos serviços do Console N2

Este guia percorre **todos os serviços do sistema**: os módulos do painel e os serviços de rede que eles operam. Cada seção diz o que o serviço faz, quem pode usar, onde ele roda, e traz **um exemplo completo** feito no painel, com a forma de conferir o efeito no servidor ou no cliente.

Convenções:

- **Painel:** `https://console.empresa.test:8443` (no Ubuntu) ou `https://192.168.56.10:8443` (no Windows).
- **Perfis:** `admin` (administrador), `operador`, `leitor`. As senhas não estão no repositório.
- Comandos marcados **Ubuntu** rodam no Ubuntu-Cliente; **Debian** rodam no Debian-Servidor como `vboxuser`; **Windows** rodam no host físico, no PowerShell.
- Toda ação que altera algo pede **confirmação**. O diálogo mostra o servidor, o serviço e a consequência. Toda ação, inclusive as recusadas, vai para a **Auditoria** com um identificador de correlação.

## Mapa rápido

| # | Serviço / módulo | Software | Onde roda | Porta | Quem opera no painel |
| --- | --- | --- | --- | --- | --- |
| 1 | Login e sessão | Spring Security | Debian (painel) | 8443/tcp | Todos |
| 2 | Visão geral (monitoramento) | Coletor próprio por SSH | Debian | — | Todos (leitura) |
| 3 | Servidores | Painel + agentes | Debian e Windows | — | Todos (leitura) |
| 4 | Serviços (ciclo de vida) | `console-agent` + systemd | Debian | 8090/tcp (interno) | Admin, operador |
| 5 | Configurações de serviços | `n2-priv config-*` | Debian | — | Admin |
| 6 | Tarefas | Fila no SQLite | Debian | — | Todos (leitura) |
| 7 | Site web | Apache 2.4 | Debian | 80, 443/tcp | Todos (estado), admin/operador (operar) |
| 8 | DNS | BIND 9.20 | Debian | 53/udp+tcp | Admin, operador |
| 9 | DHCP | Kea DHCPv4 2.6 | Debian | 67/udp | Admin, operador |
| 10 | Laboratório virtual (VDI) | VirtualBox 7.2 + agente VDI + XRDP | Windows (host) | 8095/tcp (agente), 3389/tcp (clones) | Admin, operador |
| 11 | Certificados (PKI) | OpenSSL `ca` + Apache `mod_ssl` | Debian | 80 (`/pki/`), 443 | Admin, operador (criar CA: admin) |
| 12 | Arquivos FTP | vsftpd 3.0 | Debian | 21/tcp | Admin, operador |
| 13 | E-mail | Postfix 3.10 + Dovecot 2.4 | Debian | 25/tcp, 143/tcp | Quem tem a caixa atribuída |
| 14 | Acesso SSH | OpenSSH 10 | Debian | 22/tcp | Todos (teste), admin (hostname) |
| 15 | Logs técnicos | journald / arquivos | Debian | — | Todos |
| 16 | Notificações | Derivadas da auditoria e do monitor | Debian | — | Todos |
| 17 | Auditoria | SQLite | Debian | — | Admin (tudo), operador (próprias) |
| 18 | Usuários | SQLite (BCrypt) | Debian | — | Admin |

---

## 1. Login e sessão

**O que é:** a porta de entrada. Identifica o usuário, aplica o perfil e controla a sessão.

**Regras:**

- Senhas guardadas com BCrypt (custo 12).
- 5 senhas erradas em 10 minutos bloqueiam o usuário **e** o endereço de origem por 10 minutos.
- A sessão expira após 15 min sem uso ou 8 h no total. Uma ação enviada com a sessão vencida **não é executada**: o painel volta ao login.
- Cookie `Secure; HttpOnly; SameSite=Strict`, proteção CSRF em todo POST, HTTPS obrigatório (a porta 8080 só redireciona para 8443).

**Exemplo: entrar, conferir o perfil e sair**

1. No Ubuntu, abra `https://console.empresa.test:8443`.
2. Entre como `operador`. No canto superior direito aparece **operador · OPERADOR**.
3. Abra o menu do usuário e clique em **Sair**. A tela volta ao login com "Sessão encerrada".
4. Tente uma senha errada: a mensagem é genérica ("Usuário ou senha inválidos") e não diz qual dos dois errou.

**Conferir:** Auditoria (como admin), filtre por `LOGIN`: aparecem `LOGIN SUCESSO`, `LOGOUT` e `LOGIN FALHA`, cada um com horário e origem.

---

## 2. Visão geral (monitoramento)

**O que é:** o painel de saúde do Debian. Mostra CPU, memória, disco, tempo ligado, latência HTTP do Apache e o estado dos 7 serviços.

**Como funciona:**

- Um coletor no backend abre **uma** sessão SSH a cada **4 s** e lê `/proc/stat`, `/proc/meminfo`, `df` e `systemctl is-active`.
- A página consulta `/api/monitor` no mesmo ritmo.
- Cada valor mostra a **origem** (ex.: `SSH console-exec@192.168.100.10 · /proc/stat…`), a **unidade** e o **horário** da coleta.
- Se passarem **3 ciclos sem coleta válida**, o painel marca "desatualizado", mostra um aviso com o motivo e passa o estado dos serviços para **desconhecido**. Falta de comunicação não é tratada como serviço parado.
- A latência é a de um `GET http://192.168.100.10/` feito **a partir do Debian**: mede o Apache local, não a aplicação inteira.

**Exemplo: ver o painel reagir a uma carga**

1. Entre como `leitor` e abra **Visão geral**.
2. No Debian, gere carga por 20 s: `timeout 20 sh -c 'while :; do :; done'`.
3. A linha azul (CPU) do gráfico sobe em até 4 s e desce quando a carga termina. O gráfico rola continuamente; cada ponto, ao passar o mouse, mostra o horário da coleta.

**Conferir:** `top` no Debian mostra a mesma faixa de CPU.

---

## 3. Servidores

**O que é:** o inventário das máquinas que o console controla. O servidor selecionado (**Debian-Servidor 192.168.100.10**) aparece sempre na barra superior, em todas as páginas.

**O que mostra:**

- **Debian gerenciado:** canal SSH (conta `console-exec`, autenticação por chave, impressão digital verificada), agente de serviços, métricas e os 7 serviços.
- **Host de virtualização (Windows):** agente VDI online/offline, CPUs, RAM e disco livres, VMs ativas e vagas do laboratório.

**Exemplo:** como `admin`, clique em **Servidores** (ou no nome do servidor na barra superior). Confira:

- "Autenticação: chave pública (id_ed25519)";
- a impressão digital `SHA256:…` igual à do servidor;
- "Agente VDI: online", com a RAM livre do host.

**Conferir (Debian):** `ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub` mostra a mesma impressão digital.

---

## 4. Serviços: iniciar, reiniciar, parar

**O que é:** o ciclo de vida das unidades systemd permitidas: `apache2`, `vsftpd`, `postfix`, `dovecot`, `ssh`, `bind9` e `kea-dhcp4-server`.

**Como funciona:**

- O painel não usa SSH para isso. Ele chama o **`console-agent`** (HTTP 8090, token de 256 bits, origem restrita), que roda sem root e tem permissão polkit só para esses verbos e unidades.
- Cada clique vira uma **tarefa** com identificador e chave contra envio duplo. Duas operações ao mesmo tempo no mesmo serviço são recusadas.
- O painel lê o estado antes, executa, consulta de novo por até 10 s e só mostra sucesso quando o estado esperado é **confirmado**.
- Se o agente não responder, a tarefa fica **RESULTADO_DESCONHECIDO**, sem fingir sucesso nem falha.
- Parar o `ssh` é permitido só ao administrador.

**Exemplo: reiniciar o FTP**

1. Como `operador`, abra **Serviços** e, na linha `vsftpd`, clique em **Reiniciar**.
2. Confirme o diálogo "Reiniciar vsftpd em Debian-Servidor? Conexões ativas podem ser interrompidas."
3. O painel abre `/tarefas/{id}`, que se atualiza sozinha: **SOLICITADA → EM_EXECUCAO → CONCLUIDA**, com "antes: active / depois: active" e a duração (ex.: 362 ms).

**Conferir (Debian):** `systemctl show vsftpd -p ActiveEnterTimestamp` mostra o horário do reinício.

**Exemplo de recuperação: parar e religar o SSH** (o próprio canal do painel)

1. Como `admin`, em **Serviços › ssh**, clique em **Parar** e confirme.
2. Em até 12 s a **Visão geral** mostra "desatualizado". Os serviços passam a **desconhecido**, e o sino mostra o alerta.
3. Em **Serviços › ssh**, clique em **Iniciar**. O comando vai pelo agente HTTP, que não depende do SSH. A coleta volta no ciclo seguinte.

Contingência, se o agente também estiver parado: no console da VM, rode `sudo systemctl start ssh console-agent`.

---

## 5. Configurações de serviços (versionadas)

**O que é:** a alteração de um parâmetro por serviço, por formulário, com faixa validada:

| Serviço | Parâmetro | Faixa | Validação antes de aplicar |
| --- | --- | --- | --- |
| vsftpd | `max_clients` | 1–500 | Reinício e `is-active` |
| Postfix | `message_size_limit` | 1–100 MB | `postconf` / `postfix check` |
| Dovecot | `mail_max_userip_connections` | 1–100 | `doveconf -n` |
| OpenSSH | `MaxAuthTries` | 1–20 | `sshd -t` e **nova conexão SSH** |

**Fluxo:**

1. O painel valida a faixa.
2. O `n2-priv` (como root) valida de novo e copia o arquivo (`*.console-n2.<carimbo>`).
3. O valor é aplicado, validado e o serviço é reiniciado.
4. Se algo falhar, o backup é restaurado e o resultado é **RECUSADO**.
5. A versão anterior fica no banco e pode ser **restaurada** pelo painel.

**Exemplo: reduzir as tentativas de autenticação do SSH**

1. Como `admin`, em **Serviços › Configurações**, escolha `ssh / MaxAuthTries`, digite `5` e clique em **Aplicar**.
2. Resultado: "MaxAuthTries de ssh atualizada de 6 para 5; serviço reiniciado e ativo; nova conexão SSH confirmada."
3. Tente `99`: recusado ("deve estar entre 1 e 20"), sem tocar no arquivo.
4. Em **Alterações recentes**, clique em **Restaurar** na linha 6→5. O valor volta para 6.

**Conferir (Debian):** `sudo sshd -T | grep -i maxauthtries`.

---

## 6. Tarefas

**O que é:** o histórico das operações longas. Cada tarefa tem:

- identificador;
- quem pediu e com qual perfil;
- estados **SOLICITADA, EM_EXECUCAO, CONCLUIDA, FALHA, RESULTADO_DESCONHECIDO**;
- estado antes/depois, duração e identificador de correlação.

**Exemplo:** depois do reinício do vsftpd, abra **Tarefas** e clique no número da tarefa. Copie a correlação e cole em **Auditoria › Recurso, ação ou correlação**. Aparecem juntos o pedido (SOLICITADA) e o resultado (SUCESSO).

**Repetição:** se o mesmo formulário for reenviado (F5 ou duplo clique), o backend devolve **a mesma tarefa** e registra `REPETIDA`.

---

## 7. Site web (Apache)

**O que é:** o site da empresa (`http://site.empresa.test`). O mesmo Apache publica:

- o HTTPS do site (443), com certificado emitido pela CA interna;
- a pasta `/pki/` (certificado raiz e CRL).

**Exemplo:**

1. No Ubuntu, abra `http://site.empresa.test` (resolvido pelo DNS interno, sem `/etc/hosts`).
2. Depois abra `https://site.empresa.test`: abre sem alerta, porque o Ubuntu confia na CA.
3. No painel, a **Visão geral** mostra "Apache · tempo de resposta" com `HTTP 200` e a latência.

**Conferir (Ubuntu):** `curl --fail --max-time 5 http://site.empresa.test/`.

---

## 8. DNS (BIND 9)

**O que é:** o servidor de nomes da rede do laboratório:

- zona direta `empresa.test` (SOA, NS `ns1`, MX 10 `mail`, A de `ns1`, `site`, `mail`, `console`);
- zona reversa `100.168.192.in-addr.arpa`;
- só responde e faz recursão para `127.0.0.0/8` e `192.168.100.0/24`. Não é resolvedor aberto.

**O que o painel faz:**

- lista os registros e permite criar, alterar e remover registros **A, CNAME e TXT**;
- valida nome, tipo, IPv4 da sub-rede e duplicidade;
- protege os nomes de infraestrutura (`@`, `ns1`, `mail`, `site`, `console`);
- gera a zona com **serial novo**, valida com `named-checkzone`, recarrega e confere o serial respondido;
- guarda a versão anterior para **Restaurar backup da zona**;
- consulta um nome direto pela página (**Consulta de resolução**).

**Exemplo: criar `demo.empresa.test`, consultar, remover**

1. Como `operador`, em **DNS › Criar ou atualizar registro**, preencha Nome na zona = `demo`, Tipo = `A`, Valor = `192.168.100.10`. Clique em **Aplicar registro** e confirme.
2. Mensagem: "Registro DNS demo.empresa.test aplicado e zona confirmada."
3. No Ubuntu, pelo resolvedor do sistema: `resolvectl query demo.empresa.test` → `192.168.100.10`. Direto no servidor: `dig @192.168.100.10 demo.empresa.test A +noall +answer`.
4. No painel, clique em **Remover** na linha `demo`. No Ubuntu, `dig @192.168.100.10 demo.empresa.test A` mostra `status: NXDOMAIN` no cabeçalho.
5. Teste de validação: tente criar `demo` com valor `10.0.0.5`. É recusado (fora da sub-rede) e a zona não muda.
6. Para desfazer a última alteração, use **Restaurar backup da zona**.

**Outras conferências (Ubuntu):**

```bash
dig @192.168.100.10 empresa.test MX +noall +answer       # MX 10 mail.empresa.test.
dig @192.168.100.10 -x 192.168.100.10 +noall +answer     # PTR
dig +tcp @192.168.100.10 site.empresa.test A              # consulta por TCP
getent hosts site.empresa.test                            # resolvedor normal do sistema
```

---

## 9. DHCP (Kea DHCPv4)

**O que é:** a distribuição de endereços na rede `lab`:

| Item | Valor |
| --- | --- |
| Interface | Só `enp0s3` (rede interna `lab`); nunca na NAT nem na host-only |
| Sub-rede | `192.168.100.0/24` |
| Faixa dinâmica | `192.168.100.100`–`150` (usada pelos desktops do laboratório) |
| Validade da concessão | 3600 s |
| DNS entregue | `192.168.100.10` |
| Roteador | Nenhum (o Debian não é gateway) |
| Reserva fixa | Ubuntu `08:00:27:77:f8:86` → `.20` |

**O que o painel faz:**

- lista as **concessões reais** do Kea: endereço, cliente, MAC, validade e estado;
- cria e remove **reservas**, validando:
  - formato do MAC;
  - IP dentro da sub-rede e fora da faixa dinâmica;
  - MAC ou IP já usado;
- testa a configuração com `kea-dhcp4 -t` **antes** de aplicar;
- permite **Restaurar backup do Kea**.

**Reserva, concessão e renovação:**

- A **reserva** é a regra: este MAC recebe este IP.
- A **concessão** é o empréstimo em vigor, com validade.
- A **renovação** é o cliente pedindo para estender o empréstimo.

Remover uma reserva **não** derruba a concessão ativa: o cliente mantém o IP até a próxima renovação.

**Exemplo: reserva para um cliente fictício e conflito**

1. Como `operador`, em **DHCP**, preencha MAC = `08:00:27:12:34:56`, Endereço IPv4 = `192.168.100.30`, Nome = `impressora-lab`. Clique em **Salvar reserva**.
2. Mensagem: "Reserva DHCP salva e configuração do Kea aplicada." A reserva aparece na tabela.
3. Conflito: tente outra reserva com IP `192.168.100.20`. É recusada (já reservado para o Ubuntu) e o Kea continua com a configuração válida.
4. Clique em **Remover** na linha `impressora-lab`.

**Conferir o cliente real (Ubuntu):**

```bash
ip -br addr show enp0s3          # 192.168.100.20/24
resolvectl status enp0s3         # DNS Servers: 192.168.100.10
networkctl status enp0s3         # mostra o servidor DHCP que respondeu (192.168.100.10)
sudo networkctl renew enp0s3     # pede renovação; a concessão aparece atualizada no painel
```

**Conferir o servidor (Debian):** `sudo tcpdump -ni enp0s3 -c 12 'udp port 67 or udp port 68'` durante a renovação mostra Request e ACK. Na primeira obtenção aparecem Discover, Offer, Request e ACK.

---

## 10. Laboratório virtual (desktops sob demanda)

**O que é:** desktops Linux (Debian 13 + GNOME) criados automaticamente no VirtualBox do **host físico**, a partir da imagem-base `BASE-LINUX-v1` (snapshot `base-snap-v2`), e acessados por RDP a partir do Ubuntu.

| Item | Valor |
| --- | --- |
| Perfis | **Básico** 1 vCPU / 2 GiB; **Avançado** 2 vCPUs / 4 GiB |
| Cota | 1 instância por usuário |
| Capacidade | 2 instâncias ativas no host (limite de RAM medido) |
| Estados | EM_CRIACAO → INICIANDO → DISPONIVEL; DESLIGADA; INTERROMPIDA; FALHA; EXCLUIDA |
| Identidade do clone | Nome `LAB-<USUÁRIO>-<6 hex>`, UUID e MAC próprios; no 1º boot, hostname, `machine-id` e chaves SSH/RDP próprias |
| Acesso | RDP (XRDP, 3389), só para o proprietário e o admin |
| Tempo até ficar pronto | ~2 min 20 s (138–139 s medidos) |

**Como funciona:**

1. O painel reserva a vaga e grava a instância **antes** de clonar, e responde em menos de 1 s.
2. O **agente VDI** no Windows (8095, token, só aceita o Debian) clona a base como clone vinculado, aplica CPU/RAM, grava o nome para o serviço de identidade e liga a VM sem janela.
3. O painel só libera o comando RDP depois de o Kea entregar o IP **e** a porta 3389 responder. VM ligada não significa desktop pronto.

**Exemplo: pedir, acessar, desligar e excluir**

1. Como `operador`, em **Laboratório virtual**, escolha **Básico · 1 vCPU e 2 GiB de RAM** e clique em **Solicitar**. A resposta é imediata e a linha aparece em **EM_CRIACAO**.
2. A página se atualiza sozinha: **INICIANDO** (≈ 8 s) e **DISPONIVEL** (≈ 2 min 20 s), com o IP (ex.: `192.168.100.101`) e o comando RDP.
3. No Ubuntu, conecte:

   ```bash
   xfreerdp3 /v:192.168.100.101 /u:vboxuser /p:'<senha da imagem>' /cert:ignore
   ```

   Passe a senha no comando: digitada na caixa do XRDP, ela não funciona.
4. No terminal do desktop remoto:

   ```bash
   hostnamectl      # Static hostname: lab-operador-xxxxxx  (o da instância, não o do Ubuntu)
   nproc            # 1
   free -h          # ~1,9 GiB
   ```

5. Na coluna **Recursos: atribuído × medido** aparece "1 vCPU · 2048 MiB" ao lado do consumo real (CPU no host, RAM no host e no convidado, disco próprio), com fonte e horário.
6. **Desligar** (ACPI, confirmado em ≈ 12 s) e, já DESLIGADA, **Excluir**. O clone e a pasta dele somem do VirtualBox; a base e as outras VMs não são tocadas.

**Testes de regra:**

- Cota: com uma instância já criada, pedir outra é recusado ("cota").
- Envio duplo: reenviar o formulário devolve a mesma instância (`REPETIDA` na auditoria).
- Propriedade: o `leitor` não vê o botão, e um POST direto é recusado. Outro operador não vê nem opera a VM alheia.
- Agente fora do ar: a solicitação fica EM_CRIACAO com "resultado desconhecido" e é reconciliada quando o agente volta (ver `evidencias/vdi/interrupcao-agente.txt`).

**Conferir (Windows):** `& "C:\Program Files\Oracle\VirtualBox\VBoxManage.exe" list runningvms`.

---

## 11. Certificados (PKI): serviço exclusivo

**O que é:** uma **autoridade certificadora interna** (categoria 16 do enunciado), com a chave da CA em `/etc/pki/ca-n2` no Debian. Faz o ciclo de vida dos certificados dos serviços e verifica se um cliente confiaria neles.

**Operações:**

| Operação | O que acontece |
| --- | --- |
| Criar CA raiz (admin) | Gera a chave e o certificado raiz (10 anos), só se não existir |
| Emitir | Common Name e SAN validados, validade 30–825 dias, chave RSA 2048 e CSR assinados pela CA; opcional "Ativar no Apache" (testa `apache2ctl configtest` antes de recarregar) |
| Renovar | Novo serial com a mesma chave; o anterior é revogado como "substituído"; se o Apache usa o certificado, ele é recarregado |
| Revogar | Entra na CRL, regenerada e publicada em `http://192.168.100.10/pki/` |
| Testar cadeia TLS | Do Debian, conecta em `host:443` (Apache) ou `host:8443` (painel) com SNI e confere cadeia, nome **e CRL** |
| Baixar CA | `ca-root.crt` para importar nos clientes |

**Exemplo: emitir, testar, revogar**

1. Como `operador`, em **PKI › Emitir certificado**, preencha:
   - Common Name = `teste.empresa.test`;
   - SAN IP = `192.168.100.10`;
   - Dias = `90`.

   Clique em **Emitir**. Ele aparece em **Certificados emitidos** como VALIDO com um serial novo (ex.: `1009`).
2. Em **Testar cadeia TLS**, faça três testes:
   - Host = `site.empresa.test`, Porta = `443 · Apache`, **Testar** → `Verify return code: 0 (ok)`;
   - Host = `site.empresa.test`, Porta = `8443 · painel` → `62 (hostname mismatch)`. O certificado do painel é de `console.empresa.test`; esse é o teste de certificado inválido;
   - Host = `console.empresa.test`, Porta = `8443` → `0 (ok)`.
3. Na linha do serial `1009`, clique em **Revogar**: ele passa a REVOGADO e a CRL é republicada.
4. Para ver a renovação em produção, clique em **Renovar** na linha do certificado do site. O Apache passa a servir o novo serial, e o teste TLS mostra a nova validade.

**Conferir (Ubuntu):**

```bash
curl -s http://192.168.100.10/pki/ca-root.crt -o ca.crt
openssl s_client -connect site.empresa.test:443 -servername site.empresa.test -CAfile ca.crt </dev/null 2>/dev/null | grep -E 'subject=|Verify return'
```

**Experimento (resumo):**

- HTTPS custa de 12 % a 25 % de vazão com keep-alive.
- Com conexão nova por requisição, custa de 50 % a 66 %.
- O handshake custa ≈ 4 ms de CPU nesta VM.

Detalhes em [servico-exclusivo-pki.md](servico-exclusivo-pki.md).

---

## 12. Arquivos FTP (vsftpd)

**O que é:** envio, listagem e download de arquivos **pelo protocolo FTP**. O backend é o cliente FTP (Commons Net); o navegador só fala HTTPS com o painel. O diretório é fixo, e nomes de arquivo com caminho são reduzidos ao nome final.

**Exemplo: enviar e conferir a integridade**

1. No Windows, calcule o hash de um arquivo: `Get-FileHash .\relatorio.pdf -Algorithm SHA256`.
2. Como `operador`, em **Arquivos FTP**, selecione o arquivo e envie (limite de 25 MB).
3. O painel mostra o SHA-256 calculado antes do envio e o lido do servidor; os dois são iguais.
4. Clique em baixar e compare o hash do arquivo baixado com o original.

**Conferir (Debian):** o arquivo cai em `/arquivos` do FTP, que é a pasta publicada pelo site (`/srv/portal/arquivos`). `sha256sum /srv/portal/arquivos/relatorio.pdf` dá o mesmo valor.

---

## 13. E-mail (Postfix + Dovecot)

**O que é:**

- **Postfix (SMTP, 25)** recebe e entrega as mensagens.
- **Dovecot (IMAP, 143)** guarda as caixas `aluno` e `suporte` do domínio `empresa.test`.
- O painel é um webmail que só abre as **caixas atribuídas ao usuário** em **Usuários**. Nem o admin lê uma caixa que não é dele.

**Três evidências separadas no envio:**

1. SMTP aceitou.
2. Cópia gravada em **Enviados** por IMAP.
3. Mensagem encontrada na caixa do destinatário, pelo cabeçalho `X-Console-N2-Id`.

**Exemplo: enviar de `suporte` para `aluno` e responder**

1. Como `admin` (com as duas caixas atribuídas), abra **E-mail**, escolha a caixa **suporte** e clique em **Nova mensagem**.
2. Para = `aluno@empresa.test`, Assunto = `Reunião do laboratório`, texto livre. Envie. O painel mostra as três evidências com o identificador `N2-…`.
3. Troque para a caixa **aluno**. A mensagem aparece como não lida. Abra-a e clique em **Responder**: destinatário, `Re:` e citação já vêm preenchidos.
4. Envie. A resposta chega encadeada (`In-Reply-To`/`References`) em **suporte**.

**Separação SMTP × IMAP:** em **Serviços**, `postfix` e `dovecot` são linhas diferentes, cada uma com estado e logs próprios. A **Fila de mensagens do Postfix** mostra o resumo da fila.

---

## 14. Acesso SSH

**O que é:** o canal administrativo do painel. A conta `console-exec` entra **só com chave** (`from=192.168.100.10,127.0.0.1`) e a identidade do servidor é verificada contra `known_hosts` (`StrictHostKeyChecking=yes`). O único sudo dessa conta é o programa `n2-priv`, com uma lista fixa de operações.

**Exemplo: testar a conexão e alterar o hostname (reversível)**

1. Como `admin`, em **Acesso SSH**, o **Teste de conexão** mostra:
   - método `publickey`;
   - impressão digital verificada;
   - hostname e tempo de resposta.
2. Em **Hostname (reversível)**, digite `debian-teste` e clique em **Aplicar**. Mensagem: "Hostname alterado para: debian-teste".
3. Clique em **Restaurar original**. O hostname volta a `debian-servidor`.

**Conferir (Debian):** `hostnamectl`. Recuperação do SSH parado: ver seção 4.

---

## 15. Logs técnicos

**O que é:** a leitura dos logs das fontes permitidas: geral, apache2, vsftpd, postfix, dovecot, ssh, bind9, kea-dhcp4-server, console-agent e pki. Tem filtros de quantidade (100 a 2000 linhas), gravidade (todas, avisos e erros, só erros) e texto, com 50 linhas por página. Os logs são exibidos como texto; não há execução de comandos.

**Exemplo:**

1. Como `leitor`, em **Logs técnicos**, escolha Fonte = `ssh`, Ler últimas = 500, Gravidade = todas, Contém = `Accepted`, e clique em **Filtrar**.
2. Aparecem os logins por chave da conta `console-exec`, com o horário de cada coleta do painel.

---

## 16. Notificações

**O que é:** o sino na barra superior, com contador, e a página **Notificações**. Juntam:

- **alertas atuais:** coleta parada, serviço fora de `active`, HTTP diferente de 200;
- **eventos dos últimos 7 dias**, vindos da auditoria: falhas, recusas, resultado desconhecido, tarefas concluídas e estados de VM confirmados no host.

O admin vê os eventos de todos; os outros perfis veem os próprios.

**Exemplo:** como `operador`, peça um desktop. Quando ele ficar DISPONIVEL, o sino mostra "estado confirmado no host". Clique em **Marcar como vistas** e o contador zera.

---

## 17. Auditoria

**O que é:** o registro permanente de **todas** as ações:

- login, logout, consultas, recusas, exportações, alterações e operações;
- reconciliações automáticas, registradas com o usuário `SISTEMA`.

**Campos e permissões:**

- Cada evento tem instante, usuário, perfil, recurso, ação, resultado, correlação e detalhes sanitizados. Senhas, tokens e corpos de mensagens não são registrados.
- O painel não tem rota para editar nem apagar eventos.
- O admin vê tudo, o operador vê só as próprias ações, e o leitor não acessa.

**Exemplo:**

1. Como `leitor`, tente reiniciar um serviço com um POST direto (ou abra `/auditoria`). O acesso é negado.
2. Como `admin`, em **Auditoria**, filtre Resultado = `RECUSADO`. A tentativa do leitor está lá, com usuário, perfil e horário.
3. Clique em **Exportar CSV**. A exportação também é auditada (`EXPORTAR_CSV`).

---

## 18. Usuários

**O que é:** a gestão das contas do painel, só para o admin. Permite:

- criar contas;
- trocar o perfil;
- atribuir caixas de e-mail;
- ativar e desativar contas;
- redefinir senhas (8 a 72 caracteres).

O admin não pode rebaixar nem desativar a si mesmo.

**Exemplo:**

1. Em **Usuários › Novo usuário**, crie `tecnico2` com perfil Operador. Depois, atribua a caixa `suporte` e clique em **Salvar**.
2. Saia e entre como `tecnico2`. Ele opera serviços e lê só a caixa `suporte`.
3. Volte como `admin` e desmarque **Ativo** em `tecnico2`. O login dele passa a ser recusado.

---

## Serviços de apoio (fora do painel, mas parte do sistema)

| Serviço | Máquina | Função | Como verificar |
| --- | --- | --- | --- |
| `console-n2.service` | Debian | O próprio painel (usuário `console-n2`, sem sudo) | `systemctl is-active console-n2` |
| `console-agent.service` | Debian | Ciclo de vida dos serviços, independente do SSH | `systemctl is-active console-agent` |
| `n2-priv` | Debian | Única operação como root (lista fixa, argumentos revalidados) | `sudo -l -U console-exec` |
| Tarefa `ConsoleN2-VdiAgent` | Windows | Agente VDI (VBoxManage) | `Get-ScheduledTask ConsoleN2-VdiAgent` |
| `n2-identidade.service` | Clones VDI | Hostname, machine-id e chaves próprias no 1º boot | `systemctl is-active n2-identidade` no desktop |
| `xrdp` | Clones VDI | Desktop remoto | `systemctl is-active xrdp; ss -lnt \| grep 3389` |
| `console-n2-redirect` | Ubuntu | Leva o endereço antigo `localhost:8080` ao painel no Debian | `systemctl is-active console-n2-redirect` |
