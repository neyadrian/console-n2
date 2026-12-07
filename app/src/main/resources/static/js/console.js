// Confirmação de ações (servidor, serviço e consequência no texto) e chave de idempotência por formulário.
function novaChave() {
    const b = new Uint8Array(16);
    crypto.getRandomValues(b);
    return Array.from(b, x => x.toString(16).padStart(2, "0")).join("").replace(/^(.{8})(.{4})(.{4})(.{4})/, "$1-$2-$3-$4-");
}

document.addEventListener("submit", event => {
    const form = event.target;
    const action = event.submitter?.dataset.confirm || form.dataset.confirm;
    if (action && !window.confirm(action)) {
        event.preventDefault();
        return;
    }
    const chave = form.querySelector("input[name=chave]");
    if (chave && !chave.value) chave.value = novaChave(); // reenviar o mesmo formulário reutiliza a chave
    form.querySelectorAll("button[type=submit], button:not([type])").forEach(b => {
        setTimeout(() => { b.disabled = true; }, 0); // evita duplo clique; o valor do botão já foi enviado
    });
});

// Telas com operações longas (VDI): recarrega enquanto houver linha em andamento.
document.addEventListener("DOMContentLoaded", () => {
    const emAndamento = document.querySelector("tr[data-estado='EM_CRIACAO'], tr[data-estado='INICIANDO']");
    if (emAndamento && !document.querySelector("form[data-confirm] select:focus")) {
        setTimeout(() => location.reload(), 10000);
    }
});

// E-mail: ao responder, o cursor fica no topo, acima da mensagem citada.
document.addEventListener("DOMContentLoaded", () => {
    const resposta = document.querySelector("textarea[data-resposta]");
    if (resposta) {
        resposta.focus({ preventScroll: false });
        resposta.setSelectionRange(0, 0);
        resposta.scrollTop = 0;
    }
});
