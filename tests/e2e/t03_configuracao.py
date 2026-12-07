import os
import sys, re
sys.stdout.reconfigure(encoding="utf-8")
from playwright.sync_api import sync_playwright
B=os.environ.get("CONSOLE_URL","https://192.168.56.10:8443")
def alerta(p):
    a=p.query_selector(".alert"); return re.sub(r"\s+"," ",a.inner_text()) if a else "(sem alerta)"
with sync_playwright() as pw:
    b=pw.chromium.launch(channel="msedge",headless=True); ctx=b.new_context(ignore_https_errors=True,viewport={"width":1440,"height":1000})
    p=ctx.new_page(); p.goto(B+"/login"); p.fill("input[name=username]","admin"); p.fill("input[name=password]",os.environ["CONSOLE_SENHA"]); p.click("button[type=submit]"); p.wait_for_load_state()
    for serv,par,val in [("ssh","MaxAuthTries","5"),("ssh","MaxAuthTries","99"),("vsftpd","max_clients","40")]:
        p.goto(B+"/servicos"); p.once("dialog", lambda d: d.accept())
        f=p.locator(f"form:has(input[name=parametro][value='{par}'])"); f.locator("input[name=valor]").fill(val)
        f.locator("input[name=valor]").evaluate("e=>{e.removeAttribute('max');e.removeAttribute('min')}")
        f.locator("button[type=submit]").click(); p.wait_for_load_state(); print(serv,par,val,"->",alerta(p))
    p.goto(B+"/servicos")
    hist=[re.sub(r"\s+"," ",r.inner_text()) for r in p.query_selector_all("tr:has(input[name=versaoId])")][:3]; print("historico:",hist)
    for _ in range(2):
        p.goto(B+"/servicos"); p.once("dialog", lambda d: d.accept())
        p.locator("form[action$='/servicos/configurar/restaurar'] button").first.click(); p.wait_for_load_state(); print("restaurar ->",alerta(p))
    p.screenshot(path=sys.argv[1]+"/servicos-config.png",full_page=True)
    b.close()
