package com.console.app.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limita tentativas de login por usuário e por endereço de origem:
 * 5 falhas em 10 minutos bloqueiam novas tentativas por 10 minutos.
 * Estado em memória: reiniciar o backend zera os contadores (documentado em docs/seguranca.md).
 */
@Component
public class LimitadorLogin {

    public static final int MAX_FALHAS = 5;
    public static final Duration JANELA = Duration.ofMinutes(10);
    public static final Duration BLOQUEIO = Duration.ofMinutes(10);

    private record Estado(int falhas, Instant primeira, Instant bloqueadoAte) { }

    private final Map<String, Estado> estados = new ConcurrentHashMap<>();

    public boolean bloqueado(String usuario, String ip) {
        return bloqueadoChave("u:" + norm(usuario)) || bloqueadoChave("ip:" + ip);
    }

    public void registrarFalha(String usuario, String ip) {
        falha("u:" + norm(usuario));
        falha("ip:" + ip);
    }

    public void registrarSucesso(String usuario, String ip) {
        estados.remove("u:" + norm(usuario));
        estados.remove("ip:" + ip);
    }

    private boolean bloqueadoChave(String chave) {
        Estado e = estados.get(chave);
        return e != null && e.bloqueadoAte() != null && Instant.now().isBefore(e.bloqueadoAte());
    }

    private void falha(String chave) {
        Instant agora = Instant.now();
        estados.compute(chave, (k, e) -> {
            if (e == null || agora.isAfter(e.primeira().plus(JANELA))) {
                return new Estado(1, agora, null);
            }
            int n = e.falhas() + 1;
            return new Estado(n, e.primeira(), n >= MAX_FALHAS ? agora.plus(BLOQUEIO) : e.bloqueadoAte());
        });
    }

    private static String norm(String u) {
        return u == null ? "" : u.trim().toLowerCase();
    }
}
