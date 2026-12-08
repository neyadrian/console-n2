package com.console.app.services;

import com.console.app.models.InstanciaVdi;
import com.console.app.repositories.InstanciaVdiRepository;
import com.console.app.security.RoleCheck;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

@Service
public class VdiService {

    private static final int COTA_MAX_POR_USUARIO = 1;
    private static final int CAPACIDADE_MAX_HOST = 2;
    private final Map<Long, Map<String, Object>> consumo = new java.util.concurrent.ConcurrentHashMap<>();
    private static final List<String> ESTADOS_RESERVADOS =
            List.of("SOLICITADA", "EM_CRIACAO", "INICIANDO", "DISPONIVEL", "INTERROMPIDA");
    private static final Set<String> ACOES = Set.of("ligar", "desligar", "excluir");
    private static final Map<String, Set<String>> TRANSICOES = Map.of(
            "ligar", Set.of("DESLIGADA"),
            "desligar", Set.of("DISPONIVEL", "INICIANDO"),
            "excluir", Set.of("DESLIGADA", "INTERROMPIDA", "FALHA"));
    private static final Pattern CHAVE_VALIDA = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "vdi-provisionamento");
        t.setDaemon(true);
        return t;
    });

    private final InstanciaVdiRepository vdiRepository;
    private final AuditoriaService auditoriaService;
    private final DhcpService dhcpService;
    private final ObjectMapper mapper;
    private final String agenteUrl;
    private final String token;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .build();

    public VdiService(InstanciaVdiRepository vdiRepository, AuditoriaService auditoriaService,
                      DhcpService dhcpService, ObjectMapper mapper,
                      @Value("${vdi.agent.url:http://192.168.56.1:8095}") String agenteUrl,
                      @Value("${vdi.agent.token:}") String token) {
        this.vdiRepository = vdiRepository;
        this.auditoriaService = auditoriaService;
        this.dhcpService = dhcpService;
        this.mapper = mapper;
        this.agenteUrl = agenteUrl;
        this.token = token;
    }

    public Map<String, Object> obterStatusInfraestrutura() {
        long ocupadas = vdiRepository.countByEstadoIn(ESTADOS_RESERVADOS);
        if (!token.isBlank()) {
            try {
                HttpRequest req = requisicao("/inventario", 4).GET().build();
                HttpResponse<String> resposta = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (resposta.statusCode() == 200) {
                    JsonNode inventario = mapper.readTree(resposta.body());
                    return Map.of(
                            "agenteOnline", true, "baseDisponivel", inventario.path("baseDisponivel").asBoolean(),
                            "slotsUsados", ocupadas, "slotsMax", CAPACIDADE_MAX_HOST, "cotaUsuario", COTA_MAX_POR_USUARIO,
                            "discoLivreGb", inventario.path("discoLivreGb").asDouble(),
                            "ramLivreMb", inventario.path("ramLivreMb").asInt(),
                            "cpusHost", inventario.path("cpusHost").asInt(),
                            "vmsAtivas", inventario.path("vmsAtivas").asInt()
                    );
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException e) {
                // O inventário fica indisponível até a próxima consulta.
            }
        }
        return Map.of("agenteOnline", false, "baseDisponivel", false, "slotsUsados", ocupadas,
                "slotsMax", CAPACIDADE_MAX_HOST, "cotaUsuario", COTA_MAX_POR_USUARIO);
    }

    /**
     * Reserva a vaga e devolve imediatamente; o clone (até ~3 min) roda em segundo plano.
     * A mesma chave de solicitação devolve a instância já criada (duplo clique, F5, reenvio).
     * Cota e capacidade são verificadas e a vaga é gravada dentro do mesmo bloco sincronizado,
     * então duas solicitações simultâneas não ultrapassam o limite.
     */
    public synchronized String solicitarNovaVm(String perfil, String chave) {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        String usuario = autenticacao.getName();
        String perfilUsuario = autenticacao.getAuthorities().stream().findFirst()
                .map(a -> a.getAuthority().replace("ROLE_", "")).orElse("?");
        if (chave == null || !CHAVE_VALIDA.matcher(chave).matches()) {
            throw new IllegalArgumentException("Solicitação sem identificador válido. Recarregue a página.");
        }
        var existente = vdiRepository.findByChaveSolicitacao(chave);
        if (existente.isPresent()) {
            InstanciaVdi vm = existente.get();
            auditoriaService.registrar("VDI:" + vm.getNome(), "SOLICITAR_VM", "REPETIDA",
                    "Mesma chave de solicitação; nenhuma nova VM criada");
            return "Esta solicitação já foi registrada como " + vm.getNome() + " (" + vm.getEstado() + ").";
        }
        String selecionado = perfil.toUpperCase(Locale.ROOT);
        if (!Set.of("BASICO", "AVANCADO").contains(selecionado)) {
            throw new IllegalArgumentException("Perfil de hardware inválido.");
        }
        if (token.isBlank()) {
            throw new IllegalStateException("O agente VDI ainda não foi configurado.");
        }
        if (vdiRepository.countByProprietarioAndEstadoNotIn(usuario, List.of("FALHA", "EXCLUIDA")) >= COTA_MAX_POR_USUARIO) {
            auditoriaService.registrar("VDI:COTA", "SOLICITAR_VM", "RECUSADO", "Cota individual atingida");
            throw new IllegalStateException("Você atingiu a cota de instâncias.");
        }
        if (vdiRepository.countByEstadoIn(ESTADOS_RESERVADOS) >= CAPACIDADE_MAX_HOST) {
            auditoriaService.registrar("VDI:HOST", "SOLICITAR_VM", "RECUSADO", "Capacidade do host atingida");
            throw new IllegalStateException("A capacidade de instâncias foi atingida.");
        }

        int cpus = "AVANCADO".equals(selecionado) ? 2 : 1;
        int ram = cpus == 2 ? 4096 : 2048;
        String nomeUsuario = usuario.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        nomeUsuario = nomeUsuario.isEmpty() ? "USUARIO" : nomeUsuario.substring(0, Math.min(nomeUsuario.length(), 32));
        String sufixo = UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        InstanciaVdi vm = new InstanciaVdi();
        vm.setNome("LAB-" + nomeUsuario + "-" + sufixo);
        vm.setPerfil(selecionado + " (" + cpus + " vCPU / " + ram / 1024 + " GiB)");
        vm.setCpus(cpus);
        vm.setRamMb(ram);
        vm.setProprietario(usuario);
        vm.setEstado("EM_CRIACAO");
        vm.setChaveSolicitacao(chave);
        vm.setCorrelationId(AuditoriaService.correlacaoAtual());
        vdiRepository.save(vm);
        auditoriaService.registrar("VDI:" + vm.getNome(), "SOLICITAR_VM", "SOLICITADA", vm.getPerfil());

        Long id = vm.getId();
        executor.submit(() -> provisionar(id, perfilUsuario));
        return "Instância " + vm.getNome() + " reservada. O clone leva alguns minutos; esta página atualiza sozinha.";
    }

    /** Executado fora da requisição. Só grava FALHA quando o agente recusa explicitamente. */
    void provisionar(Long id, String perfilUsuario) {
        InstanciaVdi vm = vdiRepository.findById(id).orElse(null);
        if (vm == null) return;
        String recurso = "VDI:" + vm.getNome();
        try {
            HttpResponse<String> resposta = enviar(175, Map.of("acao", "criar", "nome", vm.getNome(),
                    "cpus", vm.getCpus(), "ramMb", vm.getRamMb()));
            if (resposta.statusCode() == 200) {
                vm.setUuidVirtualBox(UUID.fromString(mapper.readTree(resposta.body()).path("uuid").asText()).toString());
                vm.setEstado("INICIANDO");
                vm.setUltimoErro(null);
                vdiRepository.save(vm);
                auditoriaService.registrarComCorrelacao(vm.getCorrelationId(), vm.getProprietario(), perfilUsuario, recurso,
                        "PROVISIONAR_VM", "SUCESSO", "Clone criado e iniciado pelo agente");
                return;
            }
            if (resposta.statusCode() < 500) {
                String motivo = mensagemAgente(resposta);
                vm.setEstado("FALHA");
                vm.setUltimoErro(motivo);
                vdiRepository.save(vm);
                auditoriaService.registrarComCorrelacao(vm.getCorrelationId(), vm.getProprietario(), perfilUsuario, recurso,
                        "PROVISIONAR_VM", "RECUSADO", motivo);
                return;
            }
            vm.setUltimoErro("Agente respondeu HTTP " + resposta.statusCode());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            vm.setUltimoErro("Provisionamento interrompido");
        } catch (IOException | IllegalArgumentException e) {
            vm.setUltimoErro("Sem confirmação do agente: " + e.getMessage());
        }
        // Resultado desconhecido: a VM pode existir no VirtualBox. Mantém EM_CRIACAO e deixa
        // atualizarProntidao reconciliar pelo nome (status) em vez de declarar falha às cegas.
        vdiRepository.save(vm);
        auditoriaService.registrarComCorrelacao(vm.getCorrelationId(), vm.getProprietario(), perfilUsuario, recurso,
                "PROVISIONAR_VM", "RESULTADO_DESCONHECIDO", vm.getUltimoErro());
    }

    /** Ao iniciar o painel, confere com o VirtualBox toda instância que estava em andamento ou ativa. */
    @EventListener(ApplicationReadyEvent.class)
    public void reconciliarAoIniciar() {
        if (token.isBlank()) return;
        List<InstanciaVdi> pendentes = vdiRepository.findByEstadoIn(ESTADOS_RESERVADOS);
        // atualizarProntidao audita cada mudança de estado (RECONCILIAR).
        executor.submit(() -> pendentes.forEach(this::atualizarProntidao));
    }

    @PreDestroy
    void encerrar() {
        executor.shutdownNow();
    }

    /**
     * Consulta o agente e grava o estado confirmado no VirtualBox. Toda transição descoberta aqui
     * (ex.: EM_CRIACAO → INTERROMPIDA/FALHA, INICIANDO → DISPONIVEL) vai para a auditoria como RECONCILIAR.
     */
    public void atualizarProntidao(InstanciaVdi vm) {
        String antes = vm.getEstado();
        consultarEstado(vm);
        if (!antes.equals(vm.getEstado())) {
            String motivo = vm.getUltimoErro() != null && List.of("FALHA", "INTERROMPIDA").contains(vm.getEstado())
                    ? "; " + vm.getUltimoErro() : "";
            auditoriaService.registrarComCorrelacao(vm.getCorrelationId(), "SISTEMA", "SISTEMA", "VDI:" + vm.getNome(),
                    "RECONCILIAR", "SUCESSO", antes + " -> " + vm.getEstado() + " (confirmado no VirtualBox)" + motivo);
        }
    }

    private void consultarEstado(InstanciaVdi vm) {
        if (token.isBlank() || List.of("EXCLUIDA", "FALHA").contains(vm.getEstado())) return;
        try {
            HttpResponse<String> resposta = enviar(5, dadosInstancia(vm, "status"));
            if (resposta.statusCode() == 404) {
                if ("EM_CRIACAO".equals(vm.getEstado()) && vm.getCriadaEm().isBefore(LocalDateTime.now().minusMinutes(4))) {
                    vm.setEstado("FALHA");
                    vm.setUltimoErro("Instância não encontrada no VirtualBox 4 min após a solicitação");
                    vdiRepository.save(vm);
                }
                return;
            }
            if (resposta.statusCode() != 200) return;

            JsonNode resultado = mapper.readTree(resposta.body());
            String estado = resultado.path("estado").asText();
            if ("criando".equals(estado)) return;
            vm.setUuidVirtualBox(UUID.fromString(resultado.path("uuid").asText()).toString());
            if ("interrompida".equals(estado)) {
                vm.setEstado("INTERROMPIDA");
            } else if (Set.of("poweroff", "aborted", "saved").contains(estado)) {
                vm.setIpAtribuido(null);
                vm.setEstado("DESLIGADA");
            } else if ("running".equals(estado)) {
                String ip = dhcpService.buscarIpVdi(resultado.path("mac").asText());
                vm.setIpAtribuido(ip);
                vm.setEstado(ip != null && testarRdp(ip) ? "DISPONIVEL" : "INICIANDO");
            }
            registrarConsumo(vm, "running".equals(estado) ? resultado.path("consumo") : null);
            vdiRepository.save(vm);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalArgumentException e) {
            // O estado persistido permite consultar novamente quando o agente responder.
        }
    }

    /**
     * Consumo medido (VBoxManage metrics, via agente) da última consulta de cada instância ligada.
     * Fica só em memória: é uma leitura do momento, não um dado de negócio; some quando a VM para.
     */
    public Map<Long, Map<String, Object>> consumoMedido() {
        return Map.copyOf(consumo);
    }

    private void registrarConsumo(InstanciaVdi vm, JsonNode medido) {
        if (medido == null || !medido.isObject() || medido.isEmpty()) {
            consumo.remove(vm.getId());
            return;
        }
        Map<String, Object> valores = new java.util.HashMap<>(mapper.convertValue(medido, Map.class));
        valores.put("medidoEm", LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")));
        consumo.put(vm.getId(), valores);
    }

    public String operarInstancia(Long id, String acao) {
        if (!ACOES.contains(acao)) {
            throw new IllegalArgumentException("Ação VDI inválida.");
        }
        InstanciaVdi vm = vdiRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Instância não encontrada."));
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        String recurso = "VDI:" + vm.getNome();
        String evento = acao.toUpperCase(Locale.ROOT);
        if (!RoleCheck.isAdmin(autenticacao) && !vm.getProprietario().equals(autenticacao.getName())) {
            auditoriaService.registrar(recurso, evento, "RECUSADO", "Usuário não é proprietário da VM.");
            throw new SecurityException("Você só pode operar suas próprias instâncias.");
        }
        if (token.isBlank()) {
            throw new IllegalStateException("O agente VDI ainda não foi configurado.");
        }
        if (!TRANSICOES.getOrDefault(acao, Set.of()).contains(vm.getEstado())) {
            auditoriaService.registrar(recurso, evento, "RECUSADO", "Ação inválida no estado " + vm.getEstado());
            throw new IllegalStateException("Não é possível " + acao + " uma instância no estado " + vm.getEstado() + ".");
        }
        if ("ligar".equals(acao)) {
            synchronized (this) {
                // Uma VM desligada não ocupa vaga; ao religar ela volta a disputar a capacidade do host.
                if (vdiRepository.countByEstadoIn(ESTADOS_RESERVADOS) >= CAPACIDADE_MAX_HOST) {
                    auditoriaService.registrar(recurso, evento, "RECUSADO", "Capacidade do host atingida");
                    throw new IllegalStateException("A capacidade de instâncias ativas foi atingida. Desligue outra VM antes.");
                }
                vm.setEstado("INICIANDO");
                vdiRepository.save(vm);
            }
        }

        HttpResponse<String> resposta;
        try {
            resposta = enviar(45, dadosInstancia(vm, acao));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw resultadoDesconhecido(recurso);
        } catch (IOException e) {
            throw resultadoDesconhecido(recurso);
        }

        if (resposta.statusCode() != 200) {
            if (resposta.statusCode() >= 500) {
                throw resultadoDesconhecido(recurso);
            }
            if ("ligar".equals(acao)) {
                vm.setEstado("DESLIGADA");
                vdiRepository.save(vm);
            }
            if ("excluir".equals(acao) && "FALHA".equals(vm.getEstado()) && resposta.statusCode() == 404) {
                vm.setEstado("EXCLUIDA");
                vdiRepository.save(vm);
                auditoriaService.registrar(recurso, evento, "SUCESSO", "Clone com falha não existia no VirtualBox; registro encerrado.");
                return "Registro de " + vm.getNome() + " encerrado (a VM não chegou a existir no VirtualBox).";
            }
            String motivo = mensagemAgente(resposta);
            auditoriaService.registrar(recurso, evento, "RECUSADO", motivo);
            throw new IllegalStateException(motivo);
        }
        vm.setEstado(switch (acao) {
            case "excluir" -> "EXCLUIDA";
            case "ligar" -> "INICIANDO";
            default -> "DESLIGADA";
        });
        vm.setIpAtribuido(null);
        vdiRepository.save(vm);
        auditoriaService.registrar(recurso, evento, "SUCESSO", "Operação confirmada pelo VirtualBox.");
        return "Operação confirmada na instância " + vm.getNome() + ".";
    }

    private HttpRequest.Builder requisicao(String rota, int segundos) {
        return HttpRequest.newBuilder(URI.create(agenteUrl + rota))
                .timeout(Duration.ofSeconds(segundos))
                .header("X-Vdi-Token", token);
    }

    private HttpResponse<String> enviar(int segundos, Map<String, ?> dados) throws IOException, InterruptedException {
        HttpRequest req = requisicao("/", segundos)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(dados)))
                .build();
        return httpClient.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private Map<String, String> dadosInstancia(InstanciaVdi vm, String acao) {
        String uuid = vm.getUuidVirtualBox() == null ? "" : vm.getUuidVirtualBox();
        return Map.of("acao", acao, "nome", vm.getNome(), "uuid", uuid);
    }

    private String mensagemAgente(HttpResponse<String> resposta) {
        try {
            return mapper.readTree(resposta.body()).path("mensagem").asText("Operação recusada pelo agente VDI.");
        } catch (IOException e) {
            return "Operação recusada pelo agente VDI.";
        }
    }

    private IllegalStateException resultadoDesconhecido(String recurso) {
        String mensagem = "O agente não confirmou o resultado. Atualize a lista antes de tentar novamente.";
        auditoriaService.registrar(recurso, "OPERACAO_VDI", "RESULTADO_DESCONHECIDO", mensagem);
        return new IllegalStateException(mensagem);
    }

    private boolean testarRdp(String ip) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(ip, 3389), 800);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
