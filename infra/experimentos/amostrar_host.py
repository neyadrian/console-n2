"""Amostragem do host Windows a cada 2 s: CPU total (psutil, intervalo de 2 s), RAM usada,
disco livre em D: e, por processo VBoxHeadless/VirtualBoxVM, CPU% e memória (working set)."""
import psutil, time, sys, os, re, csv, datetime
saida, parar = sys.argv[1], sys.argv[2]
def vms():
    r={}
    for p in psutil.process_iter(["name","cmdline"]):
        n=(p.info["name"] or "").lower()
        if n.startswith(("vboxheadless","virtualboxvm")):
            cl=" ".join(p.info["cmdline"] or [])
            m=re.search(r"--(?:startvm|comment)\s+\"?([^\" ]+)",cl)
            r[p.pid]=(m.group(1) if m else str(p.pid), p)
    return r
procs=vms()
for _,(_,p) in procs.items():
    try: p.cpu_percent(None)
    except Exception: pass
psutil.cpu_percent(None)
with open(saida,"w",newline="",encoding="utf-8") as f:
    w=csv.writer(f); w.writerow(["hora","cpu_host_pct","ram_usada_mb","ram_total_mb","disco_d_livre_gb","vms"])
    while not os.path.exists(parar):
        time.sleep(2)
        novos=vms()
        for pid,(nome,p) in novos.items():
            if pid not in procs:
                try: p.cpu_percent(None)
                except Exception: pass
        procs={**{k:v for k,v in procs.items() if k in novos}, **{k:v for k,v in novos.items() if k not in procs}}
        agg={}
        for pid,(nome,p) in procs.items():
            try:
                c,m=agg.get(nome,(0.0,0)); agg[nome]=(c+p.cpu_percent(None)/psutil.cpu_count(), m+p.memory_info().rss//2**20)
            except Exception: pass
        det=[f"{n}:{c:.1f}%:{m}MB" for n,(c,m) in sorted(agg.items())]
        vm=psutil.virtual_memory()
        w.writerow([datetime.datetime.now().strftime("%H:%M:%S"), psutil.cpu_percent(None), (vm.total-vm.available)//2**20, vm.total//2**20,
                    round(psutil.disk_usage("D:\\").free/2**30,2), " ".join(det)]); f.flush()
