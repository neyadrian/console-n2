# Console N2 – console integrado de serviços de rede

Projeto final N2 de **Engenharia de Software / Redes de Computadores II** – IFCE, Prof. Dr. Matias Romário Pinheiro dos Santos.

O Console N2 é um painel web que **opera de verdade** os serviços de um servidor Debian de laboratório:

- os serviços que já existiam: Apache, FTP (vsftpd), e-mail (Postfix + Dovecot) e SSH;
- quatro incrementos: **DNS** (BIND 9), **DHCP** (Kea), um **laboratório de desktops virtuais sob demanda** (VirtualBox) e, como serviço exclusivo, uma **autoridade certificadora interna** (OpenSSL).

Toda ação passa por perfil de acesso e confirmação. Ela é executada por uma conta técnica de privilégio mínimo, verificada no servidor antes de aparecer como sucesso, e registrada em auditoria.

| | |
| --- | --- |
| **Responsável** | Ney Adrian |
| **Versão avaliada** | tag `n2-entrega` (hash: `git rev-parse n2-entrega^{commit}`) |
| **Repositório** | `github.com/neyadrian/console-n2` |
| **Documentação completa** | [`docs/`](docs/README.md) · documento único em LaTeX: [`docs/latex/`](docs/latex/README.md) |
| **Guia de uso de cada serviço** | [`docs/guia-servicos.md`](docs/guia-servicos.md) |
| **Roteiro da apresentação** | [`docs/roteiro-apresentacao.md`](docs/roteiro-apresentacao.md) |

---

## Sumário

1. [O problema](#1-o-problema)
2. [O que o sistema faz](#2-o-que-o-sistema-faz)
3. [Evolução: da N1 à N2](#3-evolução-da-n1-à-n2)
4. [Arquitetura](#4-arquitetura)
5. [Redes do laboratório](#5-redes-do-laboratório)
6. [Laboratório virtual sob demanda](#6-laboratório-virtual-sob-demanda)
7. [Serviço exclusivo: autoridade certificadora](#7-serviço-exclusivo-autoridade-certificadora)
8. [Segurança](#8-segurança)
9. [Tecnologias e versões](#9-tecnologias-e-versões)
10. [Estrutura do repositório](#10-estrutura-do-repositório)
11. [Como executar](#11-como-executar)
12. [Como usar](#12-como-usar)
13. [Testes e evidências](#13-testes-e-evidências)
14. [Onde cada exigência do enunciado é atendida](#14-onde-cada-exigência-do-enunciado-é-atendida)
15. [Limitações conhecidas](#15-limitações-conhecidas)
16. [Licença e direitos autorais](#16-licença-e-direitos-autorais)

---

## 1. O problema

O laboratório de redes do **IFCE Campus Acopiara** mantém arquivos, correio e acesso remoto num servidor Debian (a "empresa" do enunciado é este laboratório):

- tudo é operado por comandos manuais que poucas pessoas conhecem;
- ninguém sabe quem alterou o quê;
- não há forma segura de delegar uma tarefa simples, como reiniciar o FTP, sem entregar a senha de root.

O Console N2 resolve isso com um painel único em que:

- cada usuário tem um **perfil** (administrador, operador ou leitor) e só faz o que o perfil permite, conferido no servidor a cada requisição;
- cada operação vira uma **tarefa** com identificador, que só mostra sucesso depois de **confirmar o resultado no servidor**;
- cada alteração de configuração é **validada antes** de ser aplicada, guarda a **versão anterior** e pode ser **restaurada**;
- tudo fica numa **auditoria** persistente, ligada por um identificador de correlação.

**Cenário de aplicação:** o mesmo laboratório do IFCE Campus Acopiara passa a oferecer, a partir de um servidor local, desktops Linux padronizados sob demanda para estações leves. Este é o cenário proposto, não uma implantação já feita no campus: o protótipo roda num notebook com VirtualBox.

---

## 2. O que o sistema faz

| Módulo | O que faz | Perfis |
| --- | --- | --- |
| **Visão geral** | CPU, memória, disco, uptime e latência HTTP do Debian, coletados a cada **4 s**, com origem, unidade e horário. Marca "desatualizado" após 3 ciclos sem coleta; o estado dos serviços vira "desconhecido", nunca "parado" por falta de comunicação. Gráficos com rolagem contínua. | Todos |
| **Servidores** | Debian gerenciado (canal SSH, impressão digital verificada, agente, serviços) e host de virtualização (agente VDI, RAM/disco livres, vagas). O servidor selecionado aparece sempre na barra superior. | Todos |
| **Serviços** | Iniciar, reiniciar e parar `apache2`, `vsftpd`, `postfix`, `dovecot`, `ssh`, `bind9`, `kea-dhcp4-server` como **tarefas**: chave contra envio duplo, recusa de operações concorrentes, verificação posterior e *resultado desconhecido* em timeout. | Admin, operador |
| **Configurações** | `max_clients` (vsftpd), `message_size_limit` (Postfix), `mail_max_userip_connections` (Dovecot), `MaxAuthTries` (SSH), com faixa validada, backup, validação (`sshd -t`, `postconf`, `doveconf`), reinício, rollback automático e restauração pelo histórico. | Admin |
| **DNS** | Zona `empresa.test` e reversa: listar, criar, alterar e remover registros A/CNAME/TXT; serial novo, `named-checkzone`, recarga conferida, restauração e consulta de resolução. | Admin, operador |
| **DHCP** | Concessões reais do Kea; reservas com validação de MAC, sub-rede, faixa e conflitos; `kea-dhcp4 -t` antes de aplicar; restauração. | Admin, operador |
| **Laboratório virtual** | Desktops Debian + GNOME por clone vinculado; perfis Básico (1 vCPU/2 GiB) e Avançado (2 vCPU/4 GiB); cota, capacidade, identidade própria por clone, RDP liberado só após prontidão verificada; ligar, desligar e excluir; **recursos atribuídos × consumo medido**; reconciliação após queda do agente. | Admin, operador (cada um opera só as próprias VMs) |
| **Certificados (PKI)** | CA interna: criar a CA, emitir (CN + SAN, 30–825 dias, ativar no Apache), renovar, revogar, CRL publicada, download da raiz e teste de confiança TLS (cadeia, nome e CRL). | Admin, operador (criar CA: admin) |
| **Arquivos FTP** | Upload, listagem e download **por FTP**, com SHA-256 comparado entre original e cópia no servidor. | Admin, operador |
| **E-mail** | Webmail com escolha da caixa, leitura, resposta encadeada e três evidências separadas no envio (SMTP aceito, cópia em Enviados, entrega na caixa destino), só nas caixas atribuídas ao usuário. | Quem tem a caixa |
| **Acesso SSH** | Teste de conexão por chave com host verificado; hostname reversível; recuperação do SSH parado pelo agente independente. | Todos (teste), admin (alterar) |
| **Tarefas** | Histórico com estados SOLICITADA → EM_EXECUCAO → CONCLUIDA / FALHA / RESULTADO_DESCONHECIDO, antes/depois e duração. | Todos |
| **Logs técnicos** | 10 fontes permitidas, filtros por quantidade, gravidade e texto, 50 linhas por página. | Todos |
| **Notificações** | Sino com contador: alertas atuais (coleta, serviço fora de `active`, HTTP ≠ 200) e eventos de 7 dias (falhas, recusas, tarefas concluídas, estados reconciliados). | Todos |
| **Auditoria** | Todos os eventos com usuário, perfil, recurso, ação, resultado, correlação e detalhes sanitizados; filtros, paginação e exportação CSV. Sem rota de edição nem exclusão. | Admin (tudo), operador (próprias ações) |
| **Usuários** | Criar contas, trocar perfil, atribuir caixas de e-mail, ativar/desativar, redefinir senha. | Admin |

Passo a passo de cada módulo, com exemplo e conferência no cliente: [`docs/guia-servicos.md`](docs/guia-servicos.md).

---

## 3. Evolução: da N1 à N2

| Fase | Período | O que entrou |
| --- | --- | --- |
| **N1** | 04–11/11/2026 | Painel Spring Boot no Ubuntu que lia o estado dos serviços por SSH, testava FTP com SHA-256 e enviava/lia e-mail. Sem perfis reais, sem auditoria, agente rodando como root. |
| **N2 – parte 1** | 25/11–05/12/2026 | Modelos de usuário, auditoria e tarefa; agente de serviços; primeiros módulos de DNS, DHCP, VDI e PKI; padronização da interface; console migrado para o Debian. |
| **N2 – entrega** | 05–08/12/2026 | Tarefas verificadas com idempotência e reconciliação; HTTPS com certificado da CA própria; sessão endurecida; migrações Flyway; agente VDI no Windows com clones vinculados, identidade por clone, prontidão RDP e retomada após falha; experimento da PKI; painel **sem sudo** (`n2-priv`); notificações e página Servidores; documentação de engenharia, testes e evidências. |

O que mudou na infraestrutura desde a N1:

| Item | N1 | N2 |
| --- | --- | --- |
| Console | Ubuntu, `localhost:8080`, HTTP | Debian, serviço `console-n2`, **HTTPS 8443** |
| Nomes no Ubuntu | `/etc/hosts` | **DNS interno (BIND)** recebido por DHCP |
| IP do Ubuntu | Estático | **DHCP com reserva** `.20` |
| Rede host-only no Debian | — | `192.168.56.10` (painel ↔ agente VDI) |
| Agente de serviços | root, token no código | Usuário `console-agent`, polkit, token em arquivo |
| Privilégio do painel | `sudo` irrestrito de `vboxuser` | Conta `console-n2` sem sudo; SSH `console-exec` só com `n2-priv` |

---

## 4. Arquitetura

```mermaid
flowchart TB
    NAV["Navegador<br/>(Windows ou Ubuntu)"]
    subgraph DEB["Debian-Servidor"]
        APP["Console N2 – Spring Boot<br/>usuário console-n2 (sem sudo)<br/>autorização · validação · tarefas · auditoria"]
        DB[("SQLite + Flyway<br/>usuários · tarefas · VDI · versões · auditoria")]
        AG["console-agent<br/>sem root, polkit"]
        PRIV["sshd → console-exec<br/>sudo só n2-priv"]
        SVC["apache2 · vsftpd · postfix · dovecot<br/>ssh · bind9 · kea · CA"]
    end
    subgraph WIN["Host Windows"]
        AGV["Agente VDI<br/>conta dona do VirtualBox"]
        VB["VBoxManage → clones LAB-*"]
    end
    NAV -- "HTTPS 8443<br/>cookie Secure/HttpOnly/Strict + CSRF" --> APP
    APP --> DB
    APP -- "HTTP 8090 + token<br/>start/stop/restart" --> AG --> SVC
    APP -- "SSH 22 chave + known_hosts<br/>métricas, logs, n2-priv" --> PRIV --> SVC
    APP -- "HTTP 8095 + token<br/>rede host-only" --> AGV --> VB
```

**Responsabilidades separadas** (§3 do enunciado):

- o navegador só apresenta;
- o backend autoriza, valida, registra e decide;
- a camada de comunicação (`SshService`, `DebianAgentService` e o cliente do agente VDI) é o único ponto que fala com servidores;
- os agentes executam uma **lista fechada** de operações com argumentos estruturados, sem shell.

**Por que três canais** ([ADR 0001](docs/adr/0001-comunicacao-remota.md)):

- O SSH lê métricas e logs sem privilégio e aplica configurações validadas pelo `n2-priv`.
- O agente HTTP do Debian só controla o ciclo de vida dos serviços. É ele que permite **religar o SSH** quando o SSH está parado.
- O agente do Windows existe porque as VMs do laboratório rodam no host físico, não no Debian.

**Fluxo de uma operação:**

1. O usuário clica e confirma. O backend autentica, autoriza a ação e o recurso, e valida os parâmetros.
2. O backend grava a tarefa SOLICITADA com a chave do formulário. Uma chave repetida devolve a mesma tarefa; outra tarefa no mesmo serviço é recusada.
3. O executor lê o estado anterior, chama o agente e consulta o estado de novo por até 10 s.
4. A tarefa termina CONCLUIDA (estado confirmado), FALHA ou RESULTADO_DESCONHECIDO (timeout: o painel reconcilia antes de qualquer nova tentativa).

Detalhes: [arquitetura](docs/arquitetura.md), [API e contratos dos agentes](docs/api.md), [ADRs](docs/adr/).

---

## 5. Redes do laboratório

```mermaid
flowchart LR
    subgraph HOST["Host físico Windows 11 · VirtualBox 7.2"]
        AGV["Agente VDI<br/>192.168.56.1:8095"]
    end
    subgraph LAB["Rede interna lab · 192.168.100.0/24"]
        DEB["Debian-Servidor .10 (estático)<br/>painel 8443 · DNS 53 · DHCP 67<br/>HTTP 80/443 · FTP 21 · SMTP 25 · IMAP 143 · SSH 22"]
        UB["Ubuntu-Cliente .20<br/>(reserva DHCP)"]
        VM["Desktops LAB-*<br/>.100–.150 (DHCP) · RDP 3389"]
    end
    UB -- "HTTPS · DNS · DHCP · HTTP/S · FTP · SMTP/IMAP" --> DEB
    UB -- "RDP 3389" --> VM
    DEB -- "host-only 192.168.56.0/24<br/>HTTP 8095 + token" --> AGV
    AGV -- "clonevm / startvm" --> VM
    VM -- "DHCP" --> DEB
```

| Rede | Sub-rede | Endereços | Uso |
| --- | --- | --- | --- |
| `lab` (interna do VirtualBox) | `192.168.100.0/24` | `.10` Debian (estático) · `.20` Ubuntu (reserva) · `.100–.150` faixa dinâmica | Todos os serviços, DNS, DHCP, RDP |
| Host-only | `192.168.56.0/24` | `.1` Windows · `.10` Debian · `.20` Ubuntu | Painel a partir do Windows; backend ↔ agente VDI |
| NAT | `10.0.3.0/24` | por VM | Só atualização de pacotes |

**DNS – BIND 9.20**

- Zona direta `empresa.test`: SOA/NS `ns1`, MX 10 `mail`, A `ns1`, `site`, `mail`, `console` → `.10`.
- Zona reversa `100.168.192.in-addr.arpa` com PTR.
- Consulta e recursão só para `127.0.0.0/8` e `192.168.100.0/24`; escuta no loopback e no `.10`. **Não é resolvedor aberto.**

**DHCP – Kea DHCPv4 2.6**

- Escuta **só em `enp0s3`** (rede `lab`); o DHCP do VirtualBox está desligado na host-only.
- Faixa `.100–.150`, concessão de 3600 s, DNS entregue `192.168.100.10`.
- **Sem opção de roteador:** o Debian não roteia, e a comunicação interna não precisa de gateway.
- Reserva `08:00:27:77:F8:86` → `.20` (Ubuntu).
- **Reserva × concessão × renovação:** remover a reserva não derruba a concessão ativa; o cliente mantém o IP até renovar.

**Portas no Debian:**

| Porta | Serviço | Porta | Serviço |
| --- | --- | --- | --- |
| 8443/tcp | Console N2 (HTTPS) | 53/udp+tcp | BIND |
| 8080/tcp | Console N2 (só redireciona para 8443) | 67/udp | Kea (só `enp0s3`) |
| 8090/tcp | `console-agent` (só origem local) | 21/tcp | vsftpd |
| 22/tcp | OpenSSH | 25/tcp, 143/tcp | Postfix, Dovecot |
| 80, 443/tcp | Apache (site e `/pki/`) | 3389/tcp | XRDP (nos desktops) |

Inventário completo (MACs, adaptadores, versões, dependências, migração do cliente para DHCP e reversão, recriação das VMs): [`docs/infraestrutura.md`](docs/infraestrutura.md).

---

## 6. Laboratório virtual sob demanda

O usuário escolhe um perfil e o sistema cria um desktop Linux só dele no VirtualBox do servidor físico; o Ubuntu acessa por RDP.

1. **Solicitação:** em bloco sincronizado, o backend confere a chave do pedido, a **cota** (1 por usuário) e a **capacidade** (2 no host), grava a instância como EM_CRIACAO (é a reserva) e responde em **< 1 s**.
2. **Provisionamento**, pelo agente no Windows, em segundo plano:
   - confere RAM e disco livres;
   - faz o **clone vinculado** do snapshot `base-snap-v2` da `BASE-LINUX-v1`;
   - aplica CPU e RAM;
   - garante um MAC diferente do da base;
   - ejeta ISO herdada;
   - grava o nome da instância em `/ConsoleN2/Hostname`;
   - liga a VM sem janela (headless).
3. **Identidade:** no 1º boot, o serviço `n2-identidade` da base aplica hostname = nome da instância, novo `machine-id` e novas chaves SSH e RDP.
4. **Prontidão:** o estado só vira DISPONIVEL quando o Kea entregou o IP **e** a porta 3389 respondeu. Só então o comando RDP aparece para o dono.
5. **Operação:** o dono (ou o admin) liga, desliga (ACPI confirmado) e exclui. A exclusão remove só o clone e a pasta dele; **a base e as outras VMs nunca são tocadas**.
6. **Recuperação:**
   - Se o agente cai durante a clonagem, a instância vira INTERROMPIDA e a exclusão limpa só o parcial.
   - Se o agente não responde, o painel mantém EM_CRIACAO como *resultado desconhecido*; depois de 4 min sem a VM no VirtualBox, marca FALHA.
   - Toda transição confirmada no host gera `RECONCILIAR` na auditoria.

**Medido em 08/12/2026:**

- tempo até DISPONIVEL de 139 s no Avançado e 138 s no Básico;
- RAM real do host de ~1,3 GB por VM em regime;
- capacidade 2 definida pela RAM livre do host (~12,9 GB, com margem de 2 GB);
- evidências em [`evidencias/vdi/`](evidencias/vdi/).

---

## 7. Serviço exclusivo: autoridade certificadora

Categoria 16 do enunciado, **validada pelo professor em aula**.

**Problema:** os serviços do laboratório usavam texto claro ou certificados autoassinados aceitos "às cegas", sem como revogar uma chave comprometida.

**Operações no painel:**

- criar a CA;
- emitir certificados de serviço, com opção de ativar no Apache;
- renovar (novo serial, mesma chave, anterior revogado como *superseded*);
- revogar e publicar a CRL em `http://192.168.100.10/pki/`;
- baixar a raiz;
- **testar a confiança** de um host como um cliente faria: cadeia, nome e CRL.

O HTTPS do próprio painel usa um certificado emitido por essa CA.

**Experimento (hipótese, carga controlada, métricas, comparação e limites):** HTTP × HTTPS no Apache, conexão nova × keep-alive, concorrência 1/4/16, 3 rodadas, 11 520 requisições, 0 erros.

| Conexão | Perda de vazão do HTTPS | Causa |
| --- | --- | --- |
| Keep-alive | −12 % a −25 % | Cifragem simétrica, barata |
| Nova por requisição | −50 % a −66 % | Handshake TLS 1.3 RSA 2048 ≈ **4 ms de CPU** na única vCPU |

Registro, método, resultados e falhas controladas (nome errado → 62, revogado → 23, reemissão → 0): [`docs/servico-exclusivo-pki.md`](docs/servico-exclusivo-pki.md).

---

## 8. Segurança

| Tema | Como está |
| --- | --- |
| Senhas | BCrypt custo 12; 5 falhas em 10 min bloqueiam usuário e origem por 10 min |
| Sessão | HTTPS obrigatório, cookie `Secure; HttpOnly; SameSite=Strict`, CSRF em todo POST, 15 min de inatividade, 8 h absolutas; ação com sessão vencida não é executada |
| Cabeçalhos | HSTS, CSP sem script inline, `frame-ancestors 'none'` |
| Autorização | Por rota **e** por recurso (dono da VM, caixas de e-mail, escopo da auditoria), a cada requisição; recusas auditadas |
| Privilégio mínimo | Painel como `console-n2`, sem shell e sem sudo. O SSH entra como `console-exec`, cujo **único** sudo é `/usr/local/lib/console-n2/n2-priv`, com lista fixa de operações e argumentos revalidados; `sudo bash` é negado ([evidência](evidencias/sudo-restrito.txt)) |
| Agentes | Token de 256 bits comparado em tempo constante, origem restrita, listas fechadas, processos sem shell, agente do Debian sem root |
| SSH | Só chave, `from=` restrito, identidade do servidor verificada (`StrictHostKeyChecking=yes`) |
| Entradas | Listas permitidas, regex, faixas, nomes de arquivo sem caminho, JPA parametrizado, saída codificada, CSV com fórmulas neutralizadas |
| Segredos | Fora do Git, do frontend e dos logs: `/etc/console-n2/console.env` (0640); modelos em [`app/application.properties.example`](app/application.properties.example) |
| Auditoria | Imutável pelo painel; sem senhas, tokens ou corpos de mensagem; correlação por requisição |

Matriz de permissões completa e limitações: [`docs/seguranca.md`](docs/seguranca.md).

---

## 9. Tecnologias e versões

| Camada | Tecnologia | Versão |
| --- | --- | --- |
| Backend | Java · Spring Boot (web, security, data-jpa, thymeleaf, mail) | 17 (compilado com JDK 21) · 3.2.0 |
| Frontend | Thymeleaf · Bootstrap · Chart.js · Poppins | 3.1 · 5.3.2 · 4.4.8 |
| Banco | SQLite (sqlite-jdbc) · Flyway | 3.45 · 9.22 |
| Integração | JSch (fork mwiede) · Apache Commons Net · JavaMail | 0.2.16 · 3.10 · (Boot) |
| Agentes | Python (biblioteca padrão) | 3.13 (Debian) · 3.14 (Windows) |
| Servidor | Debian 13 · OpenJDK 21 · Apache 2.4.69 · vsftpd 3.0.5 · Postfix 3.10 · Dovecot 2.4.1 · OpenSSH 10.0 · BIND 9.20 · Kea 2.6.3 · OpenSSL 3.5 | — |
| Virtualização | Windows 11 · VirtualBox 7.2.14 · Debian 13 + GNOME + XRDP (imagem-base) | — |
| Cliente | Ubuntu 26.04 · Firefox · FreeRDP 3 · dig | — |

Justificativas das escolhas nos [ADRs](docs/adr/): comunicação remota, DNS/DHCP, provisionamento de VMs, serviço exclusivo e banco.

---

## 10. Estrutura do repositório

```
app/                              aplicação (backend + frontend)
  pom.xml, mvnw                   build Maven (Spring Boot 3.2, Java 17)
  application.properties.example  modelo de configuração sem segredos
  src/main/java/com/console/app/
    config/                       segurança, HTTPS 8080→8443, atributos globais das páginas
    security/                     filtro de sessão e correlação, limitador de login
    controllers/                  uma classe por área (web, tarefas, VDI, PKI, e-mail, FTP, SSH, logs, auditoria…)
    services/                     regras de negócio e integração (SSH, agentes, DNS, DHCP, VDI, PKI, e-mail…)
    models/, repositories/        entidades JPA e consultas
  src/main/resources/
    db/migration/                 migrações Flyway (V1, V2)
    templates/                    páginas Thymeleaf
    static/                       CSS, JS (sem script inline, por causa da CSP), fontes, ícones
  src/test/                       teste de contexto (sobe a aplicação e aplica as migrações)
infra/
  debian/instalar.sh              instalação/atualização idempotente no Debian
  debian/console-agent/           agente de serviços, unidade systemd, regra polkit, modelo de env
  debian/console-n2/              unidade do painel, n2-priv, sudoers, drop-in do sshd, alterar_rede.py, openssl.cnf da CA
  windows/                        agente VDI (vdi_agent.py) e instruções de instalação
  vdi-base/                       n2-identidade (identidade do clone no 1º boot)
  ubuntu/                         redirecionamento do endereço antigo do console
  experimentos/                   carga do experimento TLS e amostragem do host
docs/                             documentação de engenharia (índice em docs/README.md)
  adr/                            registros de decisão arquitetural
  apresentacao/                   prompt dos slides
  latex/                          documento único em LaTeX com toda a documentação
tests/e2e/                        testes de navegador (Playwright) contra o ambiente implantado
evidencias/                       resultados sanitizados dos testes (texto, CSV, capturas)
```

---

## 11. Como executar

O ambiente tem três máquinas: o **Windows** (host, VirtualBox e agente VDI), o **Debian-Servidor** (painel e serviços) e o **Ubuntu-Cliente** (navegador, DNS, RDP). Cada passo diz onde roda.

**1. Build (Windows, qualquer usuário; JDK 17 ou superior)**

```powershell
git clone git@github.com:neyadrian/console-n2.git
cd console-n2\app
.\mvnw.cmd package        # compila, roda o teste de contexto (migrações num banco vazio) e gera target\app-0.0.1-SNAPSHOT.jar
```

**2. Copiar para o Debian (Windows → Debian, usuário `vboxuser`)**

```powershell
scp -r ..\infra\debian vboxuser@192.168.56.10:/home/vboxuser/deploy
scp target\app-0.0.1-SNAPSHOT.jar vboxuser@192.168.56.10:/home/vboxuser/deploy/app.jar
```

**3. Instalar ou atualizar (Debian, `vboxuser` com sudo)**

```bash
cd /home/vboxuser/deploy
sudo DEBIAN_FTP_PASSWORD='<senha ftp>' APP_MAIL_SENHAS_ALUNO='<senha>' APP_MAIL_SENHAS_SUPORTE='<senha>' bash instalar.sh .
```

O `instalar.sh` cria as contas técnicas (`console-n2`, `console-exec`, `console-agent`), instala o `n2-priv` e a regra de sudo (conferida com `visudo -c`), gera a chave SSH e o `known_hosts`, emite o certificado HTTPS pela CA, escreve `/etc/console-n2/console.env`, instala as unidades systemd, faz backup do JAR e do banco anteriores e reinicia o painel. Na partida, o Flyway migra o banco.

**4. Agente VDI (Windows, conta dona do VirtualBox):** siga [`infra/windows/README.md`](infra/windows/README.md) e coloque o token gerado em `VDI_AGENT_TOKEN` no `console.env`.

**5. Teste de saúde**

```bash
systemctl is-active console-n2 console-agent                                  # active active
curl -sk -o /dev/null -w '%{http_code}\n' https://127.0.0.1:8443/login        # 200
```

**6. Acesso:** `https://console.empresa.test:8443` (Ubuntu) ou `https://192.168.56.10:8443` (Windows). Para o navegador confiar no certificado, importe `http://192.168.100.10/pki/ca-root.crt` como autoridade raiz.

Instalação a partir de clone limpo, atualização, backup e **retorno à versão anterior**: [`docs/implantacao.md`](docs/implantacao.md). Manual operacional (iniciar, parar, logs, diagnóstico, recuperar acesso): [`docs/operacao.md`](docs/operacao.md).

> Nenhuma senha, token ou chave está no repositório. Os valores reais ficam em `/etc/console-n2/console.env` (Debian) e no `config.json` do agente (Windows).

---

## 12. Como usar

| Perfil | Pode | Não pode |
| --- | --- | --- |
| **Administrador** | Tudo: operar e configurar serviços, DNS, DHCP, VDI de qualquer usuário, PKI (inclusive criar a CA), usuários, auditoria global | Ler caixas de e-mail que não foram atribuídas a ele |
| **Operador** | Operar serviços (exceto parar o SSH), DNS, DHCP, pedir e operar os **próprios** desktops, emitir/renovar/revogar certificados, FTP, e-mail nas caixas atribuídas, ver a própria auditoria | Alterar configurações, gerenciar usuários |
| **Leitor** | Visão geral, servidores, estado dos serviços, DNS, DHCP, PKI, tarefas, logs, notificações | Qualquer alteração; auditoria |

Exemplos completos de cada serviço (criar registro DNS e consultar do Ubuntu, reservar IP, pedir desktop e conectar por RDP, emitir e testar certificado, enviar e responder e-mail, recuperar o SSH etc.): **[`docs/guia-servicos.md`](docs/guia-servicos.md)**.

---

## 13. Testes e evidências

| Tipo | Onde | Como rodar |
| --- | --- | --- |
| Build + teste de contexto | `app/src/test` | `mvnw package` (sobe o Spring e aplica as migrações num SQLite vazio) |
| Ponta a ponta (navegador) | [`tests/e2e/`](tests/e2e/README.md) | Playwright + Edge contra o ambiente implantado: funcional, recuperação do SSH, configuração, PKI, VDI, bloqueio de login, sessão e propriedade |
| Experimento do serviço exclusivo | [`infra/experimentos/tls_bench.py`](infra/experimentos/tls_bench.py) | `python tls_bench.py --ca ca-root.crt` |
| Amostragem do host (VDI) | [`infra/experimentos/amostrar_host.py`](infra/experimentos/amostrar_host.py) | CPU, RAM e disco a cada 2 s |
| Plano e resultados | [`docs/testes.md`](docs/testes.md) | Cada teste com requisito, passos, esperado, obtido e evidência |
| Rastreabilidade | [`docs/rastreabilidade.md`](docs/rastreabilidade.md) | Requisito → componente → teste → evidência → versão |

Cobertura dos testes de aceitação do enunciado (§11): T-BASE, T-DNS-01/02, T-DHCP-01/02, T-EXT-01/02 (PKI), T-VDI-01 a 04, T-SEG, T-AUD e T-DEP, todos com evidência em [`evidencias/`](evidencias/README.md).

---

## 14. Onde cada exigência do enunciado é atendida

| Seção do enunciado | Onde |
| --- | --- |
| §2 Console único, operação real, monitoramento, perfis | Módulos acima; [requisitos](docs/requisitos.md) |
| §4 Interface (login, menu e servidor visível, abas por serviço, tempo real ≤ 5 s, feedback) | [requisitos](docs/requisitos.md) RF-SES, RF-NAV, RF-MON; [testes](docs/testes.md) |
| §5 Integração (FTP, e-mail, SSH, Apache) | [guia-servicos](docs/guia-servicos.md) 7, 12–14; [testes](docs/testes.md) |
| §6 Arquitetura, fluxo de alteração, controle do canal SSH | [arquitetura](docs/arquitetura.md), [api](docs/api.md), [ADR 0001](docs/adr/0001-comunicacao-remota.md) |
| §7 Segurança, entradas, auditoria | [seguranca](docs/seguranca.md) |
| §8.1–8.2 DNS e DHCP | [infraestrutura](docs/infraestrutura.md), [ADR 0002](docs/adr/0002-dns-dhcp.md) |
| §8.3 Laboratório virtual | [arquitetura](docs/arquitetura.md#laboratório-virtual-catálogo-perfis-cotas-e-identidade), [ADR 0003](docs/adr/0003-provisionamento-vdi.md), [`evidencias/vdi/`](evidencias/vdi/) |
| §8.4–8.5 Serviço exclusivo | [servico-exclusivo-pki](docs/servico-exclusivo-pki.md), [ADR 0004](docs/adr/0004-servico-exclusivo-pki.md) |
| §9 Documentação de engenharia | [`docs/`](docs/README.md) e o documento LaTeX em [`docs/latex/`](docs/latex/README.md) |
| §10 Repositório remoto | Este repositório, tag `n2-entrega` |
| §13 Apresentação | [roteiro](docs/roteiro-apresentacao.md), [slides](docs/apresentacao/slides.html) (PDF [claro](docs/apresentacao/slides-claro.pdf) e [escuro](docs/apresentacao/slides-escuro.pdf)) |

---

## 15. Limitações conhecidas

- **Um único host de virtualização e um servidor gerenciado:** comprova provisionamento, isolamento e acesso remoto, mas não alta disponibilidade nem capacidade para uma turma inteira. Uma sessão VDI ativa foi medida por vez; a capacidade está configurada em 2 pela RAM medida.
- **Revogação só por CRL:** sem OCSP nem ACME; a chave da CA fica no próprio Debian, protegida por permissão de arquivo.
- **Limitador de login em memória:** reiniciar o painel zera os contadores.
- **Auditoria:** imutável pelo painel, mas não inviolável para quem tem root no Debian (por isso a exportação CSV).
- **Histórico do Git:** versões antigas tinham senhas do laboratório; todas foram **trocadas em 07/12/2026** e as antigas são recusadas.
- **Passos manuais:** instalação dos serviços de rede do Debian, construção da imagem-base, cadastro da tarefa do agente VDI e importação da CA nos clientes (documentados, não automatizados).

---

## 16. Licença e direitos autorais

O código e a documentação deste repositório são distribuídos sob a **licença MIT**: podem ser usados, copiados, modificados e redistribuídos, desde que o aviso de direitos autorais e o texto da licença sejam mantidos. O texto completo está em [`LICENSE`](LICENSE).

Componentes de terceiros mantêm as próprias licenças: a fonte Poppins (`app/src/main/resources/static/fonts/`) é distribuída sob a SIL Open Font License 1.1, e as bibliotecas baixadas pelo Maven (Spring Boot, Flyway, JSch, entre outras) seguem as licenças de cada projeto.

<p align="center">
  <b>Console N2</b> · Projeto Final N2 · Engenharia de Software / Redes de Computadores II<br>
  Instituto Federal do Ceará (IFCE) · Campus Acopiara<br>
  Copyright © 2026 Ney Adrian. Distribuído sob a licença MIT.
</p>
