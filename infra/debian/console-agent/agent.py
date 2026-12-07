#!/usr/bin/env python3
"""Agente de serviços do Console N2 (Debian 192.168.100.10:8090).

Única via pela qual o painel liga, desliga e reinicia serviços. Regras:
- só aceita conexões dos endereços em CONSOLE_AGENT_ORIGENS (o próprio servidor);
- exige o token de CONSOLE_AGENT_TOKEN (comparação em tempo constante);
- só aceita serviços e ações das listas abaixo; systemctl é chamado com lista de
  argumentos, sem shell;
- roda como usuário sem privilégio "console-agent"; a permissão de iniciar/parar
  essas unidades vem da regra polkit 50-console-agent.rules.

Resposta: {"sucesso": bool, "estadoAtual": "active|inactive|failed|...", "detalhe": str}
"""
import hmac
import json
import logging
import os
import subprocess
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

TOKEN = os.environ.get("CONSOLE_AGENT_TOKEN", "")
ORIGENS = {o.strip() for o in os.environ.get("CONSOLE_AGENT_ORIGENS", "127.0.0.1,192.168.100.10").split(",") if o.strip()}
ENDERECO = os.environ.get("CONSOLE_AGENT_BIND", "192.168.100.10")
PORTA = int(os.environ.get("CONSOLE_AGENT_PORT", "8090"))

SERVICOS = {"ssh", "apache2", "vsftpd", "postfix", "dovecot", "bind9", "kea-dhcp4-server"}
ACOES = {"start", "stop", "restart", "is-active"}
MAX_CORPO = 1024

logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
log = logging.getLogger("console-agent")


def systemctl(*args, timeout=30):
    return subprocess.run(["systemctl", "--no-ask-password", *args],
                          capture_output=True, text=True, timeout=timeout)


class Agente(BaseHTTPRequestHandler):
    server_version = "console-agent/2"
    sys_version = ""

    def responder(self, codigo, corpo):
        dados = json.dumps(corpo).encode("utf-8")
        self.send_response(codigo)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(dados)))
        self.end_headers()
        self.wfile.write(dados)

    def do_POST(self):
        origem = self.client_address[0]
        if origem not in ORIGENS:
            log.warning("recusado origem=%s motivo=origem", origem)
            return self.responder(403, {"sucesso": False, "erro": "origem não autorizada"})
        if not TOKEN or not hmac.compare_digest(self.headers.get("X-Agent-Token", ""), TOKEN):
            log.warning("recusado origem=%s motivo=token", origem)
            return self.responder(403, {"sucesso": False, "erro": "token inválido"})
        try:
            tamanho = int(self.headers.get("Content-Length", "0"))
            if tamanho <= 0 or tamanho > MAX_CORPO:
                raise ValueError("tamanho")
            corpo = json.loads(self.rfile.read(tamanho).decode("utf-8"))
            servico, acao = str(corpo.get("servico", "")), str(corpo.get("acao", ""))
        except (ValueError, UnicodeDecodeError, AttributeError):
            return self.responder(400, {"sucesso": False, "erro": "requisição inválida"})
        if servico not in SERVICOS or acao not in ACOES:
            log.warning("recusado origem=%s servico=%r acao=%r motivo=lista", origem, servico[:40], acao[:20])
            return self.responder(400, {"sucesso": False, "erro": "serviço ou ação não autorizada"})

        try:
            if acao == "is-active":
                estado = systemctl("is-active", servico, timeout=5).stdout.strip() or "unknown"
                return self.responder(200, {"sucesso": True, "estadoAtual": estado, "detalhe": ""})
            res = systemctl(acao, servico)
        except subprocess.TimeoutExpired:
            log.error("timeout servico=%s acao=%s", servico, acao)
            return self.responder(504, {"sucesso": False, "estadoAtual": "unknown", "detalhe": "systemctl não respondeu em 30 s"})
        estado = systemctl("is-active", servico, timeout=5).stdout.strip() or "unknown"
        ok = res.returncode == 0
        log.info("executado origem=%s servico=%s acao=%s rc=%d estado=%s", origem, servico, acao, res.returncode, estado)
        self.responder(200 if ok else 500, {
            "sucesso": ok,
            "estadoAtual": estado,
            "detalhe": (res.stderr.strip() or res.stdout.strip())[:500],
        })

    def do_GET(self):
        self.responder(405, {"sucesso": False, "erro": "use POST"})

    def log_message(self, fmt, *args):  # o log de cada ação já é feito acima
        pass


if __name__ == "__main__":
    if not TOKEN:
        raise SystemExit("CONSOLE_AGENT_TOKEN não definido (/etc/console-agent/agent.env)")
    log.info("escutando em %s:%d, origens=%s", ENDERECO, PORTA, ",".join(sorted(ORIGENS)))
    ThreadingHTTPServer((ENDERECO, PORTA), Agente).serve_forever()
