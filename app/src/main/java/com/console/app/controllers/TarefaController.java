package com.console.app.controllers;

import com.console.app.models.TarefaOperacao;
import com.console.app.services.TarefaService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.LinkedHashMap;
import java.util.Map;

@Controller
public class TarefaController {

    private final TarefaService tarefaService;

    public TarefaController(TarefaService tarefaService) {
        this.tarefaService = tarefaService;
    }

    @GetMapping("/tarefas")
    public String lista(Model model) {
        model.addAttribute("tarefas", tarefaService.recentes());
        return "tarefas";
    }

    @GetMapping("/tarefas/{id}")
    public String detalhe(@PathVariable Long id, Model model) {
        model.addAttribute("t", tarefaService.obter(id));
        return "tarefa";
    }

    /** Acompanhamento por identificador (polling da tela da tarefa). */
    @GetMapping("/api/tarefas/{id}")
    @ResponseBody
    public Map<String, Object> estado(@PathVariable Long id) {
        TarefaOperacao t = tarefaService.obter(id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("alvo", t.getAlvo());
        m.put("acao", t.getAcao());
        m.put("status", t.getStatus());
        m.put("emAndamento", t.emAndamento());
        m.put("estadoAntes", t.getEstadoAntes());
        m.put("estadoDepois", t.getEstadoDepois());
        m.put("duracaoMs", t.getDuracaoMs());
        m.put("mensagem", t.getMensagemRetorno());
        return m;
    }
}
