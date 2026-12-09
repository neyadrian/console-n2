# Arquitetura, dados e implementação

## Visão de componentes

```mermaid
flowchart TB
    subgraph Navegador
        UI["Páginas Thymeleaf<br/>console.js · dashboard.js · tarefa.js"]
    end
    subgraph Backend["Console N2 (Spring Boot, Debian, usuário console-n2)"]
        SEC["Segurança<br/>SecurityConfig · FiltroSessao · LimitadorLogin"]
        CTRL["Controladores<br/>Web · Tarefa · Usuario · Logs · Auditoria · Email · Ftp · Ssh · MonitorApi"]
        SRV["Serviços de domínio<br/>TarefaService · VdiService · PkiService · DnsService · DhcpService<br/>ServicoConfigService · EmailService · FtpService · UsuarioService · AuditoriaService"]
        EXE["Executores<br/>pool 'tarefas' (2) · 'vdi-provisionamento' (1)"]
        COM["Camada de comunicação<br/>SshService (JSch) · DebianAgentService (HTTP) · VdiService→agente (HTTP) · JavaMail · Commons Net"]
        DB[("SQLite console_n2.db<br/>Flyway V1, V2")]
    end
    subgraph Debian["Debian (mesma VM, outro processo/usuário)"]
        AG["console-agent (usuário console-agent)"]
        SSHD["sshd (console-exec) → sudo n2-priv"]
        SVCS["systemd: apache2, vsftpd, postfix, dovecot, ssh, bind9, kea"]
    end
    subgraph Windows
        AGV["Agente VDI (conta do VirtualBox)"]
        VBOX["VBoxManage"]
    end
    UI -- "HTTPS, cookie de sessão + CSRF" --> SEC --> CTRL --> SRV
    SRV --> EXE --> COM
    SRV --> DB
    COM -- "HTTP 8090 + X-Agent-Token" --> AG --> SVCS
    COM -- "SSH 22, chave + known_hosts" --> SSHD --> SVCS
    COM -- "HTTP 8095 + X-Vdi-Token" --> AGV --> VBOX
```

Responsabilidades separadas, como pede o §3: o navegador só apresenta; o backend autoriza, valida, registra e decide; a camada de comunicação é o único ponto que fala com servidores; os agentes executam uma lista fechada de operações.

## Fronteiras de confiança

| Fronteira | Proteção |
| --- | --- |
| Navegador → backend | HTTPS (TLS 1.3 observado), sessão em cookie `Secure; HttpOnly; SameSite=Strict`, CSRF em todo POST, CSP restrita a `self` (nenhum recurso externo), autorização por rota e por recurso |
| Backend → SSH | Chave ed25519 dedicada (`from="192.168.100.10,127.0.0.1"`, sem encaminhamentos), host verificado por `known_hosts`, conta `console-exec` cujo único sudo é o `n2-priv` (lista fixa de operações, argumentos revalidados, sem senha e sem shell root) |
| Backend → agente Debian | Token de 256 bits comparado em tempo constante, origem limitada a `127.0.0.1` e `192.168.100.10`, lista de serviços/ações, usuário sem root |
| Backend → agente VDI | Token de 256 bits, origem limitada a `192.168.56.10`, rede host-only sem rota externa, nomes/UUIDs/perfis validados no agente |
| Aplicação → banco | Arquivo do usuário `console-n2` (`/var/lib/console-n2`, `0600`, `UMask=0077`); consultas JPA parametrizadas |

## Implantação

```mermaid
flowchart LR
    subgraph W["Windows 11 (host)"]
        T["Tarefa ConsoleN2-VdiAgent<br/>pythonw vdi_agent.py --config config.json"]
    end
    subgraph D["Debian-Servidor"]
        U1["console-n2.service<br/>User=console-n2<br/>java -jar /opt/console-n2/app.jar<br/>EnvironmentFile=/etc/console-n2/console.env"]
        U2["console-agent.service<br/>User=console-agent<br/>python3 /opt/console-agent/agent.py"]
        F1["/opt/console-n2/app.jar · /var/lib/console-n2/console_n2.db<br/>/usr/local/lib/console-n2/n2-priv · sudoers.d/console-n2"]
        F2["/etc/console-n2/ (root:console-n2 0750)<br/>console.env · ssh/ · tls/console.p12"]
        F3["/etc/polkit-1/rules.d/50-console-agent.rules"]
    end
    U1 --- F1
    U1 --- F2
    U2 --- F3
```

## Fluxo de uma operação de serviço

```mermaid
sequenceDiagram
    participant N as Navegador
    participant W as WebController
    participant T as TarefaService
    participant A as console-agent
    participant DB as SQLite
    N->>W: POST /servicos/operar (servico, acao, chave, _csrf)
    W->>T: solicitar(...)
    T->>DB: chave já existe? / tarefa em andamento no serviço?
    T->>DB: INSERT tarefa SOLICITADA + correlationId
    T-->>N: 302 /tarefas/{id}
    T->>A: is-active (estado antes)
    T->>A: start|stop|restart
    loop até 10 s
        T->>A: is-active
    end
    T->>DB: CONCLUIDA / FALHA / RESULTADO_DESCONHECIDO + duração
    N->>W: GET /api/tarefas/{id} (a cada 1 s enquanto em andamento)
```

## Modelo de dados

Somente dados da aplicação ficam no SQLite. Concessões DHCP vivem no Kea (`/var/lib/kea/kea-leases4.csv`), zonas no BIND (`/etc/bind/db.*`), certificados na CA (`/etc/pki/ca-n2`) e a configuração dos serviços nos próprios arquivos do Debian; o banco guarda apenas o histórico de versões das alterações feitas pelo painel.

```mermaid
erDiagram
    usuarios {
        integer id PK
        varchar username UK
        varchar password_hash "BCrypt custo 12"
        varchar perfil "ADMINISTRADOR|OPERADOR|LEITOR"
        boolean ativo
        varchar caixas_email "lista: aluno,suporte"
        timestamp criado_em
    }
    tarefas {
        integer id PK
        varchar tipo
        varchar alvo "serviço"
        varchar acao
        varchar status "SOLICITADA|EM_EXECUCAO|CONCLUIDA|FALHA|RESULTADO_DESCONHECIDO"
        varchar solicitado_por
        varchar perfil_solicitante
        varchar chave_idempotencia UK
        timestamp criada_em
        timestamp iniciada_em
        timestamp finalizada_em
        bigint duracao_ms
        varchar estado_antes
        varchar estado_depois
        varchar correlation_id
        varchar mensagem_retorno
    }
    instancias_vdi {
        integer id PK
        varchar nome UK
        varchar uuid_virtual_box
        varchar imagem_base
        varchar perfil
        integer cpus
        integer ram_mb
        varchar proprietario
        varchar ip_atribuido
        varchar estado "EM_CRIACAO|INICIANDO|DISPONIVEL|DESLIGADA|INTERROMPIDA|FALHA|EXCLUIDA"
        varchar chave_solicitacao UK
        varchar ultimo_erro
        timestamp criada_em
        timestamp atualizada_em
        varchar correlation_id
    }
    configuracoes_versoes {
        integer id PK
        varchar servico
        varchar parametro
        varchar valor_anterior
        varchar valor_novo
        varchar aplicado_por
        timestamp aplicado_em
        boolean revertida
    }
    auditoria {
        integer id PK
        timestamp instante
        varchar usuario
        varchar perfil
        varchar recurso
        varchar acao
        varchar resultado
        varchar correlation_id
        varchar detalhes_sanitizados
    }
    usuarios ||--o{ tarefas : "solicitado_por = username"
    usuarios ||--o{ instancias_vdi : "proprietario = username"
    usuarios ||--o{ configuracoes_versoes : "aplicado_por = username"
    usuarios ||--o{ auditoria : "usuario = username"
    tarefas ||--o{ auditoria : "correlation_id"
    instancias_vdi ||--o{ auditoria : "correlation_id"
```

As relações são lógicas (pelo nome do usuário e pelo identificador de correlação), não chaves estrangeiras: a auditoria precisa sobreviver à desativação de uma conta, e eventos de login recusado têm usuários que não existem.

### Migrações

- `app/src/main/resources/db/migration/V1__esquema_inicial.sql`: esquema da primeira versão implantada, com `CREATE TABLE IF NOT EXISTS`, para que o mesmo arquivo sirva a um banco novo e ao banco que já existia no Debian.
- `V2__tarefas_usuarios_vdi.sql`: colunas de tarefas, usuários e VDI, índices únicos das chaves de idempotência e índices da auditoria.
- `spring.flyway.baseline-on-migrate=true`, `baseline-version=0`: no banco existente, o Flyway registra a linha de base e aplica V1 (sem efeito) e V2. Conferido em 07/12/2026: 3 usuários e 65 eventos preservados.
- `spring.jpa.hibernate.ddl-auto=none`: o Hibernate não altera tabelas.
- Nova alteração de esquema = novo arquivo `V3__descricao.sql`. Nunca editar uma migração já aplicada.

### Retenção

| Dado | Retenção | Observação |
| --- | --- | --- |
| Auditoria | Indefinida no banco; a política do laboratório é manter 1 ano | O painel não oferece exclusão nem edição. Expurgo é tarefa manual do administrador do sistema, com exportação CSV antes. |
| Tarefas | Indefinida | A tela mostra as últimas 20 do usuário/serviço |
| Versões de configuração | Indefinida | Necessárias para restauração |
| Instâncias VDI | Registro mantido como EXCLUIDA | O disco é removido pelo agente na exclusão |
| Backups de configuração no Debian | Arquivos `*.console-n2.*` ao lado do original | Limpeza manual |

## Organização do código

```
app/
  pom.xml                                  Spring Boot 3.2.0, Java 17
  src/main/java/com/console/app/
    config/        SecurityConfig (rotas, sessão, CSP, usuários iniciais), ConectorHttpsConfig (8080→8443), GlobalModelAdvice
    security/      FiltroSessao (correlação, expiração absoluta, bloqueio), LimitadorLogin, RoleCheck
    controllers/   uma classe por área; validação de entrada e redirecionamento com flash
    services/      regras de negócio e integração
      SshService             conexão JSch, priv() → sudo -n n2-priv <operação>, logs permitidos, teste de conexão
      DebianAgentService     cliente do console-agent
      TarefaService          fila de tarefas, idempotência, verificação, reconciliação
      VdiService             admissão, provisionamento assíncrono, prontidão, reconciliação
      PkiService             CA, emissão, renovação, revogação, CRL, teste TLS
      DnsService/DhcpService leitura; escrita pelo n2-priv "rede" (alterar_rede.py) com validação
      NotificacaoService     notificações derivadas da auditoria + alertas atuais do monitor
      ServicoConfigService   parâmetros versionados com backup, validação e rollback
      EmailService           SMTP/IMAP com três evidências
      DebianMetricsService   coleta única por ciclo
    models/, repositories/   entidades JPA e consultas
  src/main/resources/
    db/migration/            Flyway
    templates/, static/      páginas e JS sem inline (CSP)
infra/
  debian/instalar.sh, console-agent/, console-n2/   instalação, unidades, n2-priv, sudoers, alterar_rede.py
  vdi-base/                                         n2-identidade (identidade do clone no 1º boot)
  experimentos/                                     carga TLS e amostragem do host (amostrar_host.py)
  windows/vdi_agent.py, README.md                   agente VDI
  ubuntu/                                           redirecionamento do endereço antigo
  experimentos/tls_bench.py                         experimento do serviço exclusivo
```

### Bibliotecas

| Biblioteca | Versão | Uso |
| --- | --- | --- |
| Spring Boot (web, security, thymeleaf, data-jpa, mail) | 3.2.0 | Aplicação |
| Flyway | 9.22.3 (gerenciada pelo Boot) | Migrações |
| sqlite-jdbc + hibernate-community-dialects | 3.45.1.0 | Banco |
| JSch (fork mwiede) | 0.2.16 | SSH com ed25519 e `known_hosts` |
| Apache Commons Net | 3.10.0 | FTP |
| Bootstrap e Bootstrap Icons | 5.3.2 e 1.10.5 (locais em `static/vendor/`) | Layout |
| Chart.js | 4.4.8 (local em `static/vendor/`) | Gráficos da visão geral |

## Executor e recuperação de tarefas

- Tarefas de serviço: pool fixo de 2 threads; uma tarefa por serviço por vez (recusa de concorrência no `solicitar`, sincronizado).
- Provisionamento VDI: thread única, para não clonar duas VMs ao mesmo tempo no mesmo disco.
- A fila é a própria tabela (`status` SOLICITADA/EM_EXECUCAO). Na inicialização, `TarefaService.reconciliarAoIniciar` e `VdiService.reconciliarAoIniciar` consultam o estado real e fecham o que ficou pendente; nenhuma operação é repetida automaticamente.

## Laboratório virtual: catálogo, perfis, cotas e identidade

| Item | Valor |
| --- | --- |
| Imagem | `BASE-LINUX-v1` (Debian 13 + GNOME + XRDP; XFCE também instalado), snapshot `base-snap-v2`; versões e SHA-256 em [infraestrutura.md](infraestrutura.md#versões-e-integridade-da-imagem-base) |
| Perfis | BASICO 1 vCPU / 2048 MiB; AVANCADO 2 vCPU / 4096 MiB (validados no backend e no agente) |
| Cota | 1 instância não excluída por usuário |
| Capacidade | 2 instâncias reservadas no host (EM_CRIACAO, INICIANDO, DISPONIVEL, INTERROMPIDA); desligada não ocupa vaga; ligar reconfere |
| Admissão no agente | RAM livre e espaço em disco conferidos antes de clonar e de ligar |
| Identidade do clone | Nome `LAB-<USUARIO>-<6 hex>`, UUID gerado pelo agente (uuid4), MAC novo (agente recusa MAC igual ao da base), disco de diferenças próprio, ISO herdada ejetada; no 1º boot o `n2-identidade` aplica hostname = nome da instância, novo `machine-id` e novas chaves SSH/XRDP (propriedade `/ConsoleN2/Hostname` gravada pelo agente) |
| Dados | Desktop persistente enquanto a instância existir; excluir remove o disco. Nova versão da base só vale para novos clones. |
