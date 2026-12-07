# Implantação

Procedimento validado em 07/12/2026 sobre o Debian já existente (atualização) e com build a partir de clone limpo do repositório. Cada passo indica máquina e usuário.

## Versões

| Componente | Versão usada |
| --- | --- |
| JDK de build (Windows) | Temurin 21.0.10 (alvo de compilação Java 17) |
| Maven | Wrapper do projeto (`app/mvnw`, `app/mvnw.cmd`) |
| Java no Debian | OpenJDK 21.0.13 (`openjdk-21-jre-headless`) |
| Python | 3.13 (Debian, agente), 3.14 (Windows, agente VDI) |
| Serviços | Apache 2.4.69, vsftpd 3.0.5, Postfix 3.10, Dovecot 2.4.1, OpenSSH 10.0p1, BIND 9.20, Kea 2.6.3, OpenSSL 3.5 |

## 1. Build (Windows, qualquer usuário)

```powershell
git clone <url-do-repositorio> consoleN2
cd consoleN2\app
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot"   # ou outro JDK 17+
.\mvnw.cmd package            # compila, roda o teste de contexto (aplica as migrações num banco temporário) e gera o JAR
```

Artefato: `app\target\app-0.0.1-SNAPSHOT.jar`. Em Linux/macOS use `./mvnw package`.

## 2. Pré-requisitos no Debian (root)

Os serviços de rede (Apache, vsftpd, Postfix, Dovecot, BIND, Kea) já devem estar instalados e configurados como em [infraestrutura.md](infraestrutura.md). A CA precisa existir: na primeira instalação, rode o painel uma vez em HTTP (pule o passo 4 do `instalar.sh` comentando-o) e use **PKI › Inicializar CA**, ou crie `/etc/pki/ca-n2` com o mesmo `openssl.cnf`.

```bash
sudo apt install openjdk-21-jre-headless python3 openssl curl dnsutils
```

## 3. Copiar os arquivos (Windows → Debian, usuário vboxuser)

```powershell
scp -r ..\infra\debian vboxuser@192.168.56.10:/home/vboxuser/deploy
scp target\app-0.0.1-SNAPSHOT.jar vboxuser@192.168.56.10:/home/vboxuser/deploy/app.jar
```

## 4. Instalar (Debian, vboxuser com sudo)

```bash
cd /home/vboxuser/deploy
sudo DEBIAN_SSH_PASSWORD='<senha do sudo de vboxuser>' \
     DEBIAN_FTP_PASSWORD='<senha de ftpuser>' \
     APP_MAIL_SENHAS_ALUNO='<senha da caixa aluno>' \
     APP_MAIL_SENHAS_SUPORTE='<senha da caixa suporte>' \
     bash instalar.sh .
```

O script (idempotente) faz:

1. Cria o usuário `console-agent`, instala o agente em `/opt/console-agent`, gera o token em `/etc/console-agent/agent.env` (só se não existir), instala a regra polkit e a unidade.
2. Põe `vboxuser` nos grupos `adm` e `systemd-journal` (leitura de logs sem sudo).
3. Cria `/etc/console-n2` (`root:vboxuser 0750`), gera a chave SSH do painel, autoriza-a em `~vboxuser/.ssh/authorized_keys` com `from=`, grava `known_hosts` com `ssh-keyscan`.
4. Emite pela CA o certificado `console.empresa.test` (SAN DNS + IPs) e gera `tls/console.p12` com senha aleatória.
5. Escreve `/etc/console-n2/console.env` (`0640`) com todas as variáveis; incorpora `VDI_AGENT_URL/TOKEN` do antigo `vdi.env`.
6. Instala `console-n2.service`, recarrega o systemd, reinicia polkit e o agente, faz backup do JAR e do banco atuais (`*.AAAAMMDDhhmmss`), instala o novo JAR e reinicia o painel. Na partida, o Flyway migra o banco.

Para criar os usuários iniciais num banco **vazio**, acrescente `APP_BOOTSTRAP_PASSWORD=<senha inicial>` ao `console.env` antes da primeira partida (cria `admin`, `operador`, `leitor`); depois remova a linha e troque as senhas em **Usuários**.

## 5. Agente VDI (Windows, conta dona do VirtualBox)

Conforme [infra/windows/README.md](../infra/windows/README.md). O token gerado lá vai em `VDI_AGENT_TOKEN` do `console.env`; depois `sudo systemctl restart console-n2`.

## 6. Teste de saúde

| Onde | Comando | Esperado |
| --- | --- | --- |
| Debian | `systemctl is-active console-n2 console-agent` | `active` `active` |
| Debian | `curl -sk -o /dev/null -w '%{http_code}\n' https://127.0.0.1:8443/login` | `200` |
| Debian | `curl -s -o /dev/null -w '%{http_code} %{redirect_url}\n' http://192.168.56.10:8080/login` | `302 https://192.168.56.10:8443/login` |
| Debian | `sudo journalctl -u console-n2 \| grep -E 'Migrating\|Successfully applied\|Tomcat started'` | Migrações aplicadas, portas 8443 e 8080 |
| Navegador | `https://192.168.56.10:8443` (Windows) ou `https://console.empresa.test:8443` (Ubuntu) | Login; em **Acesso SSH**: "chave pública (id_ed25519)" e impressão digital verificada |
| Navegador | **Laboratório virtual** | Agente Windows online |

Confiança no certificado do painel: baixar `http://192.168.100.10/pki/ca-root.crt` (ou **PKI › Baixar CA**) e importar como autoridade raiz no navegador/sistema do cliente. No Ubuntu: `sudo cp ca-root.crt /usr/local/share/ca-certificates/ca-n2.crt && sudo update-ca-certificates` (Firefox: Configurações › Certificados › Importar).

## 7. Atualização

1. Build da nova versão (passo 1).
2. `scp` do JAR para `/home/vboxuser/console-n2-etapa/app.jar.new`.
3. No Debian:

```bash
cd /home/vboxuser/console-n2-etapa
cp -p console_n2.db console_n2.db.$(date +%Y%m%d%H%M%S)
cp -p app.jar app.jar.$(date +%Y%m%d%H%M%S)
sudo systemctl stop console-n2 && mv app.jar.new app.jar && sudo systemctl start console-n2
```

4. Teste de saúde. Ou simplesmente rodar de novo o `instalar.sh` com o novo `app.jar` no diretório (faz os backups).

## 8. Retorno à versão anterior

```bash
cd /home/vboxuser/console-n2-etapa
sudo systemctl stop console-n2
cp -p app.jar.<carimbo> app.jar
cp -p console_n2.db.<carimbo> console_n2.db      # só se a versão nova tiver migração incompatível
sudo systemctl start console-n2
```

Compatibilidade do banco: as migrações até V2 só **acrescentam** colunas anuláveis e índices. Um JAR anterior lê o banco migrado sem restaurar o backup: em 07/12/2026 o JAR da fase 1 (`app.jar.20261207133538`, que usava `ddl-auto=update`) subiu na porta 9091 sobre uma cópia do banco migrado, aceitou o login e abriu a auditoria (ver `evidencias/rollback-banco.txt`). Migrações futuras que removam ou renomeiem colunas exigem restaurar o backup do banco junto com o JAR. O JAR anterior a esta versão espera a senha em `application.properties`; se voltar a ele, restaure também a unidade antiga (`/etc/systemd/system/console-n2.service` do backup) ou exporte as variáveis antigas.

## 9. Identificação da versão entregue

A versão demonstrada é identificada pela tag anotada `n2-entrega` no repositório remoto. Para registrar o hash: `git rev-parse n2-entrega^{commit}`. No Debian, o JAR em uso pode ser conferido com `sha256sum app.jar` contra o artefato gerado pelo build da tag.

## Reprodução em diretório limpo

Validado: `git clone` em diretório novo, `mvnw package` com teste de contexto e migrações aplicadas a um banco vazio, mesmo JAR implantado no Debian. Continua manual: instalação dos serviços de rede do Debian, construção da imagem-base, cadastro da tarefa do agente VDI no Windows e importação da CA nos clientes.
