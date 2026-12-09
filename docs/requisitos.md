# Visão e requisitos

## Problema

O laboratório de redes do IFCE Campus Acopiara (a "empresa" do enunciado) mantém arquivos (vsftpd + Apache), correio (Postfix + Dovecot) e acesso remoto (OpenSSH) em um servidor Debian, operados por comandos manuais que poucas pessoas conhecem. Não há registro de quem alterou o quê, nem forma segura de delegar tarefas simples. O console concentra essas operações em uma interface web com perfis, confirmação, verificação posterior e auditoria.

No mesmo laboratório, o cenário de aplicação proposto é um servidor local fornecendo desktops Linux padronizados sob demanda para estações leves. É um cenário, não uma implantação já feita no campus: o protótipo roda em um único notebook com VirtualBox.

## Público-alvo

| Perfil | Uso |
| --- | --- |
| Administrador | Equipe de TI do campus: altera configurações, cria contas, consulta toda a auditoria. |
| Operador | Técnico de suporte: opera serviços, envia arquivos e mensagens de teste, solicita desktops, emite certificados. |
| Leitor | Coordenação ou monitoria: acompanha estado, métricas e logs, sem alterar nada. |

## Objetivos

1. Operar os serviços existentes (iniciar, parar, reiniciar, configurar) com efeito verificável no servidor.
2. Acrescentar DNS, DHCP, laboratório virtual sob demanda e um serviço exclusivo (autoridade certificadora).
3. Registrar toda ação em auditoria persistente, com identificador de correlação.
4. Permitir que outra pessoa reinstale e opere o sistema a partir do repositório e desta documentação.

## Escopo

**Dentro:** console web único (login, visão geral, serviços, DNS, DHCP, laboratório virtual, PKI, arquivos FTP, e-mail, SSH, tarefas, logs, auditoria, usuários); agente de serviços no Debian; agente VDI no Windows; banco SQLite com migrações; instalação reproduzível do Debian.

**Fora:** alta disponibilidade, múltiplos servidores gerenciados, múltiplos hosts de virtualização, acesso pela Internet, acesso ao desktop pelo navegador (Guacamole).

## Restrições

- Hardware: notebook i5-1135G7 (4 núcleos / 8 threads), ~32 GiB RAM, VirtualBox 7.2.14 no Windows 11. O Debian tem 1 vCPU e 2 GiB.
- Rede `lab` é interna do VirtualBox (sem acesso do host); a comunicação backend ↔ agente VDI usa a host-only `192.168.56.0/24`.
- Serviços legados sem TLS (FTP 21, SMTP 25, IMAP 143) continuam como no projeto N1, restritos à rede do laboratório; o painel e os canais administrativos têm proteção própria (HTTPS, SSH por chave, tokens).
- Tecnologias: Java 17 / Spring Boot 3.2, Thymeleaf, SQLite. Escolha justificada em [adr/0005](adr/0005-banco-e-migracoes.md) e [arquitetura.md](arquitetura.md).

## Funcionalidades existentes (base N1) e incrementos

| Área | Base N1 | Incremento N2 |
| --- | --- | --- |
| Visão geral | Métricas por SSH | Coleta única a cada 4 s, horário e origem da medida, marcação de dado desatualizado após 3 ciclos |
| Serviços | Estado | Tarefas com identificador, chave de idempotência, recusa de concorrência, verificação posterior, resultado desconhecido e reconciliação; configuração versionada com restauração |
| FTP | Upload/listagem/download, SHA-256 | Mantido |
| E-mail | Envio e leitura | Webmail: escolha entre as caixas atribuídas, leitura da mensagem completa, resposta encadeada (`In-Reply-To`/`References`); três evidências separadas (SMTP, Enviados, entrega) |
| SSH | Hostname | Teste por chave com host verificado, `MaxAuthTries` validado, recuperação do SSH parado pelo agente |
| DNS | — | Zona direta e reversa, CRUD de registros, serial, validação, restauração |
| DHCP | — | Kea na interface `lab`, concessões reais, reservas com validação e restauração |
| Laboratório virtual | — | Catálogo, 2 perfis, cota, capacidade, clone vinculado, RDP verificado, idempotência, reconciliação |
| Serviço exclusivo | — | Autoridade certificadora: emitir, renovar, revogar, CRL, teste TLS do cliente, experimento HTTP × HTTPS |
| Segurança | Perfis | HTTPS, sessão com expiração, limite de tentativas, CSRF, segredos fora do Git, usuários pelo painel |
| Auditoria | Tabela simples | Correlação, filtros, paginação, exportação CSV, escopo do operador |

## Requisitos funcionais

Prioridade: **A** obrigatório no enunciado, **M** importante, **B** desejável. Situação: **Atendido** (testado, com evidência), **Parcial** (implementado com limite documentado), **Pendente**.

| ID | Requisito | Prior. | Critério de aceitação | Situação |
| --- | --- | --- | --- | --- |
| RF-SES-01 | Login com perfis administrador, operador e leitor | A | Login abre o painel com usuário e perfil visíveis; credencial errada mostra mensagem genérica | Atendido |
| RF-SES-02 | Logout e expiração da sessão | A | Logout invalida a sessão; 15 min ociosos ou 8 h absolutas voltam ao login sem executar a ação | Atendido |
| RF-SES-03 | Limite de tentativas | A | 5 falhas em 10 min bloqueiam usuário e origem por 10 min | Atendido |
| RF-USR-01 | Gestão de usuários pelo painel | A | Admin cria conta, altera perfil, caixas e senha; não pode rebaixar nem desativar a si mesmo | Atendido |
| RF-MON-01 | Métricas reais com origem, unidade e horário | A | CPU, RAM, disco, uptime e latência HTTP do Debian a cada 4 s | Atendido |
| RF-MON-02 | Dado desatualizado após 3 ciclos | A | Sem coleta por 3 ciclos, o painel marca os valores como desatualizados e o estado dos serviços como desconhecido | Atendido |
| RF-NAV-01 | Menu com servidores e servidor selecionado sempre visível (§4.2) | A | Item "Servidores" lista o Debian gerenciado (canal SSH, identidade, agente, serviços, métricas) e o host de virtualização (agente VDI, RAM/disco livres, vagas); a barra superior mostra o servidor selecionado em todas as páginas | Atendido (T-NAV-01) |
| RF-NOT-01 | Área de notificações (§2) | A | Sino na barra superior com contador de não vistas e lista; página com alertas atuais (coleta, serviço fora de `active`, HTTP ≠ 200) e eventos de 7 dias derivados da auditoria (falha, recusa, resultado desconhecido, parcial, tarefa concluída, estado reconciliado); leitor/operador veem só os próprios | Atendido (T-NOT-01) |
| RF-SRV-01 | Iniciar, parar e reiniciar serviços permitidos | A | Ação confirmada; tarefa com estado antes/depois verificado no servidor | Atendido |
| RF-SRV-02 | Tarefa com identificador, idempotência e concorrência | A | Envio duplo com a mesma chave devolve a mesma tarefa; segunda operação simultânea no mesmo serviço é recusada | Atendido |
| RF-SRV-03 | Resultado desconhecido e reconciliação | A | Timeout do agente gera RESULTADO_DESCONHECIDO; ao reiniciar o backend, tarefas pendentes são reconciliadas | Atendido (reconciliação na inicialização) |
| RF-SRV-04 | Configuração básica versionada com restauração | A | Valor fora da faixa é recusado sem alterar o arquivo; alteração válida guarda versão anterior e pode ser restaurada | Atendido (vsftpd, Postfix, Dovecot, SSH) |
| RF-FTP-01 | Upload/listagem/download por FTP com hash | A | Arquivo enviado aparece no servidor e é baixado com o mesmo SHA-256 | Atendido (N1, revalidado) |
| RF-MAIL-01 | Envio SMTP, cópia em Enviados e entrega como evidências separadas | A | Painel mostra as três evidências de forma independente | Atendido |
| RF-MAIL-02 | Acesso às caixas atribuídas ao usuário | A | Usuário sem a caixa atribuída recebe recusa auditada, inclusive administrador | Atendido |
| RF-SSH-01 | Teste por chave com identidade do servidor | A | Painel mostra método de autenticação e impressão digital verificada contra `known_hosts` | Atendido |
| RF-SSH-02 | Alterar `MaxAuthTries` com validação e nova conexão | A | `sshd -t` antes de aplicar, reinício e nova conexão confirmada; falha restaura | Atendido |
| RF-SSH-03 | Recuperar SSH parado | A | Parar SSH pelo painel, painel indica indisponibilidade, iniciar pelo agente independente | Atendido |
| RF-DNS-01 | Listar, criar, alterar e remover registros | A | Registro criado no painel responde no `dig` do Ubuntu | Atendido |
| RF-DNS-02 | Validação, serial e restauração | A | Nome/tipo/valor inválido recusado; serial avança; restauração volta à versão anterior | Atendido |
| RF-DNS-03 | Resposta negativa | A | Nome inexistente retorna NXDOMAIN | Atendido |
| RF-DHCP-01 | Concessões reais | A | Concessão do Ubuntu aparece no painel com MAC, IP e validade | Atendido |
| RF-DHCP-02 | Reservas com validação e restauração | A | MAC/IP inválido, fora da sub-rede ou duplicado é recusado; restauração disponível | Atendido |
| RF-VDI-01 | Catálogo com imagem versionada e dois perfis | A | `BASE-LINUX-v1`, perfis 1 vCPU/2 GiB e 2 vCPU/4 GiB | Atendido |
| RF-VDI-02 | Criação automática com proprietário | A | Solicitação cria clone vinculado com UUID e MAC próprios | Atendido |
| RF-VDI-03 | Reserva de capacidade, cota e idempotência | A | Cota de 1 por usuário, 2 por host; repetição com a mesma chave não cria outro clone | Atendido |
| RF-VDI-04 | Prontidão verificada antes de liberar acesso | A | Comando RDP só aparece após IP via Kea e porta 3389 respondendo | Atendido |
| RF-VDI-05 | Ligar, desligar e excluir com autorização por proprietário | A | Outro usuário recebe recusa; excluir só desligada; ligar reconfere capacidade | Atendido |
| RF-VDI-06 | Reconciliação após reinício | A | Ao iniciar, o backend consulta o agente para todas as instâncias ativas | Atendido |
| RF-VDI-07 | Acesso RDP a partir do Ubuntu | A | `xfreerdp` do Ubuntu abre o desktop | Atendido (T-VDI-06, teste manual em 07/12/2026) |
| RF-VDI-08 | Indicadores reais das instâncias, distinguindo atribuído de medido (§8) | A | Tabela do laboratório mostra, por instância ligada, o perfil atribuído e o consumo medido pelo VirtualBox (CPU do processo da VM no host, RAM residente no host, RAM em uso no convidado, disco próprio), com fonte, horário e período | Atendido (T-VDI-10) |
| RF-PKI-01 | Inicializar CA, emitir, renovar e revogar | A | Operações pelo painel com registro em `index.txt` e CRL publicada | Atendido |
| RF-PKI-02 | Teste de confiança do cliente | A | Teste TLS verifica cadeia, nome e CRL; nome errado e certificado revogado são detectados | Atendido |
| RF-PKI-03 | Experimento de desempenho | A | Hipótese, carga controlada, métricas e comparação HTTP × HTTPS | Atendido |
| RF-LOG-01 | Logs com filtros e paginação | A | Fonte, janela, gravidade e texto; 50 linhas por página | Atendido |
| RF-AUD-01 | Auditoria persistente com correlação | A | Usuário, perfil, recurso, ação, instante, resultado, correlação e detalhes sanitizados | Atendido |
| RF-AUD-02 | Consulta com escopo e exportação | A | Admin vê tudo, operador vê as próprias ações, leitor não acessa; exportação CSV auditada | Atendido |

## Requisitos não funcionais

| ID | Requisito | Prior. | Critério de aceitação | Situação |
| --- | --- | --- | --- | --- |
| RNF-SEG-01 | HTTPS no painel | A | 8443 com certificado da CA interna; 8080 redireciona; cookie Secure, HttpOnly, SameSite=Strict; HSTS | Atendido |
| RNF-SEG-02 | Segredos fora do Git, do frontend e dos logs | A | `application.properties` sem valores; segredos em `/etc/console-n2/console.env` (0640) | Atendido para o código atual; ver nota de histórico em [seguranca.md](seguranca.md) |
| RNF-SEG-03 | Verificação da identidade do servidor SSH | A | `StrictHostKeyChecking=yes` com `known_hosts`; sem arquivo a conexão é recusada | Atendido |
| RNF-SEG-04 | Agente autenticado e restrito | A | Token comparado em tempo constante, origem restrita, usuário sem root com regra polkit | Atendido |
| RNF-SEG-05 | Aplicação web sem root nem sudo irrestrito | A | — | Atendido: painel como `console-n2` (sem shell/sudo); SSH como `console-exec`, cujo sudo é só `/usr/local/lib/console-n2/n2-priv` (lista fixa de operações, argumentos validados). Evidência: `evidencias/sudo-restrito.txt` |
| RNF-SEG-06 | Listas permitidas e argumentos estruturados | A | Serviços, ações, logs e parâmetros mapeados; agentes usam lista de argumentos | Atendido |
| RNF-SEG-07 | CSRF | A | Todos os POST exigem token, inclusive `/api` | Atendido |
| RNF-DES-01 | Coleta de métricas em até 5 s | A | Intervalo de 4 s, uma sessão SSH por ciclo | Atendido |
| RNF-DES-02 | Requisição VDI não bloqueia | M | Resposta em menos de 1 s; clone em segundo plano | Atendido (0,6 s medidos) |
| RNF-OPE-01 | Instalação reproduzível | A | `infra/debian/instalar.sh` idempotente | Atendido |
| RNF-OPE-02 | Migrações versionadas | A | Flyway V1/V2 aplicadas sobre o banco existente sem perda | Atendido |
| RNF-ACE-01 | Estados comunicados por texto, não só cor | M | Todo indicador de estado tem rótulo textual | Atendido |
| RNF-ACE-02 | Uso por teclado e largura de celular | B | Navegação por teclado; layout até 390 px | Atendido |

## Pendências e limitações conhecidas

- **Sudo da conta técnica (RNF-SEG-05): resolvido em 08/12/2026.** O painel roda sem sudo, e a conta SSH só executa o `n2-priv` ([seguranca.md](seguranca.md#limitações)). O risco que resta é que a chave do painel permite as mesmas operações que o painel oferece, não um shell root.
- **Segredos no histórico do Git.** Senhas do laboratório estiveram em versões anteriores; foram trocadas em 07/12/2026 (ver [seguranca.md](seguranca.md#segredos)).
- **Limitador de login em memória.** Reiniciar o backend zera os contadores.
- **Uma única sessão VDI ativa testada por vez.** A capacidade está configurada para 2 com base na RAM medida do host (ver `evidencias/vdi/carga-perfis.txt`); duas sessões ativas simultâneas não foram medidas.
