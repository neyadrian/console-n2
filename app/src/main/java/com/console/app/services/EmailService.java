package com.console.app.services;

import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.search.HeaderTerm;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Correio de teste (§5.2). Três evidências separadas para cada envio:
 * 1. aceitação pelo Postfix (SMTP 25), 2. cópia gravada em Enviados por IMAP,
 * 3. entrega confirmada na INBOX do destinatário (busca pelo cabeçalho X-Console-N2-Id).
 * As senhas das caixas vêm de app.mail.senhas.&lt;caixa&gt; (variáveis de ambiente), nunca do código.
 */
@Service
public class EmailService {

    public static final String DOMINIO = "empresa.test";
    private static final String CABECALHO_ID = "X-Console-N2-Id";

    public record Mensagem(String assunto, String de, String data, String trecho, String idConsole) { }

    public record ResultadoEnvio(String id, boolean smtpAceito, String smtpDetalhe, boolean copiaEnviados,
                                 String copiaDetalhe, boolean entregue, String entregaDetalhe) { }

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private Environment env;

    @Value("${app.imap.host:192.168.100.10}")
    private String imapHost;

    @Value("${app.imap.port:143}")
    private int imapPort;

    private String senha(String caixa) {
        String s = env.getProperty("app.mail.senhas." + caixa, "");
        if (s.isBlank()) throw new IllegalStateException("Senha da caixa " + caixa + " não configurada (APP_MAIL_SENHAS_" + caixa.toUpperCase() + ").");
        return s;
    }

    private Store conectar(String caixa) throws MessagingException {
        Properties props = new Properties();
        props.put("mail.store.protocol", "imap");
        props.put("mail.imap.connectiontimeout", "8000");
        props.put("mail.imap.timeout", "8000");
        Store store = Session.getInstance(props).getStore("imap");
        store.connect(imapHost, imapPort, caixa, senha(caixa));
        return store;
    }

    public ResultadoEnvio enviar(String caixaRemetente, String destinatario, String assunto, String texto) {
        String id = "N2-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + "-"
                + Integer.toHexString(new Random().nextInt(0x10000));
        String from = caixaRemetente + "@" + DOMINIO;
        MimeMessage msg = mailSender.createMimeMessage();
        try {
            msg.setFrom(new InternetAddress(from));
            msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(destinatario, true));
            msg.setSubject(assunto + " [" + id + "]", "UTF-8");
            msg.setText(texto, "UTF-8");
            msg.setHeader(CABECALHO_ID, id);
            msg.setSentDate(new Date());
        } catch (MessagingException e) {
            return new ResultadoEnvio(id, false, "mensagem inválida: " + e.getMessage(), false, "não executado", false, "não executado");
        }

        // 1. SMTP
        try {
            mailSender.send(msg);
        } catch (Exception e) {
            return new ResultadoEnvio(id, false, "Postfix recusou: " + e.getMessage(), false, "não executado", false, "não executado");
        }

        // 2. Cópia em Enviados
        boolean copia = false;
        String copiaDet;
        try (Store store = conectar(caixaRemetente)) {
            Folder sent = store.getFolder("Sent");
            if (!sent.exists()) sent.create(Folder.HOLDS_MESSAGES);
            sent.open(Folder.READ_WRITE);
            msg.setFlag(Flags.Flag.SEEN, true);
            sent.appendMessages(new Message[]{msg});
            sent.close(false);
            copia = true;
            copiaDet = "gravada em " + caixaRemetente + "/Sent";
        } catch (Exception e) {
            copiaDet = "falha IMAP: " + e.getMessage();
        }

        // 3. Entrega: procura o identificador na INBOX do destinatário (se for caixa de teste local)
        String caixaDest = destinatario.endsWith("@" + DOMINIO) ? destinatario.substring(0, destinatario.indexOf('@')) : null;
        boolean entregue = false;
        String entregaDet = "destinatário externo ao laboratório: entrega não verificável";
        if (caixaDest != null && env.containsProperty("app.mail.senhas." + caixaDest)) {
            entregaDet = "não encontrada na INBOX em 10 s (pode estar na fila: confira em Serviços)";
            for (int i = 0; i < 10 && !entregue; i++) {
                try {
                    Thread.sleep(1000);
                    entregue = !buscarPorId(caixaDest, "INBOX", id).isEmpty();
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    entregaDet = "falha ao consultar INBOX: " + e.getMessage();
                }
            }
            if (entregue) entregaDet = "encontrada em " + caixaDest + "/INBOX";
        }
        return new ResultadoEnvio(id, true, "aceita pelo Postfix (SMTP 25)", copia, copiaDet, entregue, entregaDet);
    }

    private List<Message> buscarPorId(String caixa, String pasta, String id) throws MessagingException {
        try (Store store = conectar(caixa)) {
            Folder f = store.getFolder(pasta);
            if (!f.exists()) return List.of();
            f.open(Folder.READ_ONLY);
            List<Message> r = Arrays.asList(f.search(new HeaderTerm(CABECALHO_ID, id)));
            int n = r.size();
            f.close(false);
            return n == 0 ? List.of() : r;
        }
    }

    /** Últimas 20 mensagens da pasta. O corpo não é exibido inteiro nem auditado. */
    public List<Mensagem> listar(String caixa, String pasta) throws MessagingException {
        List<Mensagem> lista = new ArrayList<>();
        try (Store store = conectar(caixa)) {
            Folder folder = store.getFolder(pasta);
            if (!folder.exists()) return lista;
            folder.open(Folder.READ_ONLY);
            Message[] msgs = folder.getMessages();
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm");
            for (int i = msgs.length - 1; i >= Math.max(0, msgs.length - 20); i--) {
                Message m = msgs[i];
                String de = (m.getFrom() != null && m.getFrom().length > 0) ? m.getFrom()[0].toString() : "?";
                String data = m.getSentDate() != null
                        ? fmt.format(m.getSentDate().toInstant().atZone(java.time.ZoneId.systemDefault())) : "";
                String trecho = "";
                try {
                    Object c = m.getContent();
                    if (c instanceof String s) trecho = s.strip().replaceAll("\\s+", " ");
                    if (trecho.length() > 80) trecho = trecho.substring(0, 80) + "…";
                } catch (Exception ignored) {
                    trecho = "[conteúdo não textual]";
                }
                String[] ids = m.getHeader(CABECALHO_ID);
                lista.add(new Mensagem(m.getSubject(), de, data, trecho, ids != null ? ids[0] : null));
            }
            folder.close(false);
        }
        return lista;
    }
}
