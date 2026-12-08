package com.console.app.services;

import com.console.app.models.ConfiguracaoVersao;
import com.console.app.repositories.ConfiguracaoVersaoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class ServicoConfigService {

    @Autowired
    private SshService sshService;

    @Autowired
    private DebianAgentService debianAgentService;

    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private ConfiguracaoVersaoRepository versaoRepository;


    public Map<String, String> lerConfiguracoesAtuais() {
        Map<String, String> configs = new HashMap<>();

        String ftpMax = sshService.executeCommand("grep -E '^max_clients=' /etc/vsftpd.conf | cut -d'=' -f2").trim();
        configs.put("vsftpd_max_clients", ftpMax.isEmpty() ? "50 (padrão)" : ftpMax);

        String postfixSize = sshService.executeCommand("postconf -h message_size_limit").trim();
        configs.put("postfix_size_limit", postfixSize.isEmpty() ? "10240000" : postfixSize);

        String filaPostfix = sshService.executeCommand("postqueue -p").trim();
        configs.put("postfix_queue", filaPostfix.isEmpty() ? "Fila vazia" : filaPostfix);

        String dovecotMax = sshService.executeCommand("doveconf -h mail_max_userip_connections 2>/dev/null || grep -E '^\\s*mail_max_userip_connections' /etc/dovecot/conf.d/20-imap.conf | awk '{print $3}'").trim();
        configs.put("dovecot_max_conn", dovecotMax.isEmpty() ? "10 (padrão)" : dovecotMax);

        String sshTries = sshService.priv("config-ler-ssh").saida().trim();
        configs.put("ssh_max_tries", sshTries.isEmpty() ? "6" : sshTries);

        return configs;
    }

    public String alterarConfiguracao(String servico, String parametro, int novoValor) {
        String usuarioAtual = SecurityContextHolder.getContext().getAuthentication().getName();
        String valorAnterior = "";

        switch (servico + ":" + parametro) {
            case "vsftpd:max_clients":
                if (novoValor < 1 || novoValor > 500) {
                    auditoriaService.registrar("CONFIG:vsftpd", "ALTERAR_MAX_CLIENTS", "RECUSADO", "Valor fora da faixa (1-500): " + novoValor);
                    throw new IllegalArgumentException("max_clients deve estar entre 1 e 500.");
                }
                valorAnterior = sshService.executeCommand("grep -E '^max_clients=' /etc/vsftpd.conf | cut -d'=' -f2").trim();
                if (valorAnterior.isEmpty()) valorAnterior = "50";
                break;

            case "postfix:message_size_limit":
                if (novoValor < 1048576 || novoValor > 104857600) {
                    auditoriaService.registrar("CONFIG:postfix", "ALTERAR_SIZE_LIMIT", "RECUSADO", "Valor fora da faixa (1MB-100MB): " + novoValor);
                    throw new IllegalArgumentException("message_size_limit deve estar entre 1048576 (1MB) e 104857600 (100MB).");
                }
                valorAnterior = sshService.executeCommand("postconf -h message_size_limit").trim();
                break;

            case "dovecot:mail_max_userip_connections":
                if (novoValor < 1 || novoValor > 100) {
                    auditoriaService.registrar("CONFIG:dovecot", "ALTERAR_MAX_CONN", "RECUSADO", "Valor fora da faixa (1-100): " + novoValor);
                    throw new IllegalArgumentException("mail_max_userip_connections deve estar entre 1 e 100.");
                }
                valorAnterior = sshService.executeCommand("doveconf -h mail_max_userip_connections").trim();
                break;

            case "ssh:MaxAuthTries":
                if (novoValor < 1 || novoValor > 20) {
                    auditoriaService.registrar("CONFIG:ssh", "ALTERAR_MAX_AUTH_TRIES", "RECUSADO", "Valor fora da faixa (1-20): " + novoValor);
                    throw new IllegalArgumentException("MaxAuthTries deve estar entre 1 e 20.");
                }
                valorAnterior = sshService.priv("config-ler-ssh").saida().trim();
                break;

            default:
                throw new IllegalArgumentException("Parâmetro de configuração não suportado.");
        }

        // backup -> aplica -> valida no n2-priv; validação recusada restaura o arquivo e sai com código 1.
        SshService.Resultado r = sshService.priv(30_000, "config-aplicar", servico, parametro, String.valueOf(novoValor));
        if (r.codigo() == -2 || r.codigo() == -1) {
            auditoriaService.registrar("CONFIG:" + servico, "ALTERAR_" + parametro.toUpperCase(), "RESULTADO_DESCONHECIDO", r.mensagem());
            throw new IllegalStateException("Sem confirmação do Debian (" + r.mensagem() + "). Confira o valor atual antes de repetir.");
        }
        if (!r.ok()) {
            auditoriaService.registrar("CONFIG:" + servico, "ALTERAR_" + parametro.toUpperCase(), "RECUSADO",
                    "Validação recusou a alteração; arquivo anterior restaurado: " + r.mensagem());
            throw new IllegalArgumentException("A validação do " + servico + " recusou o valor; a configuração anterior foi mantida.");
        }

        debianAgentService.controlarServico(servico, "restart");

        // Verificação posterior: o serviço precisa voltar ativo; se não voltar, restaura e reinicia.
        String estado = sshService.executar("sleep 1; systemctl is-active " + servico).saida().trim();
        if (!"active".equals(estado)) {
            sshService.priv(30_000, "config-restaurar", servico);
            auditoriaService.registrar("CONFIG:" + servico, "ALTERAR_" + parametro.toUpperCase(), "FALHA",
                    "Serviço ficou '" + estado + "' após reiniciar; configuração anterior restaurada.");
            throw new IllegalStateException(servico + " não voltou ativo com o novo valor; a configuração anterior foi restaurada.");
        }
        if ("ssh".equals(servico)) {
            Map<String, String> teste = sshService.testarConexao();
            if (!"true".equals(teste.get("ok"))) {
                auditoriaService.registrar("CONFIG:ssh", "ALTERAR_MAXAUTHTRIES", "FALHA", "Nova conexão falhou: " + teste.get("erro"));
                throw new IllegalStateException("O SSH reiniciou, mas uma nova conexão falhou: " + teste.get("erro")
                        + ". Use o agente (porta 8090) ou o console da VM para restaurar.");
            }
        }

        ConfiguracaoVersao versao = new ConfiguracaoVersao();
        versao.setServico(servico);
        versao.setParametro(parametro);
        versao.setValorAnterior(valorAnterior);
        versao.setValorNovo(String.valueOf(novoValor));
        versao.setAplicadoPor(usuarioAtual);
        versaoRepository.save(versao);

        auditoriaService.registrar(
                "CONFIG:" + servico,
                "ALTERAR_" + parametro.toUpperCase(),
                "SUCESSO",
                String.format("Diff: %s -> %s", valorAnterior, novoValor)
        );

        return String.format("Configuração '%s' de %s atualizada de %s para %d; serviço reiniciado e ativo%s", parametro, servico, valorAnterior, novoValor,
                "ssh".equals(servico) ? "; nova conexão SSH confirmada." : ".");
    }

    public String restaurarUltimaVersao(Long versaoId) {
        ConfiguracaoVersao v = versaoRepository.findById(versaoId)
                .orElseThrow(() -> new IllegalArgumentException("Versão não encontrada."));

        if (v.isRevertida()) {
            return "Esta alteração já foi revertida anteriormente.";
        }

        int valorAntigo = Integer.parseInt(v.getValorAnterior().replaceAll("[^0-9]", ""));
        String resultado = alterarConfiguracao(v.getServico(), v.getParametro(), valorAntigo);

        v.setRevertida(true);
        versaoRepository.save(v);

        auditoriaService.registrar("CONFIG:" + v.getServico(), "RESTAURAR_VERSAO", "SUCESSO", "Revertido para " + valorAntigo);
        return "Restauração concluída: " + resultado;
    }
}