package com.console.app.services;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

@Service
public class DnsService {

    @Autowired
    private SshService sshService;

    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private AlteracaoRedeService alteracaoRede;

    private static final String ZONE_FILE = "/etc/bind/db.empresa.test";
    private static final String ZONE_NAME = "empresa.test";

    private static final Pattern HOST_PATTERN =
            Pattern.compile("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$");

    private static final Pattern IPV4_PATTERN =
            Pattern.compile("^192\\.168\\.100\\.(?:[1-9]|[1-9][0-9]|1[0-9]{2}|2[0-4][0-9]|25[0-4])$");

    private static final Pattern FQDN_PATTERN =
            Pattern.compile("^(?=.{1,253}$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+$");

    private static final Set<String> TIPOS_PERMITIDOS =
            Set.of("A", "CNAME", "TXT");

    private static final Set<String> REGISTROS_PROTEGIDOS =
            Set.of("@", "ns1", "mail", "site", "console");

    private static final Set<String> TIPOS_CONSULTA = Set.of("A", "CNAME", "TXT", "SOA", "NS", "MX", "PTR");

    public Map<String, Object> obterEstadoZona() {

        Map<String, Object> dados = new HashMap<>();

        String status = sshService
                .executeCommand("systemctl is-active bind9")
                .trim();

        String conteudo = sshService
                .executeCommand("cat " + ZONE_FILE);

        List<Map<String, String>> registros = new ArrayList<>();

        String serial = "Desconhecido";

        for (String linha : conteudo.split("\\R")) {

            String l = linha.trim();

            if (l.contains("; Serial")) {
                serial = l.split(";")[0].trim();
            }

            if (l.isEmpty()
                    || l.startsWith(";")
                    || l.startsWith("$")
                    || l.contains("SOA")
                    || l.startsWith(")")) {
                continue;
            }

            String[] partes = l.split("\\s+", 4);

            if (partes.length >= 4 && "IN".equals(partes[1])) {

                Map<String, String> reg = new HashMap<>();

                reg.put("nome", partes[0]);
                reg.put("tipo", partes[2]);
                reg.put("valor", partes[3]);
                reg.put("protegido", String.valueOf(REGISTROS_PROTEGIDOS.contains(partes[0].toLowerCase(Locale.ROOT))));

                registros.add(reg);
            }
        }

        dados.put("status", status);
        dados.put("zona", ZONE_NAME);
        dados.put("porta", "53 (UDP/TCP)");
        dados.put("serial", serial);
        dados.put("registros", registros);

        return dados;
    }

    public String salvarRegistro(String nome, String tipo, String valor) {

        String nomeLimpo = (nome != null)
                ? nome.trim().toLowerCase()
                : "";

        String tipoLimpo = (tipo != null)
                ? tipo.trim().toUpperCase()
                : "";

        String valorLimpo = (valor != null)
                ? valor.trim()
                : "";

        if (!HOST_PATTERN.matcher(nomeLimpo).matches()) {

            auditoriaService.registrar(
                    "DNS:" + ZONE_NAME,
                    "SALVAR_REGISTRO",
                    "RECUSADO",
                    "Nome inválido: " + nomeLimpo
            );

            throw new IllegalArgumentException(
                    "Nome de host inválido. Use letras minúsculas, números e hífen."
            );
        }

        if (!TIPOS_PERMITIDOS.contains(tipoLimpo)) {

            auditoriaService.registrar(
                    "DNS:" + ZONE_NAME,
                    "SALVAR_REGISTRO",
                    "RECUSADO",
                    "Tipo inválido: " + tipoLimpo
            );

            throw new IllegalArgumentException(
                    "Tipo de registro não autorizado. Permitidos: A, CNAME, TXT."
            );
        }

        if ("A".equals(tipoLimpo)
                && !IPV4_PATTERN.matcher(valorLimpo).matches()) {

            auditoriaService.registrar(
                    "DNS:" + ZONE_NAME,
                    "SALVAR_REGISTRO",
                    "RECUSADO",
                    "IP fora da sub-rede: " + valorLimpo
            );

            throw new IllegalArgumentException(
                    "Informe um IPv4 da rede 192.168.100.1 até 192.168.100.254."
            );
        }

        if ("CNAME".equals(tipoLimpo)
                && !FQDN_PATTERN.matcher(valorLimpo).matches()) {

            throw new IllegalArgumentException(
                    "Informe um FQDN válido terminado em ponto. Ex: site.empresa.test."
            );
        }

        if ("TXT".equals(tipoLimpo)) {

            if (valorLimpo.isEmpty()
                    || valorLimpo.length() > 255
                    || valorLimpo.contains("\n")
                    || valorLimpo.contains("\r")) {

                throw new IllegalArgumentException(
                        "Registro TXT inválido. O texto deve ter entre 1 e 255 caracteres."
                );
            }

            valorLimpo = valorLimpo
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"");

            valorLimpo = "\"" + valorLimpo + "\"";
        }

        if (REGISTROS_PROTEGIDOS.contains(nomeLimpo)) {

            auditoriaService.registrar(
                    "DNS:" + ZONE_NAME,
                    "SALVAR_REGISTRO",
                    "RECUSADO",
                    "Tentativa de alterar registro protegido: " + nomeLimpo
            );

            throw new IllegalArgumentException(
                    "O registro '" + nomeLimpo + "' é protegido pela infraestrutura."
            );
        }

        alteracaoRede.executar("DNS:" + ZONE_NAME, "SALVAR_REGISTRO",
                nomeLimpo + " " + tipoLimpo + " -> " + valorLimpo,
                "dns", "salvar", nomeLimpo, tipoLimpo, valorLimpo);
        return "Registro DNS " + nomeLimpo + "." + ZONE_NAME + " aplicado e zona confirmada.";
    }

    public String removerRegistro(String nome, String tipo) {
        String nomeLimpo = nome.trim().toLowerCase(Locale.ROOT);
        String tipoLimpo = tipo.trim().toUpperCase(Locale.ROOT);
        if (!HOST_PATTERN.matcher(nomeLimpo).matches() || REGISTROS_PROTEGIDOS.contains(nomeLimpo)
                || (!tipoLimpo.isEmpty() && !TIPOS_PERMITIDOS.contains(tipoLimpo))) {
            auditoriaService.registrar("DNS:" + ZONE_NAME, "REMOVER_REGISTRO", "RECUSADO", "Registro inválido ou protegido.");
            throw new IllegalArgumentException("Registro inválido ou protegido contra exclusão.");
        }
        alteracaoRede.executar("DNS:" + ZONE_NAME, "REMOVER_REGISTRO", nomeLimpo + " " + tipoLimpo,
                "dns", "remover", nomeLimpo, tipoLimpo);
        return "Registro DNS " + nomeLimpo + " removido e zona confirmada.";
    }

    public String restaurarBackupZona() {
        alteracaoRede.executar("DNS:" + ZONE_NAME, "RESTAURAR_ZONA", "Versão anterior da zona restaurada.",
                "dns", "restaurar");
        return "Versão anterior da zona DNS restaurada e confirmada.";
    }

    public String testarConsultaDig(String fqdn, String tipo) {

        String hostConsulta = fqdn == null ? "" : fqdn.trim();
        if (!hostConsulta.endsWith(".")) {
            hostConsulta += ".";
        }
        if (!FQDN_PATTERN.matcher(hostConsulta).matches()) {
            return "Informe um nome completo, como site.empresa.test.";
        }

        String tipoConsulta = (tipo != null
                && TIPOS_CONSULTA.contains(tipo.toUpperCase(Locale.ROOT)))
                ? tipo.toUpperCase(Locale.ROOT)
                : "A";

        return sshService.executeCommand(
                "dig @192.168.100.10 "
                        + hostConsulta
                        + " "
                        + tipoConsulta
                        + " +noall +answer +comments"
        );
    }

}
