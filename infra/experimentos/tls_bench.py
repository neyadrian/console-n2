#!/usr/bin/env python3
"""Experimento do serviço exclusivo (PKI, §8.5): custo do TLS no Apache do Debian.

Compara HTTP (80) e HTTPS (443, certificado site.empresa.test emitido pela CA do painel)
com conexão nova a cada requisição e com conexão reaproveitada (keep-alive), em
concorrência 1, 4 e 16. Cada cenário faz um aquecimento e depois N requisições.

Uso:  python tls_bench.py --ca ca-root.crt [--n 300] [--ip 192.168.56.10] > resultado.csv
O certificado da CA é publicado em http://<ip>/pki/ca-root.crt.
"""
import argparse
import http.client
import socket
import ssl
import statistics
import sys
import threading
import time

HOST = "site.empresa.test"


class HTTPSPorIP(http.client.HTTPSConnection):
    """Conecta no IP, mas valida o certificado pelo nome (SNI + hostname); reconecta sozinha."""

    def __init__(self, ip, ctx):
        super().__init__(HOST, 443, context=ctx, timeout=10)
        self.ip = ip

    def connect(self):
        raw = socket.create_connection((self.ip, 443), timeout=self.timeout)
        raw.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        self.sock = self._context.wrap_socket(raw, server_hostname=HOST)


class HTTPPorIP(http.client.HTTPConnection):
    def __init__(self, ip):
        super().__init__(ip, 80, timeout=10)

    def connect(self):
        super().connect()
        self.sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)


class Conexao:
    def __init__(self, ip, https, ctx):
        self.ip, self.https, self.ctx = ip, https, ctx
        self.c = None

    def get(self, keepalive):
        if self.c is None:
            self.c = HTTPSPorIP(self.ip, self.ctx) if self.https else HTTPPorIP(self.ip)
        self.c.request("GET", "/", headers={"Host": HOST, "Connection": "keep-alive" if keepalive else "close"})
        r = self.c.getresponse()
        corpo = r.read()
        if r.status != 200:
            raise RuntimeError("HTTP %d" % r.status)
        if not keepalive or r.will_close:
            # sem keep-alive, ou o Apache encerrou (MaxKeepAliveRequests=100): próxima requisição abre outra conexão
            self.c.close()
            if not keepalive:
                self.c = None
        return len(corpo)


def cenario(ip, https, keepalive, conc, n, ctx):
    lat, erros, lock = [], [0], threading.Lock()
    por_worker = n // conc

    def worker():
        con = Conexao(ip, https, ctx)
        for _ in range(3):  # aquecimento
            con.get(keepalive)
        local = []
        for _ in range(por_worker):
            t0 = time.perf_counter()
            try:
                con.get(keepalive)
                local.append((time.perf_counter() - t0) * 1000)
            except Exception:
                with lock: erros[0] += 1
                con.c = None
        with lock: lat.extend(local)

    ts = [threading.Thread(target=worker) for _ in range(conc)]
    inicio = time.perf_counter()
    for t in ts: t.start()
    for t in ts: t.join()
    dur = time.perf_counter() - inicio
    lat.sort()
    p = lambda q: lat[min(len(lat) - 1, int(q * len(lat)))]
    return {
        "protocolo": "HTTPS" if https else "HTTP", "conexao": "keep-alive" if keepalive else "nova",
        "concorrencia": conc, "requisicoes": len(lat), "erros": erros[0],
        "req_s": round(len(lat) / dur, 1), "media_ms": round(statistics.mean(lat), 2),
        "p50_ms": round(p(0.50), 2), "p95_ms": round(p(0.95), 2), "max_ms": round(lat[-1], 2),
    }


def main():
    a = argparse.ArgumentParser()
    a.add_argument("--ip", default="192.168.56.10")
    a.add_argument("--ca", required=True)
    a.add_argument("--n", type=int, default=320)
    a.add_argument("--rodadas", type=int, default=3)
    args = a.parse_args()
    ctx = ssl.create_default_context(cafile=args.ca)
    ctx.minimum_version = ssl.TLSVersion.TLSv1_2
    # prova de que a cadeia e o nome são verificados antes de medir
    with socket.create_connection((args.ip, 443), timeout=5) as raw, ctx.wrap_socket(raw, server_hostname=HOST) as s:
        cert = s.getpeercert()
        print("# TLS verificado:", s.version(), s.cipher()[0], "serial", cert.get("serialNumber"), file=sys.stderr)
    campos = ["rodada", "protocolo", "conexao", "concorrencia", "requisicoes", "erros", "req_s", "media_ms", "p50_ms", "p95_ms", "max_ms"]
    print(";".join(campos))
    for rodada in range(1, args.rodadas + 1):
        for conc in (1, 4, 16):
            for keep in (False, True):
                for https in (False, True):
                    r = cenario(args.ip, https, keep, conc, args.n, ctx)
                    r["rodada"] = rodada
                    print(";".join(str(r[c]) for c in campos), flush=True)
                    time.sleep(1)


if __name__ == "__main__":
    main()
