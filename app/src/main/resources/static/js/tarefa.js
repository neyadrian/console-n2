// Acompanha a tarefa pelo identificador até um estado final.
const box = document.getElementById("tarefa");
const url = box.dataset.url;
const TEXTO = { SOLICITADA: "solicitada", EM_EXECUCAO: "em execução", CONCLUIDA: "concluída", FALHA: "falha", RESULTADO_DESCONHECIDO: "resultado desconhecido" };
const CLASSE = { CONCLUIDA: "active", FALHA: "failed", RESULTADO_DESCONHECIDO: "inactive", SOLICITADA: "transition", EM_EXECUCAO: "transition" };

async function atualizar() {
    try {
        const r = await fetch(url, { headers: { Accept: "application/json" } });
        if (r.status === 401) { location.assign(box.dataset.login); return; }
        const t = await r.json();
        const st = document.getElementById("t-status");
        st.className = "status " + (CLASSE[t.status] || "");
        st.textContent = TEXTO[t.status] || t.status;
        document.getElementById("t-antes").textContent = t.estadoAntes || "—";
        document.getElementById("t-depois").textContent = t.estadoDepois || "—";
        document.getElementById("t-duracao").textContent = t.duracaoMs != null ? t.duracaoMs + " ms" : "—";
        document.getElementById("t-msg").textContent = t.mensagem || "—";
        if (t.emAndamento) setTimeout(atualizar, 1000);
    } catch {
        setTimeout(atualizar, 2000);
    }
}
atualizar();
