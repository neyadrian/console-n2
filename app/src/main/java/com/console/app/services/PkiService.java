package com.console.app.services;

import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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

    // Mesmas propriedades do restante do projeto (debian.server.*); as antigas ssh.* ainda funcionam como reserva.
    // A senha não tem valor padrão no código: vem do application.properties (que não deve ir para o Git).
    @Value("${debian.server.ip:${ssh.host:192.168.100.10}}")
    private String debianHost;

    @Value("${debian.server.ssh.port:22}")
    private int debianPort;

    @Value("${debian.server.ssh.user:${ssh.user:vboxuser}}")
    private String debianUser;

    @Value("${debian.server.ssh.password:${ssh.password}}")
    private String debianPassword;

    @Autowired
    private AuditoriaService auditoriaService;

    private String execDebian(String cmd) throws Exception {
        return execDebian(cmd, TIMEOUT_PADRAO_MS);
    }

    /**
     * Executa um script como root no Debian. Lança exceção se o código de saída não for 0
     * (a mensagem é o stderr; nunca contém a senha) ou se estourar o tempo limite.
     */
    private String execDebian(String cmd, int timeoutMs) throws Exception {
        JSch jsch = new JSch();
        Session session = jsch.getSession(debianUser, debianHost, debianPort);
        session.setPassword(debianPassword);
        session.setConfig("StrictHostKeyChecking", "no");
        session.setConfig("PreferredAuthentications", "password");
        session.connect(5000);
        ChannelExec channel = null;
        try {
            channel = (ChannelExec) session.openChannel("exec");
            // A senha segue pela entrada padrão do sudo (-S), e não dentro da linha de comando.
            channel.setCommand("sudo -S -p '' bash -c " + quoteBash(cmd));
            InputStream in = channel.getInputStream();
            InputStream err = channel.getErrStream();
            OutputStream out = channel.getOutputStream();
            channel.connect(5000);
            out.write((debianPassword + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();

            ByteArrayOutputStream stdout = new ByteArrayOutputStream();
            ByteArrayOutputStream stderr = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            long deadline = System.currentTimeMillis() + timeoutMs;

            // Lê stdout e stderr juntos (ler um de cada vez pode travar) e só então consulta o código de saída.
            while (true) {
                drain(in, stdout, buf);
                drain(err, stderr, buf);
                if (channel.isClosed()) {
                    drain(in, stdout, buf);
                    drain(err, stderr, buf);
                    break;
                }
                if (System.currentTimeMillis() > deadline) {
                    throw new IOException("tempo esgotado aguardando o comando no Debian ("
                            + (timeoutMs / 1000) + " s)");
                }
                Thread.sleep(25);
            }

            String outStr = stdout.toString(StandardCharsets.UTF_8).trim();
            String errStr = stderr.toString(StandardCharsets.UTF_8).trim();
            int exit = channel.getExitStatus();
            if (exit != 0) {
                String detalhe = !errStr.isEmpty() ? errStr
                        : (!outStr.isEmpty() ? outStr : "código de saída " + exit);
                throw new RuntimeException(detalhe);
            }
            return outStr;
        } finally {
            if (channel != null) {
                channel.disconnect();
            }
            session.disconnect();
        }
    }

    private static void drain(InputStream is, ByteArrayOutputStream target, byte[] buf) throws IOException {
        while (is.available() > 0) {
            int n = is.read(buf, 0, buf.length);
            if (n < 0) {
                break;
            }
            target.write(buf, 0, n);
        }
    }

    private String quoteBash(String s) {
        return "'" + s.replace("'", "'\"'\"'") + "'";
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
                            "openssl ca -config /etc/pki/ca-n2/openssl.cnf -gencrl -out /etc/pki/ca-n2/crl/ca-n2.crl.pem",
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

    public String obterCertificadoRaizPem() throws Exception {
        return execDebian("cat /etc/pki/ca-n2/certs/ca-root.crt");
    }

    /**
     * Handshake TLS feito a partir do Debian. Antes, a linha "Verify return code: 0 (ok)" era escrita
     * pelo próprio comando sempre que o certificado era lido, mesmo sem a verificação ter passado.
     * Agora o resultado vem do próprio openssl s_client.
     */
    public String testarHandshakeTls(String alvo) {
        String hostAlvo = (alvo != null && alvo.matches("^[a-zA-Z0-9.-]+$")) ? alvo : "192.168.100.10";
        try {
            String script =
                    "H=" + hostAlvo + "; " +
                            "out=$(echo | openssl s_client -connect \"$H:443\" -CAfile /etc/pki/ca-n2/certs/ca-root.crt 2>&1); " +
                            "echo \"$out\" | openssl x509 -noout -subject -issuer -dates 2>/dev/null " +
                            "|| { echo \"Nenhum certificado recebido de $H:443\"; exit 3; }; " +
                            "echo \"$out\" | grep 'Verify return code' | tail -n 1";
            return execDebian(script);
        } catch (Exception e) {
            return "Falha no handshake TLS com " + hostAlvo + ":443 -> " + e.getMessage();
        }
    }
}