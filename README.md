# Console N2 – administração de serviços de rede

Projeto final N2 de Engenharia de Software / Redes de Computadores II (IFCE, Prof. Matias). Console web que opera os serviços de um servidor Debian do laboratório (Apache, vsftpd, Postfix/Dovecot, OpenSSH) e acrescenta DNS, DHCP, um laboratório de desktops virtuais sob demanda e uma autoridade certificadora interna, com perfis de acesso, tarefas verificadas e auditoria.

**Responsável:** Ney Adrian · **Versão entregue:** tag `n2-entrega` · **Documentação completa:** [`docs/`](docs/README.md)

## Problema

Os serviços da empresa do cenário eram operados por comandos manuais que poucas pessoas conhecem, sem registro de quem fez o quê. O console permite delegar operações com segurança: cada ação é autorizada, confirmada, executada por uma conta técnica, verificada no servidor e registrada.

## Funcionalidades

| Módulo | O que faz |
| --- | --- |
| Visão geral e servidores | CPU, memória, disco, uptime e latência HTTP do Debian a cada 4 s, com origem e horário; marca dados desatualizados após 3 ciclos sem coleta. Página **Servidores** com o Debian gerenciado (canal SSH, identidade, agente, serviços) e o host de virtualização; servidor selecionado sempre na barra superior |
| Serviços | Iniciar, reiniciar e parar como tarefas com identificador, chave contra envio duplo, recusa de operações concorrentes, verificação posterior e resultado desconhecido; parâmetros de vsftpd, Postfix, Dovecot e SSH com validação, versão e restauração |
| DNS (BIND 9) | Registros A/CNAME/TXT da zona `empresa.test`, serial, validação e restauração |
| DHCP (Kea) | Concessões reais e reservas com validação de conflito |
| Laboratório virtual | Desktops Debian (GNOME via XRDP) criados por clone vinculado no VirtualBox do host, dois perfis, cota, capacidade, identidade própria por clone (hostname, machine-id, chaves), prontidão RDP verificada, ligar/desligar/excluir, recursos atribuídos × consumo medido, reconciliação e retomada após queda do agente |
| PKI (serviço exclusivo) | CA interna: emitir, renovar, revogar, CRL publicada, teste de confiança TLS; experimento HTTP × HTTPS |
| Arquivos, e-mail, SSH | FTP com SHA-256; webmail com escolha da caixa, leitura, resposta encadeada e três evidências de envio (SMTP, Enviados, entrega), só nas caixas atribuídas ao usuário; SSH por chave com host verificado e recuperação pelo agente |
| Logs, notificações, auditoria, usuários | Logs com filtros e paginação; sino de notificações (alertas atuais e falhas, recusas, tarefas concluídas e estados reconciliados); auditoria com correlação, filtros e CSV; gestão de contas e perfis |

## Arquitetura resumida

```
Navegador ──HTTPS 8443──► Console N2 (Spring Boot, Debian, usuário console-n2) ──► SQLite (Flyway)
                               │ SSH por chave (known_hosts) → leitura, configuração validada
                               │ HTTP + token → console-agent (Debian, sem root, polkit) → systemctl
                               └ HTTP + token, host-only → agente VDI (Windows) → VBoxManage → clones
```

| Máquina | Endereços | Papel |
| --- | --- | --- |
| Windows (host) | `192.168.56.1` | VirtualBox 7.2, agente VDI |
| Debian-Servidor | `192.168.100.10` (lab), `192.168.56.10` (host-only) | Console, agente de serviços, serviços de rede, CA |
| Ubuntu-Cliente | `192.168.100.20` (DHCP com reserva) | Cliente de teste: navegador, DNS, RDP |

Detalhes em [docs/arquitetura.md](docs/arquitetura.md) e [docs/infraestrutura.md](docs/infraestrutura.md).

## Execução rápida

Build (Windows, JDK 17 ou superior):

```powershell
cd app
.\mvnw.cmd package          # gera app\target\app-0.0.1-SNAPSHOT.jar e roda o teste de contexto
```

Instalação ou atualização no Debian (copiar `infra/debian` e o JAR, depois):

```bash
sudo DEBIAN_FTP_PASSWORD=... APP_MAIL_SENHAS_ALUNO=... APP_MAIL_SENHAS_SUPORTE=... bash instalar.sh .
```

Acesso: `https://console.empresa.test:8443` (Ubuntu) ou `https://192.168.56.10:8443` (Windows). Importe `http://192.168.100.10/pki/ca-root.crt` como autoridade confiável para não ver o aviso do navegador. Passo a passo completo, atualização e retorno de versão em [docs/implantacao.md](docs/implantacao.md).

Nenhuma senha, token ou chave fica no repositório: os valores vão em `/etc/console-n2/console.env` (modelo em [`app/application.properties.example`](app/application.properties.example)).

## Testes

- `mvnw package` executa o teste de contexto, que também aplica as migrações a um banco vazio.
- Testes de ponta a ponta contra o ambiente implantado: [`tests/e2e`](tests/e2e/README.md).
- Experimento do serviço exclusivo: [`infra/experimentos/tls_bench.py`](infra/experimentos/tls_bench.py).
- Plano, resultados e evidências: [docs/testes.md](docs/testes.md) e [`evidencias/`](evidencias/README.md).

## Estrutura

```
app/                    backend + frontend (Spring Boot, Thymeleaf), migrações em src/main/resources/db/migration
infra/debian/           instalar.sh, agente de serviços, unidades systemd, regra polkit
infra/windows/          agente VDI e instruções
infra/ubuntu/           redirecionamento do endereço antigo do console
infra/experimentos/     carga do experimento TLS
docs/                   documentação de engenharia e ADRs
tests/e2e/              testes de navegador
evidencias/             resultados sanitizados
```

## Limitações

- Um único host de virtualização e um servidor gerenciado; capacidade VDI configurada em 2 instâncias.
- Senhas do laboratório apareceram em versões antigas do repositório; foram trocadas no Debian e no painel em 07/12/2026.
