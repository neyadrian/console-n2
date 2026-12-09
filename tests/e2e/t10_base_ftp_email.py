"""T-BASE (FTP e e-mail) pelo painel: evidência da versão entregue.

FTP: envia um arquivo novo pelo formulário (backend -> vsftpd por FTP), confere o
SHA-256 exibido pelo painel, baixa pelo painel e pela publicação HTTP do Apache e
compara os três hashes com o original.

E-mail: envia de suporte para aluno por SMTP, encontra a mensagem na caixa do aluno
(IMAP), responde, sai do painel, entra de novo e confirma a mensagem e a resposta
nas pastas Recebidas e Enviados das duas caixas.

Uso (Windows, com Edge instalado):
    $env:CONSOLE_URL = "https://192.168.56.10:8443"
    $env:CONSOLE_USUARIO = "admin"          # conta com as caixas aluno e suporte
    $env:CONSOLE_SENHA = "<senha>"
    python t10_base_ftp_email.py ..\\..\\evidencias\\base
Efeito no ambiente: deixa um arquivo t10-*.txt na publicação FTP e duas mensagens de teste.
"""
import hashlib
import os
import re
import ssl
import sys
import time
import urllib.request
from datetime import datetime

from playwright.sync_api import sync_playwright

sys.stdout.reconfigure(encoding="utf-8")
B = os.environ.get("CONSOLE_URL", "https://192.168.56.10:8443")
SITE = os.environ.get("SITE_URL", "http://192.168.56.10")
USUARIO = os.environ.get("CONSOLE_USUARIO", "admin")
SENHA = os.environ["CONSOLE_SENHA"]
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
ID = datetime.now().strftime("%Y%m%d%H%M%S")
log_linhas = []


def log(*a):
    s = " ".join(str(x) for x in a)
    print(s)
    log_linhas.append(s)


def sha(b):
    return hashlib.sha256(b).hexdigest()


def txt(p, sel="main"):
    return re.sub(r"\s+", " ", p.inner_text(sel))


def login(ctx):
    p = ctx.new_page()
    p.goto(B + "/login")
    p.fill("input[name=username]", USUARIO)
    p.fill("input[name=password]", SENHA)
    p.click("button[type=submit]")
    p.wait_for_load_state()
    if "/login" in p.url:
        raise SystemExit("Login recusado: confira CONSOLE_USUARIO/CONSOLE_SENHA")
    return p


def foto_email(p, caminho, assunto):
    """Print recortado até a mensagem do teste: as caixas de laboratório guardam
    mensagens antigas que não devem ir para o repositório."""
    p.wait_for_load_state()
    item = p.locator(".msg-item", has_text=assunto).first
    if item.count():
        caixa = item.bounding_box()
        fim = caixa["y"] + caixa["height"] + 8
    else:
        lista = p.locator(".msg-list").first
        fim = (lista.bounding_box()["y"] - 8) if lista.count() else p.viewport_size["height"]
    largura = p.viewport_size["width"]
    p.screenshot(path=caminho, clip={"x": 0, "y": 0, "width": largura, "height": fim}, full_page=True)


def logout(p):
    with p.expect_navigation():
        p.evaluate("document.querySelector(\"form[action$='/logout']\").submit()")
    p.wait_for_load_state()


log(f"T-BASE FTP/e-mail · {datetime.now().isoformat(timespec='seconds')} · painel {B} · usuário {USUARIO}")

with sync_playwright() as pw:
    b = pw.chromium.launch(channel="msedge", headless=True)
    ctx = b.new_context(ignore_https_errors=True, viewport={"width": 1440, "height": 900})
    p = login(ctx)

    # ---------------- FTP ----------------
    nome = f"t10-{ID}.txt"
    original = (f"Arquivo de teste T-BASE {ID}\nEnviado pelo Console N2 via FTP.\n" + "x" * 2048 + "\n").encode()
    caminho = os.path.join(OUT, nome)
    with open(caminho, "wb") as f:
        f.write(original)
    log("\n[FTP] arquivo local", nome, len(original), "bytes, SHA-256", sha(original))

    p.goto(B + "/arquivos")
    p.set_input_files("input[name=file]", caminho)
    p.click("form[action$='/arquivos/upload'] button[type=submit]")
    p.wait_for_load_state()
    corpo = txt(p)
    hashes = re.findall(r"\b[0-9a-f]{64}\b", corpo)
    log("[FTP] painel: integridade confirmada =", "Integridade Confirmada" in corpo, "| hashes exibidos:", hashes[:2])
    p.screenshot(path=os.path.join(OUT, "ftp-upload.png"), full_page=True)

    r = p.request.get(B + "/arquivos/download/" + nome)
    via_painel = r.body()
    log("[FTP] download pelo painel: HTTP", r.status, "SHA-256", sha(via_painel))

    via_http = None
    try:
        via_http = urllib.request.urlopen(f"{SITE}/arquivos/{nome}", timeout=10, context=ssl.create_default_context()).read()
        log("[FTP] publicação HTTP do Apache", f"{SITE}/arquivos/{nome}", "SHA-256", sha(via_http))
        p.goto(f"{SITE}/arquivos/")
        p.screenshot(path=os.path.join(OUT, "ftp-publicacao-http.png"), full_page=True)
    except Exception as e:
        # /arquivos só é servido na rede lab (192.168.100.0/24); de fora dela o Apache responde 403.
        log(f"[FTP] publicação HTTP a partir desta máquina: {e} (esperado fora da rede lab; conferir no cliente da rede lab)")
    ok_ftp = sha(original) == sha(via_painel) and sha(original) in hashes and (via_http is None or sha(via_http) == sha(original))
    log("[FTP] RESULTADO:", "OK, os hashes coincidem" if ok_ftp else "FALHA")
    log("[FTP] arquivo para conferir na publicação:", f"http://site.empresa.test/arquivos/{nome}")

    # ---------------- E-mail ----------------
    assunto = f"Teste N2 {ID}"
    p.goto(B + "/email?conta=suporte&pasta=INBOX&novo=true")
    p.select_option("select[name=remetente]", "suporte")
    p.fill("input[name=destinatario]", "aluno@empresa.test")
    p.fill("input[name=assunto]", assunto)
    p.fill("textarea[name=mensagem]", f"Mensagem de teste T-BASE {ID}, enviada pelo painel por SMTP.")
    p.click("form[action$='/email/enviar'] button[type=submit]")
    p.wait_for_load_state()
    log("\n[E-MAIL] envio suporte -> aluno:", txt(p)[:220])
    foto_email(p, os.path.join(OUT, "email-1-envio.png"), assunto)

    achou = None
    for _ in range(10):
        p.goto(B + "/email?conta=aluno&pasta=INBOX")
        link = p.locator("a", has_text=assunto).first
        if link.count():
            achou = link
            break
        time.sleep(2)
    if not achou:
        raise SystemExit("Mensagem não apareceu na caixa do aluno")
    achou.click()
    p.wait_for_load_state()
    log("[E-MAIL] aberta na caixa aluno (IMAP):", assunto in txt(p))
    foto_email(p, os.path.join(OUT, "email-2-recebida-aluno.png"), assunto)

    p.click("a:has-text('Responder')")
    p.wait_for_load_state()
    p.fill("textarea[name=mensagem]", f"Resposta do aluno ao teste {ID}.")
    p.click("form[action$='/email/enviar'] button[type=submit]")
    p.wait_for_load_state()
    log("[E-MAIL] resposta aluno -> suporte:", txt(p)[:220])
    foto_email(p, os.path.join(OUT, "email-3-resposta.png"), assunto)

    logout(p)
    log("[E-MAIL] logout; nova sessão")
    p = login(ctx)

    verif = {}
    for conta, pasta in [("suporte", "Sent"), ("aluno", "INBOX"), ("aluno", "Sent"), ("suporte", "INBOX")]:
        p.goto(B + f"/email?conta={conta}&pasta={pasta}")
        corpo = txt(p)
        verif[(conta, pasta)] = assunto in corpo
        log(f"[E-MAIL] nova sessão · {conta}/{pasta}: contém '{assunto}' =", assunto in corpo)
        foto_email(p, os.path.join(OUT, f"email-4-{conta}-{pasta}.png"), assunto)
    ok_mail = all(verif.values())
    log("[E-MAIL] RESULTADO:", "OK, enviada, recebida, respondida e persistida após nova sessão" if ok_mail else "FALHA")

    p.goto(B + "/dashboard")
    time.sleep(9)
    canvases = p.locator("canvas").count()
    log("\n[VISÃO GERAL] gráficos (canvas) =", canvases, "| erros de recurso externo: nenhum CDN na página =",
        "jsdelivr" not in p.content())
    p.screenshot(path=os.path.join(OUT, "dashboard-sem-cdn.png"), full_page=True)
    b.close()

with open(os.path.join(OUT, "t-base.txt"), "w", encoding="utf-8") as f:
    f.write("\n".join(log_linhas) + "\n")
sys.exit(0 if ok_ftp and ok_mail else 1)
