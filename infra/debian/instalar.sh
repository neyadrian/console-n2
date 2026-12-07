#!/bin/bash
# Instala/atualiza o Console N2 e o agente de serviços no Debian (192.168.100.10).
# Idempotente: pode ser executado de novo; só gera chave, token e certificado se ainda não existirem.
#
# Uso (no Debian, a partir do diretório com os arquivos de infra/debian e, opcionalmente, app.jar):
#   sudo DEBIAN_SSH_PASSWORD=... DEBIAN_FTP_PASSWORD=... \
#        APP_MAIL_SENHAS_ALUNO=... APP_MAIL_SENHAS_SUPORTE=... bash instalar.sh .
#
# Resultado:
#   /etc/console-agent/agent.env       token do agente (root, 0600)
#   /etc/console-n2/console.env        variáveis do painel (root:vboxuser, 0640)
#   /etc/console-n2/ssh/               chave do painel + known_hosts do Debian
#   /etc/console-n2/tls/console.p12    certificado console.empresa.test emitido pela CA do painel
set -euo pipefail

SRC=$(cd "${1:-.}" && pwd)
APP_DIR=/home/vboxuser/console-n2-etapa
CONF=/etc/console-n2
CA=/etc/pki/ca-n2
: "${DEBIAN_SSH_PASSWORD:?defina DEBIAN_SSH_PASSWORD (senha do sudo de vboxuser)}"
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

echo "== 2. Diretório de configuração do painel =="
usermod -aG adm,systemd-journal vboxuser          # leitura de /var/log e do journal sem sudo
install -d -o root -g vboxuser -m 0750 "$CONF" "$CONF/ssh" "$CONF/tls"

echo "== 3. SSH por chave com host conhecido =="
if [ ! -f "$CONF/ssh/id_ed25519" ]; then
    ssh-keygen -q -t ed25519 -N '' -C console-n2-painel -f "$CONF/ssh/id_ed25519"
fi
chgrp vboxuser "$CONF/ssh/id_ed25519" "$CONF/ssh/id_ed25519.pub"
chmod 0640 "$CONF/ssh/id_ed25519"
AK=/home/vboxuser/.ssh/authorized_keys
install -d -o vboxuser -g vboxuser -m 0700 /home/vboxuser/.ssh
touch "$AK"
PUB=$(cut -d' ' -f1,2 "$CONF/ssh/id_ed25519.pub")
grep -qF "$PUB" "$AK" || echo "from=\"192.168.100.10,127.0.0.1\",no-agent-forwarding,no-port-forwarding,no-X11-forwarding $PUB console-n2-painel" >> "$AK"
chown vboxuser:vboxuser "$AK"; chmod 0600 "$AK"
ssh-keyscan -T 5 192.168.100.10 2>/dev/null > "$CONF/ssh/known_hosts"
chgrp vboxuser "$CONF/ssh/known_hosts"; chmod 0640 "$CONF/ssh/known_hosts"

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
chgrp vboxuser "$CONF/tls/console.p12"; chmod 0640 "$CONF/tls/console.p12"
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
APP_DB_PATH=$APP_DIR/console_n2.db
DEBIAN_SSH_USER=vboxuser
DEBIAN_SSH_PRIVATE_KEY=$CONF/ssh/id_ed25519
DEBIAN_SSH_KNOWN_HOSTS=$CONF/ssh/known_hosts
DEBIAN_SSH_STRICT_HOST_KEY=true
DEBIAN_SSH_PASSWORD=$DEBIAN_SSH_PASSWORD
DEBIAN_AGENT_TOKEN=$AGENT_TOKEN
VDI_AGENT_URL=$VDI_URL
VDI_AGENT_TOKEN=$VDI_TOKEN
DEBIAN_FTP_PASSWORD=$DEBIAN_FTP_PASSWORD
APP_MAIL_SENHAS_ALUNO=$APP_MAIL_SENHAS_ALUNO
APP_MAIL_SENHAS_SUPORTE=$APP_MAIL_SENHAS_SUPORTE
EOF
chown root:vboxuser "$CONF/console.env"; chmod 0640 "$CONF/console.env"
rm -f "$CONF/vdi.env"

echo "== 6. Aplicação e unidades =="
install -m 0644 "$SRC/console-n2/console-n2.service" /etc/systemd/system/console-n2.service
rm -rf /etc/systemd/system/console-n2.service.d
systemctl daemon-reload
systemctl restart polkit
systemctl enable --now console-agent >/dev/null 2>&1 || true
systemctl restart console-agent
if [ -f "$SRC/app.jar" ]; then
    systemctl stop console-n2 || true
    STAMP=$(date +%Y%m%d%H%M%S)
    [ -f "$APP_DIR/app.jar" ] && cp -p "$APP_DIR/app.jar" "$APP_DIR/app.jar.$STAMP"
    [ -f "$APP_DIR/console_n2.db" ] && cp -p "$APP_DIR/console_n2.db" "$APP_DIR/console_n2.db.$STAMP"
    install -o vboxuser -g vboxuser -m 0600 "$SRC/app.jar" "$APP_DIR/app.jar"
fi
systemctl restart console-n2
echo "Concluído. Painel: https://console.empresa.test:8443 (http://...:8080 redireciona)."
