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
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Correio de teste (§5.2). Três evidências separadas para cada envio:
 * 1. aceitação pelo Postfix (SMTP 25), 2. cópia gravada em Enviados por IMAP,
 * 3. entrega confirmada na INBOX do destinatário (busca pelo cabeçalho X-Console-N2-Id).
 * Também lê uma mensagem inteira (por UID IMAP) e responde mantendo a conversa
 * (In-Reply-To / References). As senhas das caixas vêm de app.mail.senhas.&lt;caixa&gt;.
 */
@Service
public class EmailService {

    public static final String DOMINIO = "empresa.test";
    private static final String CABECALHO_ID = "X-Console-N2-Id";
    private static final Pattern MARCA_ID = Pattern.compile("\\s*\\[N2-\\d{14}-[0-9a-f]{1,4}]");
    private static final DateTimeFormatter CURTA = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    private static final DateTimeFormatter LONGA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    public record Mensagem(long uid, String assunto, String deNome, String deEndereco, String data,
                           String trecho, String idConsole, boolean lida) { }

    public record MensagemCompleta(long uid, String pasta, String assunto, String deNome, String deEndereco,
                                   String para, String data, String corpo, String messageId, String referencias) { }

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

    /** Remove o identificador de envios anteriores para não acumular "[N2-...]" nas respostas. */
    public static String semMarca(String assunto) {
        return assunto == null ? "" : MARCA_ID.matcher(assunto).replaceAll("").strip();
    }

    public ResultadoEnvio enviar(String caixaRemetente, String destinatario, String assunto, String texto) {
        return enviar(caixaRemetente, destinatario, assunto, texto, null, null);
    }

    public ResultadoEnvio enviar(String caixaRemetente, String destinatario, String assunto, String texto,
                                 String emRespostaA, String referencias) {
        String id = "N2-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + "-"
                + Integer.toHexString(new Random().nextInt(0x10000));
        String from = caixaRemetente + "@" + DOMINIO;
        MimeMessage msg = mailSender.createMimeMessage();
        try {
            msg.setFrom(new InternetAddress(from));
            msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(destinatario, true));
            msg.setSubject(semMarca(assunto) + " [" + id + "]", "UTF-8");
            msg.setText(texto, "UTF-8");
            msg.setHeader(CABECALHO_ID, id);
            if (emRespostaA != null && !emRespostaA.isBlank()) {
                msg.setHeader("In-Reply-To", emRespostaA);
                String refs = (referencias == null || referencias.isBlank()) ? emRespostaA : referencias + " " + emRespostaA;
                msg.setHeader("References", refs);
            }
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
                    entregue = buscarPorId(caixaDest, "INBOX", id);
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

    private boolean buscarPorId(String caixa, String pasta, String id) throws MessagingException {
        try (Store store = conectar(caixa)) {
            Folder f = store.getFolder(pasta);
            if (!f.exists()) return false;
            f.open(Folder.READ_ONLY);
            int n = f.search(new HeaderTerm(CABECALHO_ID, id)).length;
            f.close(false);
            return n > 0;
        }
    }

    /** Quantidade de mensagens não lidas na INBOX; -1 se a caixa não respondeu. */
    public int naoLidas(String caixa) {
        try (Store store = conectar(caixa)) {
            Folder f = store.getFolder("INBOX");
            return f.exists() ? f.getUnreadMessageCount() : 0;
        } catch (Exception e) {
            return -1;
        }
    }

    /** Últimas 30 mensagens da pasta, mais recentes primeiro, com trecho do texto. */
    public List<Mensagem> listar(String caixa, String pasta) throws MessagingException {
        List<Mensagem> lista = new ArrayList<>();
        try (Store store = conectar(caixa)) {
            Folder folder = store.getFolder(pasta);
            if (!folder.exists()) return lista;
            folder.open(Folder.READ_ONLY);
            UIDFolder uids = (UIDFolder) folder;
            Message[] msgs = folder.getMessages();
            FetchProfile fp = new FetchProfile();
            fp.add(FetchProfile.Item.ENVELOPE);
            fp.add(FetchProfile.Item.FLAGS);
            fp.add(UIDFolder.FetchProfileItem.UID);
            folder.fetch(msgs, fp);
            for (int i = msgs.length - 1; i >= Math.max(0, msgs.length - 30); i--) {
                Message m = msgs[i];
                InternetAddress de = remetente(m, "Sent".equals(pasta));
                String trecho = texto(m).strip().replaceAll("\\s+", " ");
                if (trecho.length() > 110) trecho = trecho.substring(0, 110) + "…";
                String[] ids = m.getHeader(CABECALHO_ID);
                lista.add(new Mensagem(uids.getUID(m), semMarca(m.getSubject()), nome(de), de == null ? "" : de.getAddress(),
                        data(m, CURTA), trecho, ids != null ? ids[0] : null, m.isSet(Flags.Flag.SEEN)));
            }
            folder.close(false);
        }
        return lista;
    }

    /** Mensagem completa pelo UID. Na INBOX, abrir a mensagem a marca como lida. */
    public Optional<MensagemCompleta> ler(String caixa, String pasta, long uid) throws MessagingException {
        try (Store store = conectar(caixa)) {
            Folder folder = store.getFolder(pasta);
            if (!folder.exists()) return Optional.empty();
            folder.open(Folder.READ_WRITE);
            Message m = ((UIDFolder) folder).getMessageByUID(uid);
            if (m == null) {
                folder.close(false);
                return Optional.empty();
            }
            InternetAddress de = remetente(m, false);
            String para = m.getRecipients(Message.RecipientType.TO) == null ? ""
                    : String.join(", ", Arrays.stream(m.getRecipients(Message.RecipientType.TO)).map(Address::toString).toList());
            String[] mid = m.getHeader("Message-ID");
            String[] refs = m.getHeader("References");
            MensagemCompleta r = new MensagemCompleta(uid, pasta, semMarca(m.getSubject()), nome(de),
                    de == null ? "" : de.getAddress(), para, data(m, LONGA), texto(m).strip(),
                    mid != null ? mid[0].strip() : null, refs != null ? refs[0].replaceAll("\\s+", " ").strip() : null);
            if (!m.isSet(Flags.Flag.SEEN)) m.setFlag(Flags.Flag.SEEN, true);
            folder.close(false);
            return Optional.of(r);
        }
    }

    /** Em Enviados mostra o destinatário no lugar do remetente. */
    private static InternetAddress remetente(Message m, boolean destinatario) throws MessagingException {
        Address[] a = destinatario ? m.getRecipients(Message.RecipientType.TO) : m.getFrom();
        return (a != null && a.length > 0 && a[0] instanceof InternetAddress ia) ? ia : null;
    }

    private static String nome(InternetAddress a) {
        if (a == null) return "?";
        if (a.getPersonal() != null && !a.getPersonal().isBlank()) return a.getPersonal();
        String e = a.getAddress();
        return e.contains("@") ? e.substring(0, e.indexOf('@')) : e;
    }

    private static String data(Message m, DateTimeFormatter fmt) throws MessagingException {
        Date d = m.getSentDate() != null ? m.getSentDate() : m.getReceivedDate();
        return d == null ? "" : fmt.format(d.toInstant().atZone(ZoneId.systemDefault()));
    }

    /** Texto legível da mensagem: primeira parte text/plain; HTML vira texto simples. */
    private static String texto(Part p) {
        try {
            if (p.isMimeType("text/plain")) return String.valueOf(p.getContent());
            if (p.isMimeType("text/html")) {
                return String.valueOf(p.getContent()).replaceAll("(?is)<(script|style).*?</\\1>", "")
                        .replaceAll("(?i)<br\\s*/?>|</p>", "\n").replaceAll("<[^>]+>", "")
                        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
            }
            if (p.isMimeType("multipart/*")) {
                Multipart mp = (Multipart) p.getContent();
                String html = null;
                for (int i = 0; i < mp.getCount(); i++) {
                    BodyPart parte = mp.getBodyPart(i);
                    if (parte.isMimeType("text/plain")) return texto(parte);
                    if (html == null && (parte.isMimeType("text/html") || parte.isMimeType("multipart/*"))) html = texto(parte);
                }
                return html == null ? "" : html;
            }
            return "[conteúdo não textual]";
        } catch (Exception e) {
            return "[conteúdo não textual]";
        }
    }
}
