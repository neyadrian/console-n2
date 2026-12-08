# Infraestrutura e máquinas virtuais

Inventário conferido em 07/12/2026 (base v2 e hashes em 08/12/2026) com `VBoxManage showvminfo`, `ip`, `ss` e os arquivos de configuração do Debian.

## Host físico

| Item | Valor |
| --- | --- |
| Sistema | Windows 11 Home 64 bits |
| CPU / RAM | Intel i5-1135G7, 4 núcleos / 8 threads; ~32 GiB |
| Hipervisor | Oracle VirtualBox 7.2.14 r174565 |
| Pasta das VMs | `D:\VirtualBox VMs` (clones VDI em `D:\VirtualBox VMs\ConsoleN2-VDI`) |
| Interface host-only | `VirtualBox Host-Only Ethernet Adapter`, `192.168.56.1/24`, DHCP do VirtualBox desativado |
| Serviço próprio | Agente VDI (`infra/windows/vdi_agent.py`), `192.168.56.1:8095`, tarefa agendada `ConsoleN2-VdiAgent` |

## Máquinas virtuais

| VM | SO | vCPU | RAM | Disco | Adaptador 1 | Adaptador 2 | Adaptador 3 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Debian-Servidor | Debian 13.7 (trixie) | 1 | 2 GiB | VDI 19 GiB | Rede interna `lab`, MAC `08:00:27:C5:C0:34` | NAT, MAC `08:00:27:8C:E9:4D` | Host-only, MAC `08:00:27:1A:80:A6` |
| Ubuntu-Cliente | Ubuntu 26.04 LTS (o cadastro do VirtualBox ainda diz 25.04) | 2 | 4 GiB | VDI | `lab`, MAC `08:00:27:77:F8:86` | NAT, MAC `08:00:27:68:9B:34` | Host-only, MAC `08:00:27:C8:20:44` |
| BASE-LINUX-v1 | Debian 13 + GNOME + XRDP + `n2-identidade` | 1 | 2 GiB | VDI + snapshots `base-snap` e `base-snap-v2` (atual) | `lab`, MAC `08:00:27:10:25:AC` | — | — |
| LAB-*-xxxxxx | Clones vinculados da base | 1 ou 2 | 2 ou 4 GiB | Disco de diferenças na pasta da instância | `lab`, MAC gerado no clone | — | — |

Snapshots de referência: `tudo funcionando` (Debian e Ubuntu); na base, `base-snap` (v1, mantido enquanto existirem clones dele) e `base-snap-v2` (`4965516f-b073-4c50-9e30-f8a89ba12fc5`, 08/12/2026, com o serviço de identidade), que é o configurado no agente. A imagem-base permanece desligada; o agente recusa clonar se ela estiver ligada.

### Versões e integridade da imagem-base

| Versão | Snapshot | Mudança | Data |
| --- | --- | --- | --- |
| v1 | `base-snap` (`ac9e08a6-…`) | Debian 13 + GNOME + XRDP, usuário `vboxuser` | 05/12/2026 |
| v2 | `base-snap-v2` (`4965516f-b073-4c50-9e30-f8a89ba12fc5`) | `n2-identidade` (hostname, machine-id, chaves SSH e RDP próprios no 1º boot) | 08/12/2026 |

SHA-256 da cadeia de discos da base em 08/12/2026 (`Get-FileHash -Algorithm SHA256`, base desligada). Clones vinculados leem essa cadeia; ela não pode mudar enquanto houver clones:

| Arquivo | Tamanho | SHA-256 |
| --- | --- | --- |
| `BASE-LINUX-v1.vdi` | 14 695 792 640 B | `f9cd4382551557667de5fceb9093e2844fa73148eb3de3dd4a4ec688f31eae15` |
| `Snapshots\{e8de8a7d-3e13-4fe9-8ad9-24d7e90a1812}.vdi` (diferenças até `base-snap`) | 93 323 264 B | `37ec3eeb8310cef99d140f2500a9ba3cbfe88f58d7abfe70031defbc7b835708` |
| `Snapshots\{132ce1d5-7bf2-4c8c-a749-dda2f5803d66}.vdi` (diferenças até `base-snap-v2`) | 2 097 152 B | `6faaf03ce70d485f20bec389486a30309b9cccf225740c154356a924be5e20bb` |

Política: novas versões da base valem só para novos clones; clones existentes continuam no snapshot em que nasceram. Para trocar a versão, criar um snapshot novo, registrar o UUID em `uuidSnapshot` do `config.json` do agente e o hash aqui.

### Identidade do clone (`n2-identidade`)

O agente grava, antes do primeiro boot, a propriedade de convidado `/ConsoleN2/Hostname` com o nome da instância em minúsculas. Na base, a unidade `n2-identidade.service` (oneshot, antes da rede, do `ssh` e do `xrdp`) executa `/usr/local/sbin/n2-identidade` ([infra/vdi-base](../infra/vdi-base)), que lê a propriedade com `VBoxControl`, valida o nome e, uma única vez por nome (marca em `/var/lib/console-n2/identidade`), grava `/etc/hostname` e `/etc/hosts`, gera novo `machine-id`, novas chaves de host SSH (`ssh-keygen -A`) e novas chaves/certificado do XRDP. Teste: `evidencias/vdi-identidade.txt`.

## Endereçamento

| Rede | Sub-rede | Endereços | Uso |
| --- | --- | --- | --- |
| `lab` (interna) | `192.168.100.0/24` | `.10` Debian (estático), `.20` Ubuntu (reserva DHCP), `.100–.150` faixa dinâmica (clones VDI) | Serviços, DNS, DHCP, RDP |
| Host-only | `192.168.56.0/24` | `.1` Windows, `.10` Debian `enp0s9`, `.20` Ubuntu | Painel a partir do Windows; backend → agente VDI |
| NAT | `10.0.3.0/24` (Debian) | `10.0.3.15`, gateway `10.0.3.2` | Somente atualizações de pacotes; rota padrão do Debian |

O Debian **não** é gateway: o DHCP não anuncia roteador, e a comunicação interna não precisa de um.

## Topologia e fluxos

```mermaid
flowchart LR
    subgraph Host["Windows (host físico)"]
        NAV1["Navegador"]
        AGV["Agente VDI :8095<br/>VBoxManage"]
        BENCH["tls_bench.py"]
    end
    subgraph LAB["Rede interna lab 192.168.100.0/24"]
        subgraph DEB["Debian-Servidor .10"]
            PAINEL["Console N2<br/>HTTPS :8443 / HTTP :8080→8443"]
            AGS["console-agent :8090"]
            SSHD["OpenSSH :22"]
            SVC["Apache 80/443 · vsftpd 21 · Postfix 25<br/>Dovecot 143 · BIND 53 · Kea 67"]
            CA["CA /etc/pki/ca-n2"]
        end
        UB["Ubuntu-Cliente .20<br/>Firefox · dig · xfreerdp"]
        VM["Clone LAB-* .100–.150<br/>XRDP :3389"]
    end
    NAV1 -- "HTTPS 8443 (host-only)" --> PAINEL
    UB -- "HTTPS 8443 · DNS 53 · DHCP 67 · HTTP/HTTPS · FTP · SMTP/IMAP" --> DEB
    UB -- "RDP 3389" --> VM
    PAINEL -- "SSH 22 por chave (localhost lógico .10)" --> SSHD
    PAINEL -- "HTTP 8090 + token" --> AGS
    PAINEL -- "HTTP 8095 + token (host-only)" --> AGV
    PAINEL -- "SMTP 25 · IMAP 143 · FTP 21" --> SVC
    PAINEL -- "TCP 3389 (prontidão)" --> VM
    AGV -- "clonevm/startvm" --> VM
    BENCH -- "HTTP 80 / HTTPS 443" --> SVC
    VM -- "DHCP" --> SVC
```

## Portas abertas no Debian

| Porta | Serviço | Escuta em | Quem acessa |
| --- | --- | --- | --- |
| 8443/tcp | Console N2 (HTTPS) | todas | Navegadores (Windows, Ubuntu) |
| 8080/tcp | Console N2 (só redireciona para HTTPS) | todas | Endereços antigos |
| 8090/tcp | `console-agent` | `192.168.100.10` | Somente o próprio Debian (origem verificada) |
| 22/tcp | OpenSSH | todas | Backend (chave restrita por `from=`), administradores |
| 80, 443/tcp | Apache (site e `/pki/`) | todas | Clientes |
| 21/tcp | vsftpd | `192.168.100.10` | Backend |
| 25/tcp, 143/tcp | Postfix, Dovecot | todas | Backend, clientes do laboratório |
| 53/tcp+udp | BIND | `127.0.0.1`, `192.168.100.10` | `rede-lab` (consulta e recursão só `127.0.0.0/8` e `192.168.100.0/24`) |
| 67/udp | Kea DHCPv4 | `enp0s3` (`lab`) | Clientes da rede `lab` |
| 139, 445/tcp | Samba (herdado, fora do escopo do painel) | todas | — |

Não há firewall (`nftables`/`iptables` vazios). A exposição é controlada pelos endereços de escuta e pelo isolamento das redes do VirtualBox; nenhuma porta é publicada na rede física.

## DNS (BIND 9.20)

- Zonas `empresa.test` (direta) e `100.168.192.in-addr.arpa` (reversa) em `/etc/bind/`.
- Registros: SOA/NS `ns1`, MX 10 `mail`, A `ns1`, `site`, `mail`, `console` → `192.168.100.10`; PTR `.10` → `ns1`, `site`, `mail`.
- `allow-query` e `allow-recursion` limitados à ACL `rede-lab`; escuta só em loopback e `lab`. Não é resolvedor aberto.
- Observação: o PTR de `.20` ainda aponta para `console.empresa.test` (herança da fase em que o console rodava no Ubuntu). Não afeta os testes; corrigir para o nome do cliente quando for criado um A para ele.

## DHCP (Kea 2.6)

- `/etc/kea/kea-dhcp4.conf`: interface `enp0s3`, sub-rede `192.168.100.0/24`, faixa `.100–.150`, validade 3600 s, opção DNS `192.168.100.10`, sem opção de roteador.
- Reserva: `08:00:27:77:f8:86` → `192.168.100.20` (`ubuntu-cliente`).
- O DHCP do VirtualBox está desativado na host-only, e a rede `lab` não tem servidor do hipervisor; o Kea é o único servidor do segmento.

## Dependências entre serviços

| Serviço | Depende de |
| --- | --- |
| Console N2 | Java 21, `/etc/console-n2/*`, SSH (coleta e sudo), `console-agent` (ciclo de vida), BIND (resolução no teste TLS), Postfix/Dovecot (e-mail), vsftpd (FTP), agente VDI (laboratório) |
| `console-agent` | systemd, polkit (regra `50-console-agent.rules`) |
| Clones VDI | Agente VDI, imagem-base + snapshot, Kea (IP), rede `lab` |
| Teste TLS / experimento | CA em `/etc/pki/ca-n2`, CRL publicada pelo Apache |

## O que mudou desde a N1

| Item | N1 | Agora |
| --- | --- | --- |
| Local do console | Ubuntu (`localhost:8080`) | Debian, serviço `console-n2`, HTTPS 8443 |
| Resolução de nomes no Ubuntu | `/etc/hosts` | BIND via DHCP; `/etc/hosts` limpo (backup em `/var/backups/console-n2-hosts-before-dns`) |
| IP do Ubuntu | Estático | DHCP com reserva `.20` |
| Rede host-only no Debian | Inexistente | `enp0s9` `192.168.56.10/24` (`/etc/network/interfaces.d/console-n2-hostonly`) |
| Agente de serviços | Root, token fixo no código | Usuário `console-agent`, token em arquivo, origem restrita, polkit |
| Ubuntu `localhost:8080` | Aplicação antiga | `console-n2-redirect.service` redireciona para o Debian |

## Migração do cliente para DHCP e reversão

Executado no **Ubuntu-Cliente** pelo console da VM, como usuário administrador local.

1. Backup do Netplan: `/var/backups/console-n2-netplan-before-dhcp.yaml`.
2. Netplan passou a usar `dhcp4: true` só em `enp0s3`; a rota de DNS `~empresa.test` vai pela interface `lab` (backup anterior a essa regra: `/var/backups/console-n2-netplan-before-dns-route.yaml`).
3. `sudo netplan apply`; conferência: `networkctl status enp0s3` (endereço `.20` obtido de `.10`), `resolvectl status enp0s3` (DNS `.10`) e a concessão no painel (DHCP).

Reversão: `sudo cp /var/backups/console-n2-netplan-before-dhcp.yaml /etc/netplan/<arquivo>.yaml && sudo netplan apply`; para voltar ao `/etc/hosts` antigo, `sudo cp /var/backups/console-n2-hosts-before-dns /etc/hosts`.

## Recriação das VMs

1. **Debian-Servidor:** importar o snapshot `tudo funcionando` ou instalar Debian 13 com 1 vCPU/2 GiB, adaptadores `lab`, NAT e host-only nesta ordem. Pacotes: `apache2 vsftpd postfix dovecot-imapd openssh-server bind9 kea-dhcp4-server openjdk-21-jre-headless python3 openssl curl dnsutils`. Copiar zonas, `named.conf.*`, `kea-dhcp4.conf`; configurar `enp0s3` `192.168.100.10/24` e `enp0s9` `192.168.56.10/24` estáticos. Depois seguir [implantacao.md](implantacao.md).
2. **Ubuntu-Cliente:** Ubuntu Desktop, adaptador `lab` com MAC `08:00:27:77:F8:86` (ou atualizar a reserva no painel), Netplan com DHCP em `enp0s3`. Instalar `freerdp3-x11`, `dnsutils`.
3. **BASE-LINUX-v1:** Debian 13 com GNOME e XRDP (o XRDP abre a sessão padrão, GNOME; o XFCE também está instalado), Guest Additions, usuário `vboxuser`, adaptador `lab`, sem dados pessoais. Instalar `infra/vdi-base/n2-identidade` em `/usr/local/sbin` (0755) e `n2-identidade.service` em `/etc/systemd/system` (`systemctl enable n2-identidade`). Desligar, criar o snapshot (`base-snap-v2`), registrar UUID da VM e do snapshot em `config.json` do agente. Remover ISOs dos drives antes do snapshot (o agente ejeta ISO herdada nos clones, mas a base deve ficar limpa).
4. **Agente VDI:** conforme [infra/windows/README.md](../infra/windows/README.md).

Discos de VM não vão para o Git. Para reconstruir a base, a receita é o item 3; o checksum da cadeia de discos deve ser registrado a cada nova versão da base (`Get-FileHash -Algorithm SHA256` ou `certutil -hashfile <disco>.vdi SHA256`), como na tabela de versões acima.
