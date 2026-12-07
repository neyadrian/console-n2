package com.console.app.services;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PkiService {

    private static final int TIMEOUT_PADRAO_MS = 15_000;
    private static final int TIMEOUT_EMISSAO_MS = 60_000;
    /** Publica a CA e a CRL no Apache (http://site.empresa.test/pki/) para os clientes. */
    private static final String PUBLICAR_CA = "mkdir -p /var/www/html/pki && cp /etc/pki/ca-n2/certs/ca-root.crt /var/www/html/pki/ca-root.crt && cp /etc/pki/ca-n2/crl/ca-n2.crl.pem /var/www/html/pki/ca-n2.crl && chmod 644 /var/www/html/pki/*";

    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private SshService sshService;

    private String execDebian(String cmd) {
        return execDebian(cmd, TIMEOUT_PADRAO_MS);
    }

    /** Executa como root no Debian pela camada SSH central; lança exceção se o código de saída não for 0. */
    private String execDebian(String cmd, int timeoutMs) {
        return sshService.sudoOuFalha(cmd, timeoutMs);
    }

    public Map<String, Object> obterEstadoPki() {
        Map<String, Object> dados = new HashMap<>();
        try {
            String infoCa = execDebian("openssl x509 -in /etc/pki/ca-n2/certs/ca-root.crt -noout -subject -dates -fingerprint -sha256");
            dados.put("caAtiva", true);
            dados.put("infoCa", infoCa);

            String indexRaw = execDebian("cat /etc/pki/ca-n2/index.txt 2>/dev/null || true");
            List<Map<String, String>> lista = new ArrayList<>();
            for (String linha : indexRaw.split("\\R")) {
                if (linha.isBlank()) continue;
                String[] cols = linha.split("\\t");
                if (cols.length >= 6) {
                    Map<String, String> item = new HashMap<>();
                    item.put("status", statusDoIndice(cols[0]));
                    item.put("expira", cols[1]);
                    item.put("serial", cols[3]);
                    item.put("subject", cols[5]);
                    lista.add(item);
                }
            }
            Collections.reverse(lista);
            dados.put("certificados", lista);

            String httpsStatus = execDebian("ss -tlnp | grep ':443 ' >/dev/null && echo 'ATIVO (443)' || echo 'INATIVO'");
            dados.put("httpsApache", httpsStatus);
        } catch (Exception e) {
            dados.put("caAtiva", false);
            dados.put("erro", e.getMessage());
            dados.put("certificados", Collections.emptyList());
            dados.put("httpsApache", "DESCONHECIDO");
        }
        return dados;
    }

    /** index.txt do OpenSSL: V = válido, R = revogado, E = expirado (antes, "E" aparecia como revogado). */
    private String statusDoIndice(String codigo) {
        if ("V".equals(codigo)) return "VALIDO";
        if ("R".equals(codigo)) return "REVOGADO";
        if ("E".equals(codigo)) return "EXPIRADO";
        return codigo;
    }

    /**
     * Cria a CA raiz em /etc/pki/ca-n2 (somente se ainda não existir). Idempotente:
     * repetir a operação não substitui a chave nem os certificados já emitidos.
     */
    public String inicializarCa() {
        String script = String.join("\n",
                "set -e",
                "D=/etc/pki/ca-n2",
                "if [ -f $D/certs/ca-root.crt ]; then echo EXISTENTE; exit 0; fi",
                "mkdir -p $D/certs $D/private $D/newcerts $D/crl",
                "chmod 700 $D/private",
                "touch $D/index.txt; echo 1000 > $D/serial; echo 1000 > $D/crlnumber",
                "cat > $D/openssl.cnf <<'CNF'",
                "[ ca ]",
                "default_ca = CA_N2",
                "[ CA_N2 ]",
                "dir = /etc/pki/ca-n2",
                "certs = $dir/certs",
                "crl_dir = $dir/crl",
                "new_certs_dir = $dir/newcerts",
                "database = $dir/index.txt",
                "serial = $dir/serial",
                "crlnumber = $dir/crlnumber",
                "certificate = $dir/certs/ca-root.crt",
                "private_key = $dir/private/ca-root.key",
                "crl = $dir/crl/ca-n2.crl.pem",
                "default_md = sha256",
                "default_days = 365",
                "default_crl_days = 30",
                "policy = policy_any",
                "copy_extensions = copy",
                "x509_extensions = server_cert",
                "unique_subject = no",
                "[ policy_any ]",
                "countryName = optional",
                "stateOrProvinceName = optional",
                "organizationName = optional",
                "commonName = supplied",
                "[ server_cert ]",
                "basicConstraints = CA:FALSE",
                "keyUsage = critical, digitalSignature, keyEncipherment",
                "extendedKeyUsage = serverAuth",
                "subjectKeyIdentifier = hash",
                "authorityKeyIdentifier = keyid,issuer",
                "[ v3_ca ]",
                "basicConstraints = critical, CA:TRUE",
                "keyUsage = critical, keyCertSign, cRLSign",
                "subjectKeyIdentifier = hash",
                "authorityKeyIdentifier = keyid:always,issuer",
                "[ req ]",
                "distinguished_name = req_dn",
                "[ req_dn ]",
                "CNF",
                "openssl genrsa -out $D/private/ca-root.key 4096 2>/dev/null",
                "chmod 600 $D/private/ca-root.key",
                "openssl req -x509 -new -key $D/private/ca-root.key -sha256 -days 3650 "
                        + "-subj '/C=BR/ST=CE/O=ConsoleN2/CN=CA Interna empresa.test' "
                        + "-config $D/openssl.cnf -extensions v3_ca -out $D/certs/ca-root.crt",
                "openssl ca -config $D/openssl.cnf -gencrl -out $D/crl/ca-n2.crl.pem 2>/dev/null",
                PUBLICAR_CA,
                "echo CRIADA");
        try {
            String r = execDebian(script, TIMEOUT_EMISSAO_MS);
            boolean criada = r.contains("CRIADA");
            auditoriaService.registrar("PKI:CA-RAIZ", "INICIALIZAR_CA", "SUCESSO", criada ? "CA criada" : "CA já existia");
            return criada ? "CA raiz criada em /etc/pki/ca-n2 (validade de 10 anos)." : "A CA já existia; nada foi alterado.";
        } catch (Exception e) {
            auditoriaService.registrar("PKI:CA-RAIZ", "INICIALIZAR_CA", "FALHA", e.getMessage());
            throw new RuntimeException("Falha ao criar a CA: " + e.getMessage());
        }
    }

    public String emitirCertificado(String cn, String sanDns, String sanIp, int dias, boolean instalarApache) {
        if (cn == null || !cn.matches("^[a-zA-Z0-9.-]{3,64}$")) {
            throw new IllegalArgumentException("Common Name (CN) inválido.");
        }
        int validade = Math.min(Math.max(dias, 30), 825);
        String altNames = "DNS:" + cn;
        if (sanDns != null && !sanDns.isBlank() && sanDns.trim().matches("^[a-zA-Z0-9.-]+$")) {
            altNames += ",DNS:" + sanDns.trim();
        }
        if (sanIp != null && !sanIp.isBlank() && sanIp.trim().matches("^\\d+\\.\\d+\\.\\d+\\.\\d+$")) {
            altNames += ",IP:" + sanIp.trim();
        }

        try {
            String script = String.format(
                    "openssl genrsa -out /etc/pki/ca-n2/private/%1$s.key 2048 && " +
                            "chmod 600 /etc/pki/ca-n2/private/%1$s.key && " +
                            "openssl req -new -key /etc/pki/ca-n2/private/%1$s.key -subj '/C=BR/ST=CE/O=ConsoleN2/CN=%1$s' " +
                            "-addext 'subjectAltName=%2$s' -out /etc/pki/ca-n2/certs/%1$s.csr && " +
                            "openssl ca -batch -config /etc/pki/ca-n2/openssl.cnf -days %3$d -notext -md sha256 " +
                            "-in /etc/pki/ca-n2/certs/%1$s.csr -out /etc/pki/ca-n2/certs/%1$s.crt",
                    cn, altNames, validade
            );
            execDebian(script, TIMEOUT_EMISSAO_MS);

            if (instalarApache) {
                // a2enmod ssl: sem o módulo, o Apache recusa "SSLEngine"; configtest mostra o erro real, se houver.
                String vhost = String.format(
                        "cat > /etc/apache2/sites-available/console-n2-ssl.conf <<'VHOST'\n" +
                                "<VirtualHost *:443>\n" +
                                "    ServerName %1$s\n" +
                                "    DocumentRoot /var/www/html\n" +
                                "    SSLEngine on\n" +
                                "    SSLCertificateFile /etc/pki/ca-n2/certs/%1$s.crt\n" +
                                "    SSLCertificateKeyFile /etc/pki/ca-n2/private/%1$s.key\n" +
                                "    SSLCACertificateFile /etc/pki/ca-n2/certs/ca-root.crt\n" +
                                "</VirtualHost>\n" +
                                "VHOST\n" +
                                "a2enmod ssl >/dev/null && a2ensite console-n2-ssl.conf >/dev/null && " +
                                "apache2ctl configtest && systemctl restart apache2",
                        cn
                );
                execDebian(vhost, TIMEOUT_EMISSAO_MS);
            }

            auditoriaService.registrar("PKI:" + cn, "EMITIR_CERTIFICADO", "SUCESSO", "SAN=" + altNames + " | Apache=" + instalarApache);
            return "Certificado X.509 emitido com sucesso para " + cn + (instalarApache ? " e ativado no Apache HTTPS (443)." : ".");
        } catch (Exception e) {
            auditoriaService.registrar("PKI:" + cn, "EMITIR_CERTIFICADO", "FALHA", e.getMessage());
            throw new RuntimeException("Falha ao emitir certificado: " + e.getMessage());
        }
    }

    public String revogarCertificado(String serial) {
        if (serial == null || !serial.matches("^[0-9A-Fa-f]{2,16}$")) {
            throw new IllegalArgumentException("Número serial inválido.");
        }
        try {
            String cmd = String.format(
                    "openssl ca -batch -config /etc/pki/ca-n2/openssl.cnf -revoke /etc/pki/ca-n2/newcerts/%1$s.pem && " +
                            "openssl ca -config /etc/pki/ca-n2/openssl.cnf -gencrl -out /etc/pki/ca-n2/crl/ca-n2.crl.pem && " + PUBLICAR_CA,
                    serial.toUpperCase()
            );
            execDebian(cmd, TIMEOUT_EMISSAO_MS);
            auditoriaService.registrar("PKI:SERIAL-" + serial, "REVOGAR_CERTIFICADO", "SUCESSO", "CRL atualizada");
            return "Certificado serial " + serial + " revogado e CRL atualizada com sucesso.";
        } catch (Exception e) {
            auditoriaService.registrar("PKI:SERIAL-" + serial, "REVOGAR_CERTIFICADO", "FALHA", e.getMessage());
            throw new RuntimeException("Falha ao revogar certificado: " + e.getMessage());
        }
    }

    /**
     * Renovação: novo certificado (novo serial e nova validade) a partir do mesmo CSR e da mesma chave,
     * seguida da revogação do anterior com motivo "superseded". Se o Apache usa esse certificado,
     * a configuração é testada e o serviço recarregado; os clientes passam a receber o novo serial.
     */
    public String renovarCertificado(String serial) {
        if (serial == null || !serial.matches("^[0-9A-Fa-f]{2,16}$")) {
            throw new IllegalArgumentException("Número serial inválido.");
        }
        String s = serial.toUpperCase();
        String script = "set -e; D=/etc/pki/ca-n2; S=" + s + "; "
                + "awk -F'\t' -v s=\"$S\" '$4==s && $1==\"V\"{f=1} END{exit !f}' $D/index.txt "
                + "|| { echo \"o certificado $S não está válido\"; exit 2; }; "
                + "CN=$(openssl x509 -in $D/newcerts/$S.pem -noout -subject -nameopt multiline | sed -n 's/^ *commonName *= //p'); "
                + "echo \"$CN\" | grep -qE '^[a-zA-Z0-9.-]{3,64}$' || { echo 'CN inválido'; exit 2; }; "
                + "[ -f $D/certs/$CN.csr ] || { echo \"CSR de $CN não encontrado\"; exit 2; }; "
                + "openssl ca -batch -config $D/openssl.cnf -days 365 -notext -md sha256 -in $D/certs/$CN.csr -out $D/certs/$CN.crt.novo 2>/dev/null; "
                + "NOVO=$(openssl x509 -in $D/certs/$CN.crt.novo -noout -serial | cut -d= -f2); "
                + "mv $D/certs/$CN.crt.novo $D/certs/$CN.crt; "
                + "openssl ca -batch -config $D/openssl.cnf -revoke $D/newcerts/$S.pem -crl_reason superseded 2>/dev/null; "
                + "openssl ca -config $D/openssl.cnf -gencrl -out $D/crl/ca-n2.crl.pem 2>/dev/null; " + PUBLICAR_CA + "; "
                + "AP=nao; if grep -qs \"certs/$CN.crt\" /etc/apache2/sites-enabled/*.conf; then "
                + "apache2ctl configtest 2>/dev/null && systemctl reload apache2 && AP=recarregado; fi; "
                + "echo \"CN=$CN NOVO=$NOVO APACHE=$AP\"";
        try {
            String saida = execDebian(script, TIMEOUT_EMISSAO_MS).strip();
            String linha = saida.lines().reduce((a, b) -> b).orElse("");
            auditoriaService.registrar("PKI:SERIAL-" + s, "RENOVAR_CERTIFICADO", "SUCESSO", linha);
            String cn = linha.replaceAll(".*CN=(\\S+).*", "$1");
            String novoSerial = linha.replaceAll(".*NOVO=(\\S+).*", "$1");
            boolean apache = linha.contains("APACHE=recarregado");
            return "Certificado de " + cn + " renovado: serial " + novoSerial + " emitido e " + s
                    + " revogado (substituído)" + (apache ? "; Apache recarregado com o novo certificado." : ".");
        } catch (Exception e) {
            auditoriaService.registrar("PKI:SERIAL-" + s, "RENOVAR_CERTIFICADO", "FALHA", e.getMessage());
            throw new RuntimeException("Falha ao renovar certificado: " + e.getMessage());
        }
    }

    public String obterCertificadoRaizPem() throws Exception {
        return execDebian("cat /etc/pki/ca-n2/certs/ca-root.crt");
    }

    /**
     * Handshake TLS feito a partir do Debian. Antes, a linha "Verify return code: 0 (ok)" era escrita
     * pelo próprio comando sempre que o certificado era lido, mesmo sem a verificação ter passado.
     * Agora o resultado vem do próprio openssl s_client.
     */
    public String testarHandshakeTls(String alvo) {
        return testarHandshakeTls(alvo, 443);
    }

    /** Portas aceitas: 443 (Apache) e 8443 (o próprio painel). */
    public String testarHandshakeTls(String alvo, int porta) {
        String hostAlvo = (alvo != null && alvo.matches("^[a-zA-Z0-9.-]+$")) ? alvo : "192.168.100.10";
        int p = (porta == 8443) ? 8443 : 443;
        try {
            String script =
                    "H=" + hostAlvo + "; P=" + p + "; IP=$H; " +
                            // Nomes são resolvidos pelo BIND interno, não pelo resolvedor da NAT do Debian.
                            "if ! echo \"$H\" | grep -qE '^[0-9.]+$'; then " +
                            "IP=$(dig +short @127.0.0.1 \"$H\" A | grep -E '^[0-9.]+$' | tail -n 1); " +
                            "[ -n \"$IP\" ] || { echo \"$H não existe no DNS interno\"; exit 3; }; " +
                            "echo \"$H -> $IP (DNS interno)\"; fi; " +
                            "VH=''; [ \"$IP\" != \"$H\" ] && VH=\"-verify_hostname $H\"; " +
                            // Confere cadeia, nome do host e a CRL publicada pela própria CA.
                            "out=$(echo | openssl s_client -connect \"$IP:$P\" -servername \"$H\" $VH " +
                            "-CAfile /etc/pki/ca-n2/certs/ca-root.crt -crl_check -CRL /etc/pki/ca-n2/crl/ca-n2.crl.pem 2>&1); " +
                            "echo \"$out\" | openssl x509 -noout -subject -issuer -dates 2>/dev/null " +
                            "|| { echo \"Nenhum certificado recebido de $H:$P\"; exit 3; }; " +
                            "echo \"$out\" | grep 'Verify return code' | tail -n 1";
            return execDebian(script);
        } catch (Exception e) {
            return "Falha no handshake TLS com " + hostAlvo + ":" + p + " -> " + e.getMessage();
        }
    }
}