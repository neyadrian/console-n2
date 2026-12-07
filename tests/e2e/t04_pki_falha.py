import os
import sys, re
sys.stdout.reconfigure(encoding="utf-8")
from playwright.sync_api import sync_playwright

B = os.environ.get("CONSOLE_URL", "https://192.168.56.10:8443")
OUT = sys.argv[1]
etapa = sys.argv[2]

with sync_playwright() as pw:
    b = pw.chromium.launch(channel="msedge", headless=True)
    ctx = b.new_context(ignore_https_errors=True, viewport={"width": 1440, "height": 1000})
    p = ctx.new_page()
    p.goto(B + "/login"); p.fill("input[name=username]", "admin"); p.fill("input[name=password]",os.environ["CONSOLE_SENHA"])
    p.click("button[type=submit]"); p.wait_for_load_state()
    if etapa == "nome":
        for host, porta, nome in [("console.empresa.test", 8443, "ok"), ("site.empresa.test", 8443, "nome-errado"),
                                  ("site.empresa.test", 443, "apache")]:
            p.goto(f"{B}/pki?testeHost={host}&testePorta={porta}")
            res = p.inner_text("pre.console-output >> nth=1")
            print(f"== {host}:{porta}\n{res}\n")
            p.locator("section:has-text('Testar cadeia TLS')").screenshot(path=f"{OUT}/tls-{nome}.png")
    elif etapa == "reemitir":
        p.goto(B + "/pki")
        p.fill("#cn", "descartavel.empresa.test"); p.fill("#sanDns", ""); p.fill("#sanIp", "")
        p.once("dialog", lambda d: d.accept())
        p.click("form[action$='/pki/emitir'] button[type=submit]"); p.wait_for_load_state()
        print(re.sub(r"\s+", " ", p.inner_text(".alert")))
        print([re.sub(r"\s+", " ", r.inner_text()) for r in p.query_selector_all("table.custom-table tbody tr")])
        p.screenshot(path=f"{OUT}/pki-reemitido.png", full_page=True)
    b.close()
