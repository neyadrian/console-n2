"""T-SES-02 logout, T-USR-01 conta desativada, T-PERM-04 operar VM de outro usuário.
Uso: CONSOLE_SENHA=... python t09_sessao_propriedade.py <usuario-desativado> <id-vm-de-outro-usuario>"""
import os, sys, re
sys.stdout.reconfigure(encoding="utf-8")
from playwright.sync_api import sync_playwright
B = os.environ.get("CONSOLE_URL", "https://192.168.56.10:8443"); SENHA = os.environ["CONSOLE_SENHA"]
def login(ctx, u, s):
    p = ctx.new_page(); p.goto(B + "/login"); p.fill("input[name=username]", u); p.fill("input[name=password]", s)
    p.click("button[type=submit]"); p.wait_for_load_state(); return p
with sync_playwright() as pw:
    b = pw.chromium.launch(channel="msedge", headless=True)
    ctx = b.new_context(ignore_https_errors=True)
    p = login(ctx, "operador", SENHA); print("login operador ->", p.url.replace(B, ""))
    p.goto(B + "/vdi"); tok = p.input_value("input[name=_csrf] >> nth=0")
    p.request.post(B + "/vdi/operar", form={"_csrf": tok, "id": sys.argv[2], "acao": "ligar"})
    p.goto(B + "/vdi"); print("operador liga VM de outro usuário (id %s) -> %s" % (sys.argv[2], "nao listada para o operador" if "LAB-ADMIN" not in p.inner_text("main") else "listada"))
    p.goto(B + "/auditoria?resultado=RECUSADO"); linhas = [re.sub(r"\s+", " ", r.inner_text()) for r in p.query_selector_all("tbody tr")][:2]; print("  auditoria do operador:", linhas)
    tok = p.input_value("input[name=_csrf] >> nth=0")
    r = p.request.post(B + "/logout", form={"_csrf": tok}, max_redirects=0)  # o botão Sair fica no menu do usuário
    print("logout ->", r.status, (r.headers.get("location") or "").replace(B, ""))
    r = p.request.get(B + "/dashboard", max_redirects=0); print("GET /dashboard após logout ->", r.status, (r.headers.get("location") or "").replace(B, ""))
    r = p.request.get(B + "/api/tarefas/1"); print("GET /api/tarefas/1 após logout ->", r.status)
    q = login(b.new_context(ignore_https_errors=True), sys.argv[1], "Senha-forte-1"); print("login conta desativada", sys.argv[1], "->", q.url.replace(B, ""))
    b.close()
