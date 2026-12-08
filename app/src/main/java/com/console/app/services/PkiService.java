package com.console.app.services;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PkiService {

    private static final int TIMEOUT_PADRAO_MS = 15_000;
    private static final int TIMEOUT_EMISSAO_MS = 60_000;
    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private SshService sshService;

    /** Operação fixa do n2-priv como root; lança exceção se o código de saída não for 0. */
    private String priv(int timeoutMs, String operacao, String... argumentos) {
        return sshService.privOuFalha(timeoutMs, operacao, argumentos);
    }

    public Map<String, Object> obterEstadoPki() {
        Map<String, Object> dados = new HashMap<>();
        try {
            String infoCa = priv(TIMEOUT_PADRAO_MS, "pki-ca-info");
            dados.put("caAtiva", true);
            dados.put("infoCa", infoCa);

            String indexRaw = priv(TIMEOUT_PADRAO_MS, "pki-indice");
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

            String httpsStatus = priv(TIMEOUT_PADRAO_MS, "pki-https").trim();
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
        try {
            String r = priv(TIMEOUT_EMISSAO_MS, "pki-inicializar");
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
            // Chave, CSR, assinatura e (opcional) vhost HTTPS do Apache são feitos pelo n2-priv.
            String dnsExtra = sanDns != null && sanDns.trim().matches("^[a-zA-Z0-9.-]+$") ? sanDns.trim() : "-";
            String ipExtra = sanIp != null && sanIp.trim().matches("^\\d+\\.\\d+\\.\\d+\\.\\d+$") ? sanIp.trim() : "-";
            priv(TIMEOUT_EMISSAO_MS, "pki-emitir", cn, dnsExtra, ipExtra, String.valueOf(validade), instalarApache ? "1" : "0");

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
            priv(TIMEOUT_EMISSAO_MS, "pki-revogar", serial.toUpperCase());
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
        try {
            String saida = priv(TIMEOUT_EMISSAO_MS, "pki-renovar", s).strip();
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
        return priv(TIMEOUT_PADRAO_MS, "pki-raiz");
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
            return priv(TIMEOUT_PADRAO_MS, "pki-testar-tls", hostAlvo, String.valueOf(p));
        } catch (Exception e) {
            return "Falha no handshake TLS com " + hostAlvo + ":" + p + " -> " + e.getMessage();
        }
    }
}