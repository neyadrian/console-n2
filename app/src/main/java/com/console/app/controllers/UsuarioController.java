package com.console.app.controllers;

import com.console.app.services.UsuarioService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** Gestão de usuários e permissões: somente ADMINISTRADOR (regra em SecurityConfig e no serviço). */
@Controller
@RequestMapping("/usuarios")
public class UsuarioController {

    private final UsuarioService usuarioService;

    public UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @GetMapping
    public String listar(Model model) {
        model.addAttribute("usuarios", usuarioService.listar());
        model.addAttribute("perfis", UsuarioService.PERFIS);
        model.addAttribute("caixas", UsuarioService.CAIXAS);
        return "usuarios";
    }

    @PostMapping("/criar")
    public String criar(@RequestParam String username, @RequestParam String senha, @RequestParam String perfil,
                        @RequestParam(required = false) List<String> caixas, RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("mensagemSucesso", usuarioService.criar(username, senha, perfil, caixas));
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("mensagemErro", e.getMessage());
        }
        return "redirect:/usuarios";
    }

    @PostMapping("/{id}/atualizar")
    public String atualizar(@PathVariable Long id, @RequestParam String perfil,
                            @RequestParam(required = false) List<String> caixas,
                            @RequestParam(defaultValue = "false") boolean ativo,
                            Authentication auth, RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("mensagemSucesso", usuarioService.atualizar(id, perfil, caixas, ativo, auth.getName()));
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("mensagemErro", e.getMessage());
        }
        return "redirect:/usuarios";
    }

    @PostMapping("/{id}/senha")
    public String senha(@PathVariable Long id, @RequestParam String senha, RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("mensagemSucesso", usuarioService.redefinirSenha(id, senha));
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("mensagemErro", e.getMessage());
        }
        return "redirect:/usuarios";
    }
}
