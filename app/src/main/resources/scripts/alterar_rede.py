import base64
import csv
import fcntl
import ipaddress
import json
import os
import re
import subprocess
import sys
import tempfile
import time
from pathlib import Path


ZONA = "empresa.test"
DNS = "192.168.100.10"
REGISTROS = re.compile(r"^\s*([^\s;]+)\s+(?:\d+\s+)?IN\s+(\w+)\b", re.IGNORECASE)
SERIAL = re.compile(r"^(\s*)(\d+)(\s*;\s*Serial\b)", re.MULTILINE | re.IGNORECASE)
TIPOS_DNS = {"A", "CNAME", "TXT"}
PROTEGIDOS = {"@", "ns1", "site", "mail", "console"}
KEA = "kea-dhcp4-server"


class Recusa(Exception):
    pass


def executar(*argumentos):
    return subprocess.run(argumentos, check=True, capture_output=True, text=True, timeout=15).stdout.strip()


def dns_alterado(original, acao, argumentos):
    nome, tipo, *dados = argumentos
    if nome in PROTEGIDOS:
        raise Recusa("Este registro é usado pela infraestrutura do laboratório.")
    linhas = original.splitlines(keepends=True)
    registros = []
    for indice, linha in enumerate(linhas):
        registro = REGISTROS.match(linha)
        if registro and registro[1].lower().removesuffix("." + ZONA + ".") == nome:
            registros.append((indice, registro[2].upper()))

    if acao == "remover" and not tipo:
        if len(registros) != 1:
            raise Recusa("Selecione o tipo de um registro existente.")
        tipo = registros[0][1]
    removidos = {indice for indice, existente in registros if existente == tipo}
    if acao == "salvar":
        if any(existente != tipo and "CNAME" in (existente, tipo) for _, existente in registros):
            raise Recusa("CNAME não pode compartilhar o nome com outro tipo de registro.")
        if len(removidos) > 1:
            raise Recusa("O nome e o tipo têm vários valores. A edição requer um registro único.")
    elif not removidos or tipo not in TIPOS_DNS:
        raise Recusa("O registro selecionado não está disponível para remoção.")

    texto = "".join(linha for indice, linha in enumerate(linhas) if indice not in removidos)
    if acao == "salvar":
        texto = texto.rstrip("\n") + f"\n{nome:<12} IN  {tipo:<6} {dados[0]}\n"
    return texto


def proximo_serial(original, candidato):
    serial = SERIAL.search(original)
    if not serial or not SERIAL.search(candidato):
        raise Recusa("Não foi possível identificar o serial SOA da zona.")
    novo_serial = (int(serial[2]) + 1) % (2 ** 32)
    return SERIAL.sub(lambda match: f"{match[1]}{novo_serial}{match[3]}", candidato, count=1)


def dhcp_alterado(original, acao, argumentos):
    dados = json.loads(original)
    kea = dados["Dhcp4"]
    subrede = next(sub for sub in kea["subnet4"] if sub["subnet"] == "192.168.100.0/24")
    reservas = subrede.setdefault("reservations", [])
    mac = argumentos[0]
    indice = next((i for i, reserva in enumerate(reservas) if reserva.get("hw-address", "").lower() == mac), None)

    if acao == "remover":
        if indice is None:
            raise Recusa("A reserva selecionada não existe.")
        del reservas[indice]
    else:
        ip, hostname = argumentos[1:]
        rede = ipaddress.ip_network(subrede["subnet"])
        endereco = ipaddress.ip_address(ip)
        if endereco not in rede or endereco in (rede.network_address, rede.broadcast_address) or ip == DNS:
            raise Recusa("Endereço indisponível na sub-rede do laboratório.")
        if any(i != indice and reserva.get("ip-address") == ip for i, reserva in enumerate(reservas)):
            raise Recusa("Este IP já está reservado para outro cliente.")
        arquivo_concessoes = Path(kea["lease-database"]["name"])
        concessao = None
        with arquivo_concessoes.open() as arquivo:
            for linha in csv.DictReader(arquivo):
                if linha["address"] == ip:
                    concessao = linha
        if (concessao and concessao["hwaddr"].lower() != mac and concessao["valid_lifetime"] != "0"
                and int(concessao["expire"]) > time.time()):
            raise Recusa("Este IP tem uma concessão vigente para outro cliente.")
        reserva = {"hw-address": mac, "ip-address": ip, "hostname": hostname}
        if indice is None:
            reservas.append(reserva)
        else:
            reservas[indice].update(reserva)
    return json.dumps(dados, indent=2) + "\n"


def temporario(destino, conteudo, atributos):
    fd, caminho = tempfile.mkstemp(dir=destino.parent, prefix=".console-rede-")
    arquivo = Path(caminho)
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="") as saida:
            saida.write(conteudo)
        os.chown(arquivo, atributos.st_uid, atributos.st_gid)
        os.chmod(arquivo, atributos.st_mode & 0o777)
    except BaseException:
        arquivo.unlink(missing_ok=True)
        raise
    return arquivo


def validar(modulo, arquivo):
    if modulo == "dns":
        executar("named-checkzone", ZONA, str(arquivo))
    else:
        usuario = executar("systemctl", "show", "--value", "--property=User", KEA)
        comando = ("/usr/sbin/kea-dhcp4", "-t", str(arquivo))
        if usuario and usuario != "root":
            comando = ("runuser", "-u", usuario, "--", *comando)
        executar(*comando)


def ativar(modulo, conteudo):
    if modulo == "dhcp":
        executar("systemctl", "restart", KEA)
        executar("systemctl", "is-active", KEA)
        return
    executar("rndc", "reload", ZONA)
    serial = SERIAL.search(conteudo)[2]
    for _ in range(5):
        resposta = executar("dig", "@" + DNS, ZONA, "SOA", "+short", "+time=1", "+tries=1").split()
        if len(resposta) >= 3 and resposta[2] == serial:
            return
        time.sleep(0.25)
    raise RuntimeError("O BIND não confirmou o serial publicado.")


def alterar(modulo, acao, argumentos):
    if modulo == "dns":
        arquivo = Path("/etc/bind/db.empresa.test")
    else:
        arquivo = Path("/etc/kea/kea-dhcp4.conf")
    backup = arquivo.with_name(arquivo.name + ".bak")
    bloqueio = arquivo.with_name("." + arquivo.name + ".console.lock")
    with bloqueio.open("a") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError as error:
            raise Recusa("Já existe uma alteração em andamento neste serviço.") from error
        original = arquivo.read_text(encoding="utf-8")
        atributos = arquivo.stat()
        if acao == "restaurar":
            if not backup.is_file():
                raise Recusa("Ainda não existe backup de uma alteração bem-sucedida.")
            candidato = backup.read_text(encoding="utf-8")
        elif modulo == "dns":
            candidato = dns_alterado(original, acao, argumentos)
        else:
            candidato = dhcp_alterado(original, acao, argumentos)
        if candidato == original:
            raise Recusa("A configuração já tem esses valores.")
        if modulo == "dns":
            candidato = proximo_serial(original, candidato)
        proximo = temporario(arquivo, candidato, atributos)
        anterior = None
        try:
            validar(modulo, proximo)
            anterior = temporario(arquivo, original, atributos)
            os.replace(proximo, arquivo)
            try:
                ativar(modulo, candidato)
                os.replace(anterior, backup)
            except (OSError, RuntimeError, subprocess.SubprocessError):
                if modulo == "dns":
                    restaurado = proximo_serial(candidato, original)
                    anterior.write_text(restaurado, encoding="utf-8")
                else:
                    restaurado = original
                os.replace(anterior, arquivo)
                ativar(modulo, restaurado)
                print("CONSOLE_REDE_FALHA: Não foi possível aplicar a mudança. A configuração anterior foi restaurada.")
                return
        finally:
            proximo.unlink(missing_ok=True)
            if anterior is not None:
                anterior.unlink(missing_ok=True)
    print("CONSOLE_REDE_OK")


if __name__ == "__main__":
    modulo, acao, *entrada = sys.argv[1:]
    if (modulo, acao) not in {
        ("dns", "salvar"), ("dns", "remover"), ("dns", "restaurar"),
        ("dhcp", "salvar"), ("dhcp", "remover"), ("dhcp", "restaurar")
    }:
        sys.exit(2)
    argumentos = [base64.b64decode(valor, validate=True).decode("utf-8") for valor in entrada]
    try:
        alterar(modulo, acao, argumentos)
    except Recusa as erro:
        print("CONSOLE_REDE_RECUSADO: " + str(erro))
    except (OSError, RuntimeError, ValueError, KeyError, StopIteration, subprocess.SubprocessError):
        print("CONSOLE_REDE_FALHA: O Debian não concluiu a alteração. Consulte o serviço antes de repetir.")
