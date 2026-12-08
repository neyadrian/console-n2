import argparse
import ctypes
import hmac
import json
import logging
import os
import re
import shutil
import subprocess
import threading
import time
from ctypes import wintypes
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from uuid import UUID, uuid4


NOME_VM = re.compile(r"LAB-[A-Z0-9]{1,32}-[A-F0-9]{6}\Z")
PERFIS = {(1, 2048), (2, 4096)}
VM_PARADA = {"poweroff", "aborted"}
MAX_INSTANCIAS = 2


class ErroAgente(Exception):
    def __init__(self, status, mensagem):
        super().__init__(mensagem)
        self.status = status


class MemoriaWindows(ctypes.Structure):
    _fields_ = [("tamanho", wintypes.DWORD), ("uso", wintypes.DWORD)] + [
        (nome, ctypes.c_ulonglong) for nome in (
            "total", "livre", "arquivo_paginacao", "paginacao_livre",
            "virtual", "virtual_livre", "virtual_estendido")
    ]


def memoria_disponivel():
    estado = MemoriaWindows()
    estado.tamanho = ctypes.sizeof(estado)
    if not ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(estado)):
        raise ctypes.WinError()
    return estado.livre // (1024 ** 2)


class AgenteVdi:
    def __init__(self, config, pasta_estado):
        self.vbox = Path(config["virtualBox"]).resolve(strict=True)
        self.base = str(UUID(config["uuidBase"]))
        self.snapshot = str(UUID(config["uuidSnapshot"]))
        self.pasta_vms = Path(config["pastaInstancias"]).resolve()
        self.pasta_vms.mkdir(parents=True, exist_ok=True)
        self.pasta_estado = pasta_estado
        self.pasta_estado.mkdir(exist_ok=True)
        self.mutacao = threading.Lock()
        self.recuperar_interrompidas()

    def recuperar_interrompidas(self):
        """Na partida nenhuma criação está em andamento: um cadastro ainda em "criando" é de um
        agente encerrado no meio da clonagem. Passa a "interrompida" para o painel mostrar o
        estado real e permitir a exclusão controlada dos recursos parciais."""
        for manifesto in self.pasta_estado.glob("LAB-*.json"):
            try:
                registro = json.loads(manifesto.read_text(encoding="utf-8"))
            except (OSError, ValueError):
                logging.warning("Cadastro ilegível ignorado: %s", manifesto.name)
                continue
            if registro.get("fase") == "criando":
                registro["fase"] = "interrompida"
                self.salvar(registro)
                logging.warning("Criação de %s interrompida por encerramento do agente; marcada para limpeza", registro.get("nome"))

    # Comandos só de leitura: o VBoxSVC às vezes recusa uma chamada enquanto
    # está ocupado (ex.: GUI do VirtualBox aberta); repetir é seguro.
    LEITURA = {"showvminfo", "snapshot", "list", "guestproperty", "metrics"}

    def vboxmanage(self, *argumentos, timeout=12):
        leitura = argumentos[0] in self.LEITURA and not {"take", "set", "delete", "setup"} & set(argumentos)
        tentativas = 3 if leitura else 1
        for tentativa in range(1, tentativas + 1):
            try:
                resultado = subprocess.run(
                    [str(self.vbox), *argumentos], timeout=timeout, check=True,
                    capture_output=True, text=True, encoding="utf-8", errors="replace",
                    creationflags=subprocess.CREATE_NO_WINDOW,
                )
                return resultado.stdout
            except subprocess.CalledProcessError as erro:
                logging.warning("VBoxManage %s falhou (tentativa %d/%d): %s", argumentos[0],
                                tentativa, tentativas, (erro.stderr or "").strip()[:300])
                if tentativa == tentativas:
                    raise
                time.sleep(2)

    def informacoes(self, uuid):
        saida = self.vboxmanage("showvminfo", uuid, "--machinereadable")
        return {chave.strip('"'): valor.strip('"') for linha in saida.splitlines()
                if "=" in linha for chave, valor in [linha.split("=", 1)]}

    def inventario(self):
        base = self.informacoes(self.base)
        rodando = self.vboxmanage("list", "runningvms")
        return {
            "cpusHost": os.cpu_count() or 1,
            "ramLivreMb": memoria_disponivel(),
            "discoLivreGb": round(shutil.disk_usage(self.pasta_vms).free / (1024 ** 3), 1),
            "vmsAtivas": len(rodando.splitlines()),
            "baseDisponivel": self.base_pronta(base),
        }

    def base_pronta(self, base):
        if base.get("VMState") != "poweroff":
            return False
        snapshots = self.vboxmanage("snapshot", self.base, "list", "--machinereadable")
        return bool(re.search(r'^SnapshotUUID(?:-[\d-]+)?="' + re.escape(self.snapshot) + r'"$',
                              snapshots, re.MULTILINE))

    def manifesto(self, nome):
        return self.pasta_estado / (nome + ".json")

    def salvar(self, registro):
        destino = self.manifesto(registro["nome"])
        arquivo = destino.with_suffix(".tmp")
        arquivo.write_text(json.dumps(registro), encoding="utf-8")
        os.replace(arquivo, destino)

    def carregar(self, nome):
        try:
            return json.loads(self.manifesto(nome).read_text(encoding="utf-8"))
        except FileNotFoundError as erro:
            raise ErroAgente(404, "Instância ausente no cadastro do agente.") from erro

    def vm_do_agente(self, registro):
        uuid = str(UUID(registro["uuid"]))
        if uuid == self.base:
            raise ErroAgente(409, "A imagem-base é protegida.")
        info = self.informacoes(uuid)
        pasta = (self.pasta_vms / registro["nome"]).resolve()
        arquivo = Path(info.get("CfgFile", "")).resolve()
        if (pasta.parent != self.pasta_vms or arquivo.parent != pasta
                or arquivo.suffix.lower() != ".vbox" or info.get("name") != registro["nome"]):
            raise ErroAgente(409, "A instância não corresponde ao cadastro do agente.")
        return info

    def ejetar_isos(self, uuid, info):
        """Esvazia drives de DVD com ISO (ex.: Guest Additions herdado do snapshot da base).
        Uma ISO nunca pertence à instância; deixá-la anexada impede a exclusão segura."""
        controladores = [valor for chave, valor in info.items() if chave.startswith("storagecontrollername")]
        for chave, valor in info.items():
            for ctl in controladores:
                m = re.fullmatch(re.escape(ctl) + r"-(\d+)-(\d+)", chave)
                if m and valor.lower().endswith(".iso"):
                    self.vboxmanage("storageattach", uuid, "--storagectl", ctl, "--port", m.group(1),
                                    "--device", m.group(2), "--type", "dvddrive", "--medium", "emptydrive")
                    logging.info("ISO %s removida de %s (%s)", Path(valor).name, uuid, chave)

    def capacidade(self, ram, nova=False):
        if memoria_disponivel() < ram + 2048:
            raise ErroAgente(409, "Memória livre insuficiente no Windows para este perfil.")
        disco = shutil.disk_usage(self.pasta_vms).free / (1024 ** 3)
        if disco < (25 if nova else 5):
            raise ErroAgente(409, "Espaço livre insuficiente na unidade das instâncias.")

    def criar(self, nome, cpus, ram):
        if type(cpus) is not int or type(ram) is not int or (cpus, ram) not in PERFIS:
            raise ErroAgente(400, "Perfil de hardware inválido.")
        if self.manifesto(nome).exists() or (self.pasta_vms / nome).exists():
            raise ErroAgente(409, "Já existe uma instância ou um registro com este nome.")
        if len(list(self.pasta_estado.glob("LAB-*.json"))) >= MAX_INSTANCIAS:
            raise ErroAgente(409, "Limite de instâncias cadastradas no host atingido.")
        self.capacidade(ram, nova=True)
        base = self.informacoes(self.base)
        if not self.base_pronta(base):
            raise ErroAgente(409, "A imagem-base desligada e o snapshot precisam estar disponíveis.")

        uuid = str(uuid4())
        registro = {"nome": nome, "uuid": uuid, "ramMb": ram, "fase": "criando"}
        self.salvar(registro)
        try:
            self.vboxmanage("clonevm", self.base, f"--snapshot={self.snapshot}", "--options=Link",
                            f"--name={nome}", f"--uuid={uuid}", f"--basefolder={self.pasta_vms}",
                            "--register", timeout=120)
            self.vm_do_agente(registro)
            self.vboxmanage("modifyvm", uuid, f"--cpus={cpus}", f"--memory={ram}",
                            "--nic1=intnet", "--intnet1=lab", "--cable-connected1=on")
            self.ejetar_isos(uuid, self.vm_do_agente(registro))
            # Identidade do convidado: o serviço n2-identidade da base lê esta propriedade no
            # primeiro boot e aplica hostname, machine-id e chaves SSH/RDP próprios.
            self.vboxmanage("guestproperty", "set", uuid, "/ConsoleN2/Hostname", nome.lower())
            info = self.vm_do_agente(registro)
            if not info.get("macaddress1") or info["macaddress1"] == base.get("macaddress1"):
                raise ErroAgente(409, "O clone não recebeu um MAC próprio.")
            self.vboxmanage("startvm", uuid, "--type", "headless", timeout=35)
            registro["fase"] = "pronta"
            self.salvar(registro)
            return {"uuid": uuid}
        except (subprocess.SubprocessError, OSError, ErroAgente):
            logging.exception("Provisionamento interrompido para %s", nome)
            registro["fase"] = "interrompida"
            self.salvar(registro)
            raise ErroAgente(503, "Provisionamento interrompido. Consulte a instância antes de repetir.")

    # A CPU vista pelo convidado (Guest/CPU/Load/*) veio inconsistente com as Guest Additions deste
    # kernel (Kernel 100 %, Idle 0 % com a VM ociosa); a CPU confiável é a do processo da VM no host.
    METRICAS = ("CPU/Load/User", "CPU/Load/Kernel", "RAM/Usage/Used", "Disk/Usage/Used",
                "Guest/RAM/Usage/Total", "Guest/RAM/Usage/Free")
    PERIODO_METRICAS = 5

    def consumo(self, uuid):
        """Consumo medido pelo VirtualBox (VBoxManage metrics, média do último período de 5 s):
        CPU e memória residente do processo da VM no host, memória em uso vista pelo convidado
        (Guest Additions; "Free" já inclui o cache) e espaço real dos discos. A coleta é ligada na primeira consulta da VM;
        até o primeiro período fechar, os valores vêm vazios."""
        try:
            saida = self.vboxmanage("metrics", "query", uuid, ",".join(self.METRICAS))
        except subprocess.SubprocessError:
            return {}
        valores = {}
        for linha in saida.splitlines():
            m = re.match(r"^\S+\s+(\S+)\s+([\d.]+)\s*(%|kB|MB)?\s*$", linha.strip())
            if m and m.group(1) in self.METRICAS:
                valores[m.group(1)] = float(m.group(2))
        if not valores:
            try:
                self.vboxmanage("metrics", "setup", "--period", str(self.PERIODO_METRICAS), "--samples", "1", uuid)
            except subprocess.SubprocessError:
                pass
            return {}
        consumo = {"fonte": "VBoxManage metrics", "periodoS": self.PERIODO_METRICAS}
        if "CPU/Load/User" in valores:
            consumo["cpuHostPct"] = round(valores["CPU/Load/User"] + valores.get("CPU/Load/Kernel", 0), 1)
        if "RAM/Usage/Used" in valores:
            consumo["ramHostMb"] = round(valores["RAM/Usage/Used"] / 1024)
        if "Disk/Usage/Used" in valores:
            consumo["discoMb"] = round(valores["Disk/Usage/Used"])
        total = valores.get("Guest/RAM/Usage/Total")
        if total and "Guest/RAM/Usage/Free" in valores:
            consumo["ramConvidadoTotalMb"] = round(total / 1024)
            consumo["ramConvidadoUsadaMb"] = round(max(total - valores["Guest/RAM/Usage/Free"], 0) / 1024)
        return consumo

    def operar(self, acao, nome, uuid_requisitado):
        registro = self.carregar(nome)
        uuid = registro["uuid"]
        if uuid_requisitado and uuid_requisitado != uuid:
            raise ErroAgente(409, "UUID diferente do cadastro do agente.")
        if registro["fase"] == "criando" and acao != "status":
            raise ErroAgente(409, "A instância ainda está sendo criada.")
        if acao == "status" and registro["fase"] in {"criando", "interrompida"}:
            return {"uuid": uuid, "estado": registro["fase"], "mac": "", "ip": ""}
        if acao == "excluir" and registro["fase"] == "interrompida":
            cadastradas = self.vboxmanage("list", "vms")
            if f"{{{uuid}}}" not in cadastradas:
                # Clone não chegou a ser registrado: remove só a pasta exclusiva da instância, se sobrou.
                pasta = (self.pasta_vms / nome).resolve()
                if pasta.parent == self.pasta_vms and pasta.is_dir():
                    shutil.rmtree(pasta)
                    logging.info("Pasta parcial de %s removida", nome)
                arquivo = self.pasta_estado.parent / "arquivadas"
                arquivo.mkdir(exist_ok=True)
                os.replace(self.manifesto(nome), arquivo / f"{nome}-{uuid}.json")
                return {"uuid": uuid, "estado": "excluida"}
            # Registrado, mas nunca entregue ao usuário: pode ser desligado sem ACPI antes da exclusão.
            if self.vm_do_agente(registro).get("VMState") not in VM_PARADA:
                self.vboxmanage("controlvm", uuid, "poweroff", timeout=30)
                for _ in range(15):
                    time.sleep(1)
                    if self.vm_do_agente(registro).get("VMState") in VM_PARADA:
                        break
        info = self.vm_do_agente(registro)
        estado = info.get("VMState")
        if acao == "status":
            resposta = {"uuid": uuid, "estado": estado, "mac": info.get("macaddress1", ""), "ip": ""}
            if estado == "running":
                resposta["consumo"] = self.consumo(uuid)
            return resposta
        if acao == "ligar":
            if estado == "running":
                return {"uuid": uuid, "estado": estado}
            if registro["fase"] != "pronta" or estado not in VM_PARADA | {"saved"}:
                raise ErroAgente(409, "A instância não está pronta para iniciar.")
            self.capacidade(registro["ramMb"])
            self.vboxmanage("startvm", uuid, "--type", "headless", timeout=35)
            return {"uuid": uuid, "estado": "running"}
        if acao == "desligar":
            if estado not in VM_PARADA:
                if estado != "running":
                    raise ErroAgente(409, "O estado atual não permite desligamento via ACPI.")
                self.vboxmanage("controlvm", uuid, "acpipowerbutton")
                for _ in range(30):
                    time.sleep(1)
                    try:
                        if self.vm_do_agente(registro).get("VMState") in VM_PARADA:
                            break
                    except subprocess.CalledProcessError:
                        # durante o desligamento o VirtualBox pode recusar showvminfo por instantes
                        continue
                else:
                    raise ErroAgente(409, "Desligamento solicitado. Atualize o estado antes de tentar novamente.")
            return {"uuid": uuid, "estado": "poweroff"}
        if estado not in VM_PARADA:
            raise ErroAgente(409, "Desligue a instância antes de excluí-la.")
        pasta = (self.pasta_vms / nome).resolve()
        self.ejetar_isos(uuid, info)
        info = self.vm_do_agente(registro)
        controladores = [valor for chave, valor in info.items() if chave.startswith("storagecontrollername")]
        for chave, valor in info.items():
            if any(re.fullmatch(re.escape(nome) + r"-\d+-\d+", chave) for nome in controladores):
                if valor in {"none", "emptydrive"}:
                    continue
                if not Path(valor).resolve().is_relative_to(pasta):
                    raise ErroAgente(409, "A instância tem uma mídia fora de sua pasta exclusiva.")
        self.vboxmanage("unregistervm", uuid, "--delete", timeout=30)
        self.manifesto(nome).unlink()
        return {"uuid": uuid, "estado": "excluida"}

    def receber(self, dados):
        if not isinstance(dados, dict):
            raise ErroAgente(400, "Envie um objeto JSON.")
        acao, nome = dados.get("acao"), dados.get("nome")
        if not isinstance(acao, str) or acao not in {"criar", "status", "ligar", "desligar", "excluir"}:
            raise ErroAgente(400, "Ação inválida.")
        if not isinstance(nome, str) or not NOME_VM.fullmatch(nome):
            raise ErroAgente(400, "Nome de instância inválido.")
        if acao == "status":
            return self.operar(acao, nome, dados.get("uuid"))
        if not self.mutacao.acquire(blocking=False):
            raise ErroAgente(409, "O agente está executando outra alteração.")
        try:
            if acao == "criar":
                return self.criar(nome, dados.get("cpus"), dados.get("ramMb"))
            return self.operar(acao, nome, dados.get("uuid"))
        finally:
            self.mutacao.release()


def atender(agente, token, origem):
    class Handler(BaseHTTPRequestHandler):
        def setup(self):
            super().setup()
            self.connection.settimeout(6)

        def responder(self, status, dados):
            corpo = json.dumps(dados, ensure_ascii=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(corpo)))
            self.end_headers()
            self.wfile.write(corpo)

        def requisicao(self, operacao):
            recebido = self.headers.get("X-Vdi-Token", "").encode("utf-8")
            if self.client_address[0] != origem or not hmac.compare_digest(recebido, token):
                self.responder(403, {"mensagem": "Acesso recusado pelo agente."})
                return
            try:
                status, corpo = 200, operacao()
            except ErroAgente as erro:
                status, corpo = erro.status, {"mensagem": str(erro)}
            except (ValueError, TimeoutError):
                status, corpo = 400, {"mensagem": "Requisição inválida ou incompleta."}
            except (subprocess.SubprocessError, OSError):
                logging.exception("O VirtualBox não confirmou a operação")
                status, corpo = 503, {"mensagem": "O VirtualBox não confirmou a operação."}
            self.responder(status, corpo)

        def do_GET(self):
            self.requisicao(agente.inventario if self.path == "/inventario" else self.nao_encontrado)

        def do_POST(self):
            self.requisicao(self.operacao if self.path == "/" else self.nao_encontrado)

        def nao_encontrado(self):
            raise ErroAgente(404, "Rota inexistente.")

        def operacao(self):
            tamanho = int(self.headers.get("Content-Length", "0"))
            if not 0 < tamanho <= 4096:
                raise ErroAgente(400, "Corpo de requisição inválido.")
            return agente.receber(json.loads(self.rfile.read(tamanho)))

        def log_message(self, formato, *args):
            logging.info("%s %s", self.client_address[0], formato % args)

    return Handler


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--config", required=True, type=Path)
    caminho = parser.parse_args().config.resolve(strict=True)
    logging.basicConfig(filename=caminho.with_name("agente.log"), level=logging.INFO,
                        encoding="utf-8", format="%(asctime)s %(levelname)s %(message)s")
    config = json.loads(caminho.read_text(encoding="utf-8-sig"))
    if not re.fullmatch(r"[0-9a-f]{64}", config["token"]):
        raise ValueError("O token deve conter 32 bytes aleatórios em hexadecimal.")
    agente = AgenteVdi(config, caminho.parent / "instancias")
    handler = atender(agente, config["token"].encode("ascii"), config["origem"])
    with ThreadingHTTPServer((config["endereco"], config["porta"]), handler) as servidor:
        logging.info("Agente VDI ativo na interface configurada")
        servidor.serve_forever()


if __name__ == "__main__":
    main()
