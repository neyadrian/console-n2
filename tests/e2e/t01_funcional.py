import os
import sys, re, time, uuid
sys.stdout.reconfigure(encoding="utf-8")
from playwright.sync_api import sync_playwright

B = os.environ.get("CONSOLE_URL", "https://192.168.56.10:8443")
OUT = sys.argv[1]
SENHA = os.environ["CONSOLE_SENHA"]


def login(ctx, user, pw):
    p = ctx.new_page()
    p.goto(B + "/login"); p.fill("input[name=username]", user); p.fill("input[name=password]", pw)
    p.click("button[type=submit]"); p.wait_for_load_state()
    return p


def csrf(p):
    return p.input_value("input[name=_csrf] >> nth=0")


def txt(p, sel="main"):
    return re.sub(r"\s+", " ", p.inner_text(sel))[:400]


with sync_playwright() as pw:
    b = pw.chromium.launch(channel="msedge", headless=True)
    ctx = b.new_context(ignore_https_errors=True, viewport={"width": 1440, "height": 900})
    ad = login(ctx, "admin", SENHA)
    print("1 login admin ->", ad.url)
    r = ad.request.get(B + "/dashboard")
    h = r.headers
    print("  HSTS:", h.get("strict-transport-security"), "| CSP:", (h.get("content-security-policy") or "")[:40], "| X-Corr:", h.get("x-correlation-id"))
    ck = [c for c in ctx.cookies() if c["name"] == "JSESSIONID"][0]
    print("  cookie secure=%s httpOnly=%s sameSite=%s" % (ck["secure"], ck["httpOnly"], ck["sameSite"]))

    ad.goto(B + "/ssh"); print("2 SSH:", txt(ad)[:300]); ad.screenshot(path=OUT + "/ssh.png", full_page=True)

    # 3. Tarefa assíncrona com chave de idempotência (envio duplo)
    ad.goto(B + "/servicos"); tok = csrf(ad); chave = str(uuid.uuid4())
    form = {"_csrf": tok, "servico": "vsftpd", "acao": "restart", "chave": chave}
    r1 = ad.request.post(B + "/servicos/operar", form=form, max_redirects=0)
    r2 = ad.request.post(B + "/servicos/operar", form=form, max_redirects=0)
    l1, l2 = r1.headers.get("location"), r2.headers.get("location")
    print("3 envio duplo ->", l1, "|", l2, "| mesma tarefa:", l1 == l2)
    ad.goto(l1)
    for _ in range(20):
        t = txt(ad)
        if "CONCLUIDA" in t or "FALHA" in t or "DESCONHECIDO" in t: break
        time.sleep(1); ad.reload()
    print("  tarefa:", t[:350]); ad.screenshot(path=OUT + "/tarefa.png", full_page=True)
    # concorrência: duas chaves diferentes no mesmo serviço ao mesmo tempo
    ra = ad.request.post(B + "/servicos/operar", form={**form, "chave": str(uuid.uuid4())}, max_redirects=0)
    rb = ad.request.post(B + "/servicos/operar", form={**form, "chave": str(uuid.uuid4())}, max_redirects=0)
    print("  concorrentes ->", ra.headers.get("location"), "|", rb.headers.get("location"))
    time.sleep(6)
    ad.goto(B + "/tarefas"); print("  /tarefas:", txt(ad)[:300])

    # 4. Logs com filtros e paginação
    for q in ["service=apache2&lines=500", "service=vsftpd&lines=100", "service=postfix&nivel=erro&lines=2000",
              "service=geral&q=console&lines=1000", "service=pki", "service=../../etc/shadow"]:
        ad.goto(B + "/logs?" + q); print("4 logs", q, "->", txt(ad)[:160])
    ad.screenshot(path=OUT + "/logs.png", full_page=True)

    # 5. Auditoria filtrada + CSV
    ad.goto(B + "/auditoria?resultado=RECUSADO"); print("5 auditoria RECUSADO:", txt(ad)[:250])
    ad.screenshot(path=OUT + "/auditoria.png", full_page=True)
    r = ad.request.get(B + "/auditoria/exportar.csv?usuario=admin")
    body = r.text(); print("  CSV", r.status, r.headers.get("content-type"), len(body.splitlines()), "linhas; cab:", body.splitlines()[0][:120])

    # 6. Usuários: cria operador com caixa suporte
    ad.goto(B + "/usuarios"); tok = csrf(ad)
    novo = "op" + uuid.uuid4().hex[:5]
    r = ad.request.post(B + "/usuarios/criar", form={"_csrf": tok, "username": novo, "senha": "Senha-forte-1", "perfil": "OPERADOR", "caixas": "suporte"})
    ad.goto(B + "/usuarios"); print("6 usuarios:", txt(ad)[:300]); ad.screenshot(path=OUT + "/usuarios.png", full_page=True)

    # 7. E-mail com três evidências, como o novo operador
    ctx2 = b.new_context(ignore_https_errors=True)
    op = login(ctx2, novo, "Senha-forte-1"); print("7 login", novo, "->", op.url)
    op.goto(B + "/email?conta=aluno"); print("  operador abre caixa aluno ->", op.url, txt(op)[:160])
    op.goto(B + "/email"); tok = csrf(op)
    op.fill("#dest", "aluno@empresa.test"); op.fill("#ass", "Teste fase 4"); op.fill("#msg", "Mensagem de teste do painel.")
    op.once("dialog", lambda d: d.accept())
    op.click("form[action$='/email/enviar'] button[type=submit]"); op.wait_for_load_state()
    print("  envio:", txt(op)[:500]); op.screenshot(path=OUT + "/email.png", full_page=True)
    r = op.request.get(B + "/usuarios", max_redirects=0); print("  operador GET /usuarios ->", r.status, r.headers.get("location"))
    r = op.request.get(B + "/api/tarefas/1"); print("  operador api tarefa ->", r.status)

    # 8. Leitor
    ctx3 = b.new_context(ignore_https_errors=True)
    le = login(ctx3, "leitor", SENHA)
    le.goto(B + "/servicos"); tok = csrf(le)
    r = le.request.post(B + "/servicos/operar", form={"_csrf": tok, "servico": "vsftpd", "acao": "stop", "chave": str(uuid.uuid4())}, max_redirects=0)
    print("8 leitor POST operar ->", r.status, r.headers.get("location"))
    r = le.request.get(B + "/auditoria", max_redirects=0); print("  leitor /auditoria ->", r.status, r.headers.get("location"))

    # 9. PKI: teste TLS do próprio painel
    ad.goto(B + "/pki?testeHost=console.empresa.test"); print("9 PKI:", txt(ad, "pre.console-output >> nth=1")[:300] if ad.query_selector("pre.console-output >> nth=1") else txt(ad)[:300])
    ad.goto(B + "/vdi"); print("10 VDI:", txt(ad)[:300]); ad.screenshot(path=OUT + "/vdi.png", full_page=True)
    ad.goto(B + "/dashboard"); ad.wait_for_timeout(6000); print("11 dashboard:", txt(ad)[:250]); ad.screenshot(path=OUT + "/dashboard.png", full_page=True)

    # 12. Bloqueio por tentativas (por último: bloqueia a origem por 10 min)
    if "--bloqueio" in sys.argv:
        ctx4 = b.new_context(ignore_https_errors=True)
        for i in range(6):
            p = login(ctx4, "naoexiste", "errada"); print("12 tentativa", i + 1, "->", p.url.replace(B, "")); p.close()
    b.close()
    print("usuario_criado=" + novo)
