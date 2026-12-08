package com.console.app.services;

import com.jcraft.jsch.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Camada de comunicação com o Debian por SSH.
 *
 * - Autenticação por chave quando {@code debian.server.ssh.private-key} aponta para um arquivo; senão, por senha.
 * - Identidade do servidor verificada contra {@code debian.server.ssh.known-hosts}
 *   (StrictHostKeyChecking=yes). Sem o arquivo, a conexão é recusada, exceto se
 *   {@code debian.server.ssh.strict-host-key=false} for configurado explicitamente.
 * - Operações privilegiadas só pelo {@link #priv(int, String, String...)}: {@code sudo -n} de um programa fixo
 *   com lista permitida (n2-priv); a conta técnica não tem senha de sudo nem shell como root.
 * - Todo comando tem tempo limite e devolve código de saída, stdout e stderr.
 */
@Service
public class SshService {

    public record Resultado(int codigo, String saida, String erro, long duracaoMs) {
        public boolean ok() { return codigo == 0; }
        public String mensagem() { return !erro.isBlank() ? erro : (!saida.isBlank() ? saida : "código de saída " + codigo); }
    }

    public static final int TIMEOUT_PADRAO_MS = 15_000;
    private static final Pattern HOSTNAME = Pattern.compile("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$");

    /** Logs que podem ser consultados: id -> comando fixo (sem entrada do usuário além do número de linhas). */
    private static final Map<String, String> LOGS = Map.of(
            "geral", "journalctl -n %d --no-pager -o short-iso",
            "apache2", "tail -n %d /var/log/apache2/access.log /var/log/apache2/error.log",
            "vsftpd", "journalctl -u vsftpd -n %d --no-pager -o short-iso",
            "postfix", "journalctl -u postfix -n %d --no-pager -o short-iso",
            "dovecot", "journalctl -u dovecot -n %d --no-pager -o short-iso",
            "ssh", "journalctl -u ssh -n %d --no-pager -o short-iso",
            "bind9", "journalctl -u named -n %d --no-pager -o short-iso",
            "kea-dhcp4-server", "journalctl -u kea-dhcp4-server -n %d --no-pager -o short-iso",
            "console-agent", "journalctl -u console-agent -n %d --no-pager -o short-iso",
            "pki", "tail -n %d /var/log/apache2/error.log"
    );
    public static final List<String> LOGS_PERMITIDOS = List.of(
            "geral", "apache2", "vsftpd", "postfix", "dovecot", "ssh", "bind9", "kea-dhcp4-server", "console-agent", "pki");

    @Value("${debian.server.ip:192.168.100.10}")
    private String host;
    @Value("${debian.server.ssh.port:22}")
    private int port;
    @Value("${debian.server.ssh.user:console-exec}")
    private String user;
    @Value("${debian.server.ssh.password:}")
    private String password;
    @Value("${debian.server.ssh.private-key:}")
    private String privateKey;
    @Value("${debian.server.ssh.known-hosts:}")
    private String knownHosts;
    @Value("${debian.server.ssh.strict-host-key:true}")
    private boolean strictHostKey;

    private volatile String originalHostname = null;

    // ------------------------------------------------------------------ execução

    public Resultado executar(String comando) {
        return executar(comando, null, TIMEOUT_PADRAO_MS);
    }

    /** Programa privilegiado no Debian: a única coisa que a conta técnica pode executar como root (sudoers). */
    public static final String N2_PRIV = "/usr/local/lib/console-n2/n2-priv";
    private static final Pattern OPERACAO = Pattern.compile("^[a-z][a-z0-9-]{1,30}$");

    /**
     * Executa uma operação fixa do n2-priv como root (§7.1: sem sudo irrestrito).
     * O painel não envia scripts: envia o nome da operação e argumentos, que o n2-priv valida de novo.
     * {@code sudo -n} nunca pede senha; sem a regra do sudoers, a operação falha.
     */
    public Resultado priv(int timeoutMs, String operacao, String... argumentos) {
        if (!OPERACAO.matcher(operacao).matches()) throw new IllegalArgumentException("operação inválida");
        StringBuilder cmd = new StringBuilder("sudo -n ").append(N2_PRIV).append(' ').append(operacao);
        for (String a : argumentos) cmd.append(' ').append(aspas(a));
        return executar(cmd.toString(), null, timeoutMs);
    }

    public Resultado priv(String operacao, String... argumentos) {
        return priv(TIMEOUT_PADRAO_MS, operacao, argumentos);
    }

    /** Executa e lança exceção com a mensagem de erro se o código de saída não for 0. */
    public String privOuFalha(int timeoutMs, String operacao, String... argumentos) {
        Resultado r = priv(timeoutMs, operacao, argumentos);
        if (!r.ok()) throw new IllegalStateException(r.mensagem());
        return r.saida();
    }

    public Resultado executar(String comando, String entrada, int timeoutMs) {
        long inicio = System.currentTimeMillis();
        Session session = null;
        ChannelExec channel = null;
        try {
            session = abrirSessao();
            channel = (ChannelExec) session.openChannel("exec");
            channel.setCommand(comando);
            InputStream in = channel.getInputStream();
            InputStream err = channel.getErrStream();
            OutputStream out = channel.getOutputStream();
            channel.connect(5000);
            if (entrada != null) {
                out.write(entrada.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
            out.close();

            ByteArrayOutputStream stdout = new ByteArrayOutputStream();
            ByteArrayOutputStream stderr = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            long limite = inicio + timeoutMs;
            while (true) {
                drenar(in, stdout, buf);
                drenar(err, stderr, buf);
                if (channel.isClosed()) {
                    drenar(in, stdout, buf);
                    drenar(err, stderr, buf);
                    break;
                }
                if (System.currentTimeMillis() > limite) {
                    // O comando pode ter sido executado: quem chama deve tratar como resultado desconhecido.
                    return new Resultado(-2, stdout.toString(StandardCharsets.UTF_8).trim(),
                            "tempo esgotado após " + timeoutMs / 1000 + " s (resultado desconhecido)",
                            System.currentTimeMillis() - inicio);
                }
                Thread.sleep(20);
            }
            return new Resultado(channel.getExitStatus(),
                    stdout.toString(StandardCharsets.UTF_8).trim(),
                    stderr.toString(StandardCharsets.UTF_8).trim(),
                    System.currentTimeMillis() - inicio);
        } catch (Exception e) {
            return new Resultado(-1, "", "Erro SSH: " + e.getMessage(), System.currentTimeMillis() - inicio);
        } finally {
            if (channel != null) channel.disconnect();
            if (session != null) session.disconnect();
        }
    }

    /** Compatibilidade: devolve stdout, ou "Erro SSH: ..." se a conexão falhar. */
    public String executeCommand(String command) {
        Resultado r = executar(command);
        if (r.codigo() == -1) return r.erro();
        return r.saida();
    }

    private Session abrirSessao() throws JSchException {
        JSch jsch = new JSch();
        if (!privateKey.isBlank() && Files.isReadable(Path.of(privateKey))) {
            jsch.addIdentity(privateKey);
        }
        if (!knownHosts.isBlank() && Files.isReadable(Path.of(knownHosts))) {
            jsch.setKnownHosts(knownHosts);
        } else if (strictHostKey) {
            throw new JSchException("arquivo known_hosts ausente (" + knownHosts + "): identidade do servidor não pode ser verificada");
        }
        Session session = jsch.getSession(user, host, port);
        if (!password.isBlank()) session.setPassword(password);
        session.setConfig("StrictHostKeyChecking", strictHostKey ? "yes" : "no");
        session.setConfig("PreferredAuthentications", "publickey,password");
        session.connect(5000);
        return session;
    }

    /** Teste de conexão do módulo SSH: método de autenticação e chave do servidor verificada. */
    public Map<String, String> testarConexao() {
        long inicio = System.currentTimeMillis();
        Session session = null;
        try {
            session = abrirSessao();
            HostKey hk = session.getHostKey();
            String metodo = (!privateKey.isBlank() && Files.isReadable(Path.of(privateKey))) ? "chave pública (" + Path.of(privateKey).getFileName() + ")" : "senha";
            ChannelExec ch = (ChannelExec) session.openChannel("exec");
            ch.setCommand("hostname; whoami");
            InputStream in = ch.getInputStream();
            ch.connect(5000);
            String saida = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
            ch.disconnect();
            return Map.of(
                    "ok", "true",
                    "metodo", metodo,
                    "hostKey", hk.getType() + " " + hk.getFingerPrint(new JSch()),
                    "verificacao", strictHostKey ? "conferida com " + knownHosts : "DESLIGADA",
                    "remoto", saida.replace("\n", " / "),
                    "duracaoMs", String.valueOf(System.currentTimeMillis() - inicio));
        } catch (Exception e) {
            return Map.of("ok", "false", "erro", e.getMessage());
        } finally {
            if (session != null) session.disconnect();
        }
    }

    // ------------------------------------------------------------------ operações predefinidas

    public String getCurrentHostname() {
        return executeCommand("hostname").trim();
    }

    public String getOriginalHostname() {
        if (originalHostname == null) {
            originalHostname = getCurrentHostname();
        }
        return originalHostname;
    }

    public String setHostname(String newHostname) {
        if (newHostname == null || !HOSTNAME.matcher(newHostname).matches()) {
            return "Erro: hostname inválido.";
        }
        getOriginalHostname();
        Resultado r = priv("hostname-definir", newHostname);
        return r.ok() ? "Hostname alterado para: " + newHostname : "Erro: " + r.mensagem();
    }

    public String restoreOriginalHostname() {
        String orig = getOriginalHostname();
        Resultado r = priv("hostname-definir", orig);
        return r.ok() ? "Hostname restaurado para: " + orig : "Erro: " + r.mensagem();
    }

    /**
     * Logs por id da lista permitida. A conta técnica está nos grupos adm e systemd-journal,
     * então a leitura não usa sudo.
     */
    public Resultado obterLogs(String servico, int linhas) {
        String id = LOGS.containsKey(servico) ? servico : "geral";
        int qtd = Math.min(Math.max(linhas, 10), 2000);
        return executar("export LC_ALL=C.UTF-8; " + String.format(LOGS.get(id), qtd), null, TIMEOUT_PADRAO_MS);
    }

    // ------------------------------------------------------------------ utilitários

    private static void drenar(InputStream is, ByteArrayOutputStream destino, byte[] buf) throws IOException {
        while (is.available() > 0) {
            int n = is.read(buf, 0, buf.length);
            if (n < 0) break;
            destino.write(buf, 0, n);
        }
    }

    public static String aspas(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    public String getHost() { return host; }
    public String getUser() { return user; }

    public String uploadSftp(String remoteDir, String filename, InputStream inputStream) { return null; }
    public List<String> listSftp(String remoteDir) { return List.of(); }
}
