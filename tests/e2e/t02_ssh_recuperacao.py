import os
import sys, re, time, uuid, json
sys.stdout.reconfigure(encoding="utf-8")
from playwright.sync_api import sync_playwright
B=os.environ.get("CONSOLE_URL","https://192.168.56.10:8443")
with sync_playwright() as pw:
    b=pw.chromium.launch(channel="msedge",headless=True); ctx=b.new_context(ignore_https_errors=True,viewport={"width":1440,"height":1000})
    p=ctx.new_page(); p.goto(B+"/login"); p.fill("input[name=username]","admin"); p.fill("input[name=password]",os.environ["CONSOLE_SENHA"]); p.click("button[type=submit]"); p.wait_for_load_state()
    def tarefa(acao):
        p.goto(B+"/servicos"); tok=p.input_value("input[name=_csrf] >> nth=0")
        r=p.request.post(B+"/servicos/operar",form={"_csrf":tok,"servico":"ssh","acao":acao,"chave":str(uuid.uuid4())},max_redirects=0)
        tid=r.headers["location"].rsplit("/",1)[1]
        for _ in range(30):
            j=p.request.get(B+"/api/tarefas/"+tid).json()
            if j.get("status") not in ("SOLICITADA","EM_EXECUCAO"): break
            time.sleep(1)
        print(f"tarefa {tid} {acao} ssh ->", {k:j.get(k) for k in ("status","estadoAntes","estadoDepois","duracaoMs","mensagemRetorno")})
    def monitor(rot):
        j=p.request.get(B+"/api/monitor").json(); print(f"  [{rot}] monitor: sshOk={j.get('sshOk')} falhas={j.get('falhasConsecutivas')} erro={str(j.get('erro'))[:70]}")
    monitor("antes"); tarefa("stop")
    for i in range(3): time.sleep(4); monitor(f"ssh parado +{4*(i+1)}s")
    p.goto(B+"/dashboard"); p.wait_for_timeout(13000); p.screenshot(path=sys.argv[1]+"/ssh-parado-dashboard.png",full_page=True)
    p.goto(B+"/servicos"); print("  servicos:", re.sub(r"\s+"," ",p.inner_text("main"))[:260])
    tarefa("start"); time.sleep(5); monitor("após start")
    p.goto(B+"/ssh"); print("  /ssh:", re.sub(r"\s+"," ",p.inner_text("main"))[100:330])
    b.close()
