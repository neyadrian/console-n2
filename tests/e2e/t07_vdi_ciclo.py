import os
import sys, time, re
sys.stdout.reconfigure(encoding="utf-8")
from playwright.sync_api import sync_playwright
B=os.environ.get("CONSOLE_URL","https://192.168.56.10:8443")
def linha(p): return re.sub(r"\s+"," ",p.inner_text("tr:has-text('LAB-OPERADOR')"))[:120]
with sync_playwright() as pw:
    b=pw.chromium.launch(channel="msedge",headless=True); ctx=b.new_context(ignore_https_errors=True)
    p=ctx.new_page(); p.goto(B+"/login"); p.fill("input[name=username]","operador"); p.fill("input[name=password]",os.environ["CONSOLE_SENHA"]); p.click("button[type=submit]"); p.wait_for_load_state()
    p.goto(B+"/vdi"); tok=p.input_value("input[name=_csrf] >> nth=0")
    vid=p.query_selector("tr:has-text('LAB-OPERADOR') input[name=id]").get_attribute("value")
    def op(acao):
        t0=time.time(); r=p.request.post(B+"/vdi/operar",form={"_csrf":tok,"id":vid,"acao":acao},max_redirects=0); dt=time.time()-t0
        p.goto(B+"/vdi"); print(f"{acao} ({dt:.1f}s) ->", linha(p))
    op("ligar")
    for i in range(18):
        time.sleep(10); p.goto(B+"/vdi")
        if "DISPONIVEL" in linha(p): break
    print("após", (i+1)*10, "s:", linha(p))
    op("desligar"); op("excluir")
    b.close()
