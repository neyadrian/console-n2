#!/bin/bash
# Instala/atualiza o Console N2 e o agente de serviços no Debian (192.168.100.10).
# Idempotente: pode ser executado de novo; só gera chave, token e certificado se ainda não existirem.
#
# Uso (no Debian, a partir do diretório com os arquivos de infra/debian e, opcionalmente, app.jar):
#   sudo DEBIAN_FTP_PASSWORD=... APP_MAIL_SENHAS_ALUNO=... APP_MAIL_SENHAS_SUPORTE=... bash instalar.sh .
#
# Contas (§7.1: o painel não roda como root nem tem sudo irrestrito):
#   console-n2    executa o painel (systemd); sem shell, sem sudo
#   console-exec  conta técnica de SSH do painel (só chave); sudo apenas para
#                 /usr/local/lib/console-n2/n2-priv, sem senha, com lista fixa de operações
#   console-agent agente de start/stop/restart (polkit, sem root)
#
# Resultado:
#   /opt/console-n2/app.jar            aplicação
#   /var/lib/console-n2/console_n2.db  banco SQLite
#   /usr/local/lib/console-n2/         n2-priv, alterar_rede.py, configuração da CA (root, somente leitura)
#   /etc/sudoers.d/console-n2          regra única do console-exec
#   /etc/console-agent/agent.env       token do agente (root, 0600)
#   /etc/console-n2/console.env        variáveis do painel (root:console-n2, 0640)
#   /etc/console-n2/ssh/               chave do painel + known_hosts do Debian
#   /etc/console-n2/tls/console.p12    certificado console.empresa.test emitido pela CA do painel
set -euo pipefail

SRC=$(cd "${1:-.}" && pwd)
APP_DIR=/opt/console-n2
DATA_DIR=/var/lib/console-n2
LIB=/usr/local/lib/console-n2
LEGADO=/home/vboxuser/console-n2-etapa
CONF=/etc/console-n2
CA=/etc/pki/ca-n2
: "${DEBIAN_FTP_PASSWORD:?defina DEBIAN_FTP_PASSWORD}"
: "${APP_MAIL_SENHAS_ALUNO:?defina APP_MAIL_SENHAS_ALUNO}"
: "${APP_MAIL_SENHAS_SUPORTE:?defina APP_MAIL_SENHAS_SUPORTE}"

echo "== 1. Agente de serviços sem root =="
id console-agent >/dev/null 2>&1 || useradd --system --no-create-home --shell /usr/sbin/nologin console-agent
install -d -m 0755 /opt/console-agent
install -m 0644 "$SRC/console-agent/agent.py" /opt/console-agent/agent.py
install -d -m 0700 /etc/console-agent
if [ ! -s /etc/console-agent/agent.env ]; then
    umask 077
    printf 'CONSOLE_AGENT_TOKEN=%s\nCONSOLE_AGENT_ORIGENS=127.0.0.1,192.168.100.10\nCONSOLE_AGENT_BIND=192.168.100.10\nCONSOLE_AGENT_PORT=8090\n' \
        "$(openssl rand -hex 32)" > /etc/console-agent/agent.env
fi
chmod 0600 /etc/console-agent/agent.env
AGENT_TOKEN=$(sed -n 's/^CONSOLE_AGENT_TOKEN=//p' /etc/console-agent/agent.env)
install -m 0644 "$SRC/console-agent/50-console-agent.rules" /etc/polkit-1/rules.d/50-console-agent.rules
install -m 0644 "$SRC/console-agent/console-agent.service" /etc/systemd/system/console-agent.service

echo "== 2. Contas do painel e operações privilegiadas =="
id console-n2 >/dev/null 2>&1 || useradd --system --home-dir "$DATA_DIR" --no-create-home --shell /usr/sbin/nologin console-n2
id console-exec >/dev/null 2>&1 || useradd --system --home-dir /var/lib/console-exec --create-home --shell /bin/bash console-exec
passwd -l console-exec >/dev/null                 # só chave; sem senha
usermod -aG adm,systemd-journal console-exec      # leitura de /var/log e do journal sem sudo
install -d -o console-n2 -g console-n2 -m 0750 "$DATA_DIR"
install -d -m 0755 "$APP_DIR" "$LIB"
install -o root -g root -m 0755 "$SRC/console-n2/n2-priv" "$LIB/n2-priv"
install -o root -g root -m 0644 "$SRC/console-n2/alterar_rede.py" "$LIB/alterar_rede.py"
install -o root -g root -m 0644 "$SRC/console-n2/ca-n2-openssl.cnf" "$LIB/ca-n2-openssl.cnf"
install -o root -g root -m 0440 "$SRC/console-n2/sudoers-console-n2" /etc/sudoers.d/console-n2.novo
visudo -cf /etc/sudoers.d/console-n2.novo >/dev/null && mv /etc/sudoers.d/console-n2.novo /etc/sudoers.d/console-n2
install -d -o root -g console-n2 -m 0750 "$CONF" "$CONF/ssh" "$CONF/tls"

echo "== 3. SSH por chave com host conhecido =="
if [ ! -f "$CONF/ssh/id_ed25519" ]; then
    ssh-keygen -q -t ed25519 -N '' -C console-n2-painel -f "$CONF/ssh/id_ed25519"
fi
chgrp console-n2 "$CONF/ssh/id_ed25519" "$CONF/ssh/id_ed25519.pub"
chmod 0640 "$CONF/ssh/id_ed25519"
PUB=$(cut -d' ' -f1,2 "$CONF/ssh/id_ed25519.pub")
AK=/var/lib/console-exec/.ssh/authorized_keys
install -d -o console-exec -g console-exec -m 0700 /var/lib/console-exec/.ssh
echo "from=\"192.168.100.10,127.0.0.1\",no-agent-forwarding,no-port-forwarding,no-X11-forwarding,no-pty $PUB console-n2-painel" > "$AK"
chown console-exec:console-exec "$AK"; chmod 0600 "$AK"
# A chave do painel deixa de valer para a conta humana vboxuser.
[ -f /home/vboxuser/.ssh/authorized_keys ] && sed -i "\#$PUB#d" /home/vboxuser/.ssh/authorized_keys
install -o root -g root -m 0644 "$SRC/console-n2/sshd-console-n2.conf" /etc/ssh/sshd_config.d/10-console-n2.conf
sshd -t && systemctl reload ssh
ssh-keyscan -T 5 192.168.100.10 2>/dev/null > "$CONF/ssh/known_hosts"
chgrp console-n2 "$CONF/ssh/known_hosts"; chmod 0640 "$CONF/ssh/known_hosts"

echo "== 4. Certificado HTTPS do painel (CA do próprio laboratório) =="
if [ ! -f "$CONF/tls/console.p12" ]; then
    [ -f "$CA/certs/ca-root.crt" ] || { echo "CA não inicializada: use PKI > Inicializar CA no painel"; exit 1; }
    T=$(mktemp -d)
    openssl req -new -newkey rsa:2048 -nodes -keyout "$T/key" -out "$T/csr" -subj "/CN=console.empresa.test" \
        -addext "subjectAltName=DNS:console.empresa.test,IP:192.168.56.10,IP:192.168.100.10" 2>/dev/null
    openssl ca -batch -config "$CA/openssl.cnf" -in "$T/csr" -out "$CA/certs/console.empresa.test.crt" -notext -days 365
    install -m 0600 "$T/key" "$CA/private/console.empresa.test.key"
    cp "$T/csr" "$CA/certs/console.empresa.test.csr"
    P12_PASS=$(openssl rand -hex 16)
    openssl pkcs12 -export -inkey "$T/key" -in "$CA/certs/console.empresa.test.crt" -certfile "$CA/certs/ca-root.crt" \
        -name console -out "$CONF/tls/console.p12" -passout "pass:$P12_PASS"
    printf '%s\n' "$P12_PASS" > "$CONF/tls/.senha"; chmod 0600 "$CONF/tls/.senha"
    rm -rf "$T"
fi
chgrp console-n2 "$CONF/tls/console.p12"; chmod 0640 "$CONF/tls/console.p12"
P12_PASS=$(cat "$CONF/tls/.senha")

echo "== 5. Variáveis de ambiente do painel =="
VDI_URL=http://192.168.56.1:8095; VDI_TOKEN=
if [ -f "$CONF/vdi.env" ]; then
    VDI_URL=$(sed -n 's/^VDI_AGENT_URL=//p' "$CONF/vdi.env"); VDI_TOKEN=$(sed -n 's/^VDI_AGENT_TOKEN=//p' "$CONF/vdi.env")
elif [ -f "$CONF/console.env" ]; then
    VDI_URL=$(sed -n 's/^VDI_AGENT_URL=//p' "$CONF/console.env"); VDI_TOKEN=$(sed -n 's/^VDI_AGENT_TOKEN=//p' "$CONF/console.env")
fi
umask 027
cat > "$CONF/console.env" <<EOF
SERVER_PORT=8443
SERVER_SSL_ENABLED=true
SERVER_SSL_KEY_STORE=file:$CONF/tls/console.p12
SERVER_SSL_KEY_STORE_PASSWORD=$P12_PASS
SERVER_SSL_KEY_ALIAS=console
APP_HTTP_REDIRECT_PORT=8080
APP_DB_PATH=$DATA_DIR/console_n2.db
DEBIAN_SSH_USER=console-exec
DEBIAN_SSH_PRIVATE_KEY=$CONF/ssh/id_ed25519
DEBIAN_SSH_KNOWN_HOSTS=$CONF/ssh/known_hosts
DEBIAN_SSH_STRICT_HOST_KEY=true
DEBIAN_AGENT_TOKEN=$AGENT_TOKEN
VDI_AGENT_URL=$VDI_URL
VDI_AGENT_TOKEN=$VDI_TOKEN
DEBIAN_FTP_PASSWORD=$DEBIAN_FTP_PASSWORD
APP_MAIL_SENHAS_ALUNO=$APP_MAIL_SENHAS_ALUNO
APP_MAIL_SENHAS_SUPORTE=$APP_MAIL_SENHAS_SUPORTE
EOF
chown root:console-n2 "$CONF/console.env"; chmod 0640 "$CONF/console.env"
rm -f "$CONF/vdi.env"

echo "== 6. Aplicação e unidades =="
install -m 0644 "$SRC/console-n2/console-n2.service" /etc/systemd/system/console-n2.service
rm -rf /etc/systemd/system/console-n2.service.d
systemctl daemon-reload
systemctl restart polkit
systemctl enable --now console-agent >/dev/null 2>&1 || true
systemctl restart console-agent
systemctl stop console-n2 || true
STAMP=$(date +%Y%m%d%H%M%S)
# Migração da instalação antiga (painel como vboxuser em $LEGADO): copia o banco uma única vez.
if [ ! -f "$DATA_DIR/console_n2.db" ] && [ -f "$LEGADO/console_n2.db" ]; then
    install -o console-n2 -g console-n2 -m 0600 "$LEGADO/console_n2.db" "$DATA_DIR/console_n2.db"
fi
[ -f "$DATA_DIR/console_n2.db" ] && cp -p "$DATA_DIR/console_n2.db" "$DATA_DIR/console_n2.db.$STAMP"
if [ -f "$SRC/app.jar" ]; then
    [ -f "$APP_DIR/app.jar" ] && cp -p "$APP_DIR/app.jar" "$APP_DIR/app.jar.$STAMP"
    install -o root -g root -m 0644 "$SRC/app.jar" "$APP_DIR/app.jar"
elif [ ! -f "$APP_DIR/app.jar" ] && [ -f "$LEGADO/app.jar" ]; then
    install -o root -g root -m 0644 "$LEGADO/app.jar" "$APP_DIR/app.jar"
fi
systemctl restart console-n2
echo "Concluído. Painel: https://console.empresa.test:8443 (http://...:8080 redireciona)."
