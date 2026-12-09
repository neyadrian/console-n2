# Bibliotecas de terceiros servidas localmente

O painel roda na rede isolada do laboratório, então nenhum recurso da interface é buscado na internet (enunciado da N2 Parte 1, §6). Arquivos copiados sem alteração das distribuições oficiais, exceto a remoção da linha `sourceMappingURL`.

| Pasta | Biblioteca | Versão | Licença | Origem |
| --- | --- | --- | --- | --- |
| `bootstrap-5.3.2/` | Bootstrap (CSS e JS com Popper) | 5.3.2 | MIT | `npm/bootstrap@5.3.2/dist/` |
| `bootstrap-icons-1.10.5/` | Bootstrap Icons (CSS e fontes) | 1.10.5 | MIT | `npm/bootstrap-icons@1.10.5/font/` |
| `chartjs-4.4.8/` | Chart.js (UMD) | 4.4.8 | MIT | `npm/chart.js@4.4.8/dist/` |

Para atualizar uma biblioteca, baixe a nova versão para uma pasta com o número da versão e troque o caminho nos templates (`fragments/chrome.html`, `dashboard.html`, `arquivos.html`).
