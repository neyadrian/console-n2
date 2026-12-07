import os
import sys, re
sys.stdout.reconfigure(encoding="utf-8")
from playwright.sync_api import sync_playwright
B=os.environ.get("CONSOLE_URL","https://192.168.56.10:8443"); OUT=sys.argv[1]
with sync_playwright() as pw:
    b=pw.chromium.launch(channel="msedge",headless=True); ctx=b.new_context(ignore_https_errors=True,viewport={"width":1440,"height":1000})
    p=ctx.new_page(); p.goto(B+"/login"); p.fill("input[name=username]","admin"); p.fill("input[name=password]",os.environ["CONSOLE_SENHA"]); p.click("button[type=submit]"); p.wait_for_load_state()
    for serial in sys.argv[2:]:
        p.goto(B+"/pki"); p.once("dialog", lambda d: d.accept())
        p.click(f"tr:has(td.mono:text-is('{serial}')) form[action$='/pki/renovar'] button"); p.wait_for_load_state()
        print(serial, "->", re.sub(r"\s+"," ",p.inner_text(".alert")))
    print([re.sub(r"\s+"," ",r.inner_text()) for r in p.query_selector_all("table.custom-table tbody tr")])
    p.screenshot(path=OUT+"/pki-renovado.png", full_page=True)
    p.goto(B+"/pki?testeHost=site.empresa.test&testePorta=443"); print(p.inner_text("pre.console-output >> nth=1"))
    b.close()
