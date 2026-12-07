"""T-VDI-01/02: solicitação assíncrona com envio duplo da mesma chave e acompanhamento até DISPONIVEL.
Uso: CONSOLE_SENHA=... python t06_vdi_solicitacao.py <pasta-evidencias> <usuario>"""
import os, sys, time, uuid, re
sys.stdout.reconfigure(encoding="utf-8")
from playwright.sync_api import sync_playwright

B = os.environ.get("CONSOLE_URL", "https://192.168.56.10:8443")
OUT, USUARIO = sys.argv[1], sys.argv[2]


def texto(p):
    return re.sub(r"\s+", " ", p.inner_text("main"))


with sync_playwright() as pw:
    b = pw.chromium.launch(channel="msedge", headless=True)
    ctx = b.new_context(ignore_https_errors=True, viewport={"width": 1440, "height": 900})
    p = ctx.new_page()
    p.goto(B + "/login"); p.fill("input[name=username]", USUARIO); p.fill("input[name=password]", os.environ["CONSOLE_SENHA"])
    p.click("button[type=submit]"); p.wait_for_load_state()
    p.goto(B + "/vdi"); tok = p.input_value("input[name=_csrf] >> nth=0"); chave = str(uuid.uuid4())
    t0 = time.time()
    p.request.post(B + "/vdi/solicitar", form={"_csrf": tok, "perfil": "BASICO", "chave": chave})
    print("solicitação respondeu em %.1fs" % (time.time() - t0))
    p.request.post(B + "/vdi/solicitar", form={"_csrf": tok, "perfil": "BASICO", "chave": chave})  # envio duplo
    for i in range(30):
        time.sleep(10); p.goto(B + "/vdi")
        linha = re.sub(r"\s+", " ", p.inner_text("tbody tr"))
        print((i + 1) * 10, "s:", linha[:160])
        if "DISPONIVEL" in linha or "FALHA" in linha:
            break
    p.screenshot(path=OUT + "/vdi-disponivel.png", full_page=True)
    p.goto(B + "/auditoria?q=VDI"); t = texto(p); print("auditoria:", t[t.find("Instante"):][:700])
    b.close()
