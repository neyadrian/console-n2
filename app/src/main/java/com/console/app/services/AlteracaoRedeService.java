package com.console.app.services;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Service
public class AlteracaoRedeService {

    private static final String SUCESSO = "CONSOLE_REDE_OK";
    private static final String RECUSA = "CONSOLE_REDE_RECUSADO: ";
    private static final String FALHA = "CONSOLE_REDE_FALHA: ";

    private final SshService sshService;
    private final AuditoriaService auditoriaService;

    public AlteracaoRedeService(SshService sshService, AuditoriaService auditoriaService) {
        this.sshService = sshService;
        this.auditoriaService = auditoriaService;
    }

    public void executar(String recurso, String evento, String detalhe, String modulo, String operacao, String... argumentos) {
        // alterar_rede.py fica instalado no Debian (root) e é chamado pelo n2-priv ("rede"); os argumentos
        // vão em base64 e são decodificados e validados lá. O painel não envia código.
        String[] args = new String[argumentos.length + 2];
        args[0] = modulo;
        args[1] = operacao;
        for (int i = 0; i < argumentos.length; i++) {
            args[i + 2] = Base64.getEncoder().encodeToString(argumentos[i].getBytes(StandardCharsets.UTF_8));
        }
        String resposta = sshService.priv(60_000, "rede", args).saida().trim();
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
}
