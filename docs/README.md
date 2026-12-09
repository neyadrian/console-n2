# Documentação do Console N2

Documentação de engenharia do console de administração de serviços (Projeto Final N2, Engenharia de Software / Redes de Computadores II, IFCE). Descreve o sistema que está implantado nas VMs do laboratório; pendências e limitações estão marcadas em cada documento.

| Documento | Conteúdo | Seção do enunciado |
| --- | --- | --- |
| [requisitos.md](requisitos.md) | Visão, escopo, restrições, requisitos funcionais e não funcionais com critério de aceitação e situação | 9.1 |
| [casos-de-uso.md](casos-de-uso.md) | Casos de uso dos quatro incrementos, auditoria e recuperação | 9.1 |
| [rastreabilidade.md](rastreabilidade.md) | Requisito → componente → teste → evidência → versão | 9.1 |
| [infraestrutura.md](infraestrutura.md) | VMs, endereçamento, topologia, portas, dependências, migração DHCP/DNS e reversão | 9.2 |
| [arquitetura.md](arquitetura.md) | Componentes, implantação, fronteiras de confiança, modelo de dados, migrações, organização do código | 9.3, 9.4 |
| [api.md](api.md) | Rotas do painel, API JSON, contratos dos agentes Debian e Windows, camada SSH | 9.3 |
| [seguranca.md](seguranca.md) | Matriz de permissões, sessão, segredos, auditoria, retenção e limites | 7, 9.3 |
| [implantacao.md](implantacao.md) | Instalação a partir de clone limpo, atualização, backup e retorno de versão | 9.4, 9.5 |
| [operacao.md](operacao.md) | Manual operacional: iniciar/parar, logs, diagnóstico, restauração, recuperação de acesso | 9.5 |
| [testes.md](testes.md) | Plano e resultados dos testes com evidências | 9.5 |
| [servico-exclusivo-pki.md](servico-exclusivo-pki.md) | Registro do serviço exclusivo (autoridade certificadora) e experimento | 8.4, 8.5 |
| [adr/](adr/) | Registros de decisão arquitetural | 9.3 |
| [guia-servicos.md](guia-servicos.md) | Guia de todos os serviços do painel, com um exemplo passo a passo e a verificação de cada um | 9.5 |
| [roteiro-apresentacao.md](roteiro-apresentacao.md) | Roteiro cronometrado da apresentação, plano B e perguntas prováveis com respostas | 13 |
| [apresentacao/slides.html](apresentacao/slides.html) | Os 4 slides (evolução, tecnologia, redes, resultados), tema claro e escuro; PDFs em `slides-claro.pdf` e `slides-escuro.pdf` | 13 |
| [apresentacao/prompt-slides.md](apresentacao/prompt-slides.md) | Prompt usado para gerar os slides em outra ferramenta | 13 |
| [latex/](latex/README.md) | Toda a documentação em um documento único (LaTeX + PDF compilado) | 9 |
| [historico/auditoria-dez-2026.md](historico/auditoria-dez-2026.md) | Diário da auditoria inicial (04/12) e das etapas de implantação de 05/12; registro histórico, não lista de pendências atual | 9.5 |

Evidências (capturas, saídas de comandos, CSV do experimento) ficam em [`../evidencias`](../evidencias). Scripts de instalação e unidades ficam em [`../infra`](../infra).

## Convenções

- **Máquinas:** Windows (host físico, `192.168.56.1`), Debian-Servidor (`192.168.100.10` na rede `lab`, `192.168.56.10` na host-only), Ubuntu-Cliente (`192.168.100.20`).
- **Usuários técnicos:** `console-n2` (executa o painel; sem shell, sem sudo), `console-exec` (conta SSH do backend; sudo só para o `n2-priv`), `console-agent` (agente de serviços, sem shell), `vboxuser` (administrador humano), conta Windows dona do VirtualBox (agente VDI).
- Comandos indicam sempre em qual máquina e com qual usuário rodam.
- Nenhum documento contém senha, token ou chave. Onde um valor é necessário, aparece como `<valor>` ou é lido de `/etc/console-n2/console.env`.
