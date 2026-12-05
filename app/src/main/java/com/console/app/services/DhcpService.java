package com.console.app.services;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;

@Service
public class DhcpService {

    @Autowired
    private SshService sshService;

    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private AlteracaoRedeService alteracaoRede;

    @Value("${debian.server.ssh.password:123456}")
    private String sudoPass;

    private static final String KEA_CONF = "/etc/kea/kea-dhcp4.conf";
    private static final String KEA_LEASES = "/var/lib/kea/kea-leases4.csv";

    private static final Pattern MAC_PATTERN =
            Pattern.compile("^([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}$");

    private static final Pattern IP_SUBNET_PATTERN =
            Pattern.compile("^192\\.168\\.100\\.(?:[2-9]|[1-9][0-9]|1[0-9]{2}|2[0-4][0-9]|25[0-4])$");

    private static final Pattern HOSTNAME_PATTERN =
            Pattern.compile("^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,30}[a-zA-Z0-9])?$");

    public Map<String, Object> obterEstadoDhcp() {

        Map<String, Object> dados = new HashMap<>();

        String status = sshService.executeCommand(
                "systemctl is-active kea-dhcp4-server"
        ).trim();

        dados.put("status", status);
        dados.put("subrede", "192.168.100.0/24");
        dados.put("faixaDinamica", "192.168.100.100 - 192.168.100.150");
        dados.put("dnsAnunciado", "192.168.100.10 (empresa.test)");

        dados.put("concessoes", new ArrayList<>(lerConcessoes().values()));

        String pythonReservas = """
                import json

                cfg = json.load(open('%s'))
                reservas = cfg['Dhcp4']['subnet4'][0].get('reservations', [])

                for r in reservas:
                    print(
                        r.get('hw-address', '') + '|' +
                        r.get('ip-address', '') + '|' +
                        r.get('hostname', '')
                    )
                """.formatted(KEA_CONF);

        String resOut = executarPythonSudo(pythonReservas).trim();

        List<Map<String, String>> reservas = new ArrayList<>();

        if (!resOut.isEmpty()
                && !resOut.contains("Erro SSH")
                && !resOut.contains("Traceback")) {

            for (String linha : resOut.split("\\R")) {

                String[] p = linha.split("\\|", -1);

                if (p.length >= 2) {

                    Map<String, String> r = new HashMap<>();

                    r.put("mac", p[0].trim());
                    r.put("ip", p[1].trim());
                    r.put("hostname",
                            p.length >= 3 && !p[2].trim().isEmpty()
                                    ? p[2].trim()
                                    : "-");

                    reservas.add(r);
                }
            }
        }

        dados.put("reservas", reservas);

        return dados;
    }

    public String buscarIpVdi(String macVirtualBox) {
        if (!macVirtualBox.matches("[0-9a-fA-F]{12}")) {
            return null;
        }
        String mac = macVirtualBox.replaceAll("(..)(?!$)", "$1:");
        return lerConcessoes().values().stream()
                .filter(concessao -> "Ativa".equals(concessao.get("estado")))
                .filter(concessao -> mac.equalsIgnoreCase(concessao.get("mac")))
                .map(concessao -> concessao.get("ip"))
                .filter(ip -> IP_SUBNET_PATTERN.matcher(ip).matches())
                .findFirst()
                .orElse(null);
    }

    private Map<String, Map<String, String>> lerConcessoes() {
        Map<String, Map<String, String>> concessoes = new LinkedHashMap<>();
        String csvOut = executarScriptSudo("cat " + KEA_LEASES).trim();

        if (!csvOut.isEmpty() && !csvOut.contains("Erro SSH")) {

            String[] linhas = csvOut.split("\\R");

            for (int i = 1; i < linhas.length; i++) {

                String linha = linhas[i].trim();

                if (linha.isEmpty()) {
                    continue;
                }

                String[] cols = linha.split(",", -1);

                try {
                    if (cols.length >= 10) {

                        String ip = cols[0].trim();
                        if ("0".equals(cols[3].trim())) {
                            concessoes.remove(ip);
                            continue;
                        }
                        long expireEpoch = Long.parseLong(cols[4].trim());

                        boolean vigente = expireEpoch > Instant.now().getEpochSecond();

                        String validade = DateTimeFormatter
                                .ofPattern("dd/MM/yyyy HH:mm:ss")
                                .withZone(ZoneId.systemDefault())
                                .format(Instant.ofEpochSecond(expireEpoch));

                        Map<String, String> c = new HashMap<>();

                        c.put("ip", ip);
                        c.put("mac", cols[1].trim());
                        c.put("validade", validade);
                        c.put("hostname",
                                cols[8].trim().isEmpty()
                                        ? "-"
                                        : cols[8].trim());

                        String estado = "0".equals(cols[9].trim()) ? "Ativa" : "Inativa";
                        c.put("estado", vigente ? estado : "Expirada");

                        concessoes.put(ip, c);
                    }

                } catch (Exception e) {
                    // Ignora linhas inválidas do CSV
                }
            }
        }
        return concessoes;
    }

    public String adicionarReserva(String mac, String ip, String hostname) {

        String macLimpo = mac != null
                ? mac.trim().toLowerCase()
                : "";

        String ipLimpo = ip != null
                ? ip.trim()
                : "";

        String hostLimpo = hostname != null
                ? hostname.trim()
                : "";

        // Validar MAC
        if (!MAC_PATTERN.matcher(macLimpo).matches()) {

            auditoriaService.registrar(
                    "DHCP:kea",
                    "ADICIONAR_RESERVA",
                    "RECUSADO",
                    "MAC inválido: " + macLimpo
            );

            throw new IllegalArgumentException(
                    "Endereço MAC inválido. Use aa:bb:cc:dd:ee:ff."
            );
        }

        // Validar IP
        if (!IP_SUBNET_PATTERN.matcher(ipLimpo).matches()
                || "192.168.100.10".equals(ipLimpo)) {

            auditoriaService.registrar(
                    "DHCP:kea",
                    "ADICIONAR_RESERVA",
                    "RECUSADO",
                    "IP inválido ou reservado: " + ipLimpo
            );

            throw new IllegalArgumentException(
                    "IP inválido ou reservado à infraestrutura."
            );
        }

        // Validar hostname
        if (!HOSTNAME_PATTERN.matcher(hostLimpo).matches()) {

            throw new IllegalArgumentException(
                    "Hostname inválido. Use 2 a 32 caracteres, letras, números ou hífen."
            );
        }

        alteracaoRede.executar("DHCP:kea", "SALVAR_RESERVA",
                String.format("%s -> %s (%s)", macLimpo, ipLimpo, hostLimpo),
                "dhcp", "salvar", macLimpo, ipLimpo, hostLimpo);
        return "Reserva DHCP salva e configuração do Kea aplicada.";
    }

    public String removerReserva(String mac) {
        String macLimpo = mac.trim().toLowerCase(Locale.ROOT);
        if (!MAC_PATTERN.matcher(macLimpo).matches()) {
            auditoriaService.registrar("DHCP:kea", "REMOVER_RESERVA", "RECUSADO", "Endereço MAC inválido.");
            throw new IllegalArgumentException("Endereço MAC inválido.");
        }
        alteracaoRede.executar("DHCP:kea", "REMOVER_RESERVA", macLimpo, "dhcp", "remover", macLimpo);
        return "Reserva removida. Concessões vigentes mantêm a validade.";
    }

    public String restaurarBackupDhcp() {
        alteracaoRede.executar("DHCP:kea", "RESTAURAR_CONFIG", "Versão anterior do Kea restaurada.",
                "dhcp", "restaurar");
        return "Versão anterior do Kea restaurada e aplicada.";
    }

    private String executarPythonSudo(String pythonScript) {

        return executarScriptSudo(
                comandoPython(pythonScript) + "\necho OK"
        );
    }

    private String comandoPython(String pythonScript) {

        String base64 = Base64.getEncoder().encodeToString(
                pythonScript.getBytes(StandardCharsets.UTF_8)
        );

        return "python3 -c "
                + shellQuote(
                "import base64; exec(base64.b64decode('"
                        + base64
                        + "'))"
        );
    }

    private String executarScriptSudo(String script) {

        String base64 = Base64.getEncoder().encodeToString(
                script.getBytes(StandardCharsets.UTF_8)
        );

        String comando = "printf '%s\\n' "
                + shellQuote(sudoPass)
                + " | sudo -S bash -c "
                + shellQuote(
                "printf '%s' '"
                        + base64
                        + "' | base64 -d | bash"
        );

        return sshService.executeCommand(comando);
    }

    private String shellQuote(String texto) {

        if (texto == null) {
            return "''";
        }

        return "'" + texto.replace("'", "'\\''") + "'";
    }
}
