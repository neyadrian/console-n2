package com.console.app.services;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Service
public class AlteracaoRedeService {

    private static final String SUCESSO = "CONSOLE_REDE_OK";
    private static final String RECUSA = "CONSOLE_REDE_RECUSADO: ";
    private static final String FALHA = "CONSOLE_REDE_FALHA: ";

    private final SshService sshService;
    private final AuditoriaService auditoriaService;
    private final String senhaSudo;
    private final String executor;

    public AlteracaoRedeService(SshService sshService, AuditoriaService auditoriaService,
                               @Value("${debian.server.ssh.password}") String senhaSudo) throws IOException {
        this.sshService = sshService;
        this.auditoriaService = auditoriaService;
        this.senhaSudo = senhaSudo;
        try (var script = new ClassPathResource("scripts/alterar_rede.py").getInputStream()) {
            executor = Base64.getEncoder().encodeToString(script.readAllBytes());
        }
    }

    public void executar(String recurso, String evento, String detalhe, String modulo, String operacao, String... argumentos) {
        StringBuilder comando = new StringBuilder("printf '%s\\n' ")
                .append(aspasShell(senhaSudo))
                .append(" | sudo -S -p '' /usr/bin/python3 -c ")
                .append(aspasShell("import base64; exec(base64.b64decode('" + executor + "'))"))
                .append(" ").append(aspasShell(modulo))
                .append(" ").append(aspasShell(operacao));
        for (String argumento : argumentos) {
            String codificado = Base64.getEncoder().encodeToString(argumento.getBytes(StandardCharsets.UTF_8));
            comando.append(" ").append(aspasShell(codificado));
        }

        String resposta = sshService.executeCommand(comando.toString()).trim();
        if (SUCESSO.equals(resposta)) {
            auditoriaService.registrar(recurso, evento, "SUCESSO", detalhe);
            return;
        }
        if (resposta.startsWith(RECUSA)) {
            String mensagem = resposta.substring(RECUSA.length());
            auditoriaService.registrar(recurso, evento, "RECUSADO", mensagem);
            throw new IllegalArgumentException(mensagem);
        }
        if (resposta.startsWith(FALHA)) {
            String mensagem = resposta.substring(FALHA.length());
            auditoriaService.registrar(recurso, evento, "FALHA", mensagem);
            throw new IllegalStateException(mensagem);
        }
        String mensagem = "O Debian não confirmou a alteração. Confira o estado do serviço antes de tentar novamente.";
        auditoriaService.registrar(recurso, evento, "RESULTADO_DESCONHECIDO", mensagem);
        throw new IllegalStateException(mensagem);
    }

    private String aspasShell(String valor) {
        return "'" + valor.replace("'", "'\\''") + "'";
    }
}
