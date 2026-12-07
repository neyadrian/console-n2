import os
import sys
sys.stdout.reconfigure(encoding="utf-8")
from playwright.sync_api import sync_playwright
B=os.environ.get("CONSOLE_URL","https://192.168.56.10:8443")
with sync_playwright() as pw:
    b=pw.chromium.launch(channel="msedge",headless=True); ctx=b.new_context(ignore_https_errors=True)
    p=ctx.new_page()
    for i,(u,s) in enumerate([("leitor","x")]*5+[("leitor",os.environ["CONSOLE_SENHA"]),("admin",os.environ["CONSOLE_SENHA"])]):
        p.goto(B+"/login"); p.fill("input[name=username]",u); p.fill("input[name=password]",s); p.click("button[type=submit]"); p.wait_for_load_state()
        msg=p.inner_text(".alert") if p.query_selector(".alert") else ""
        print(i+1,u,s,"->",p.url.replace(B,""),"|",msg.strip()[:90])
    p.screenshot(path=sys.argv[1]+"/login-bloqueado.png")
    b.close()
