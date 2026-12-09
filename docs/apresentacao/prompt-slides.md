# Prompt para gerar os slides

Cole o bloco abaixo inteiro em uma ferramenta de slides com IA: Claude, ChatGPT, Gamma, Canva Magic Design ou Google Slides com Gemini. O conteúdo vem do enunciado (§13: apresentação de até 10 min; o professor pediu 3 a 4 slides sobre **evolução**, **tecnologia empregada** e **redes detalhada**) e da documentação do repositório. Os números são medidos e estão em `docs/` e `evidencias/`; não deixe a ferramenta inventar outros.

Antes de usar, troque `<HASH>` pelo hash do commit apresentado (`git rev-parse entrega-final-n2^{commit}`, os 7 primeiros caracteres bastam).

---

```text
Crie uma apresentação de EXATAMENTE 4 slides, em português do Brasil, para a defesa de um
projeto final de Redes de Computadores / Engenharia de Software (IFCE, Prof. Matias). A fala
total é de 9 min 15 s e quase todo o tempo é demonstração ao vivo, então os slides são apoio:
pouco texto, frases curtas, nada de parágrafos. Não invente números nem tecnologias: use só o
que está abaixo.

IDENTIDADE VISUAL
- Tema escuro: fundo #0f1218, cartões #171c25, texto #e9ecf2, texto secundário #919bab.
- Cor de destaque azul #7b9bff; verde #4cc9b0 para "ok/ativo"; âmbar #e3b24f para avisos.
- Fonte Poppins (títulos 600, texto 400). Ícones de linha simples.
- Logo: um ícone de servidor em rack (três unidades empilhadas com LEDs) num quadrado azul
  arredondado, ao lado do texto "Console N2".
- Rodapé discreto em todos os slides: "Console N2 · Ney Adrian · IFCE · github.com/neyadrian/console-n2".
- Diagramas como formas e setas, nunca como lista de texto.

TÍTULO DA APRESENTAÇÃO (no topo do slide 1, pequeno):
"Console N2 – console integrado e serviços de rede"

------------------------------------------------------------------
SLIDE 1 — EVOLUÇÃO DO PROJETO
Título: "Da leitura de status à operação auditada"
Faixa superior com o problema (uma frase):
  "No laboratório do IFCE Campus Acopiara, serviços operados por comandos manuais,
  conhecimento em poucas pessoas e nenhum registro de quem alterou o quê."
Linha do tempo horizontal com 3 marcos:
  1) N1 — nov/2026: painel web lê o estado de Apache, vsftpd, Postfix/Dovecot e OpenSSH por
     SSH; FTP com SHA-256; envio e leitura de e-mail. Console rodava no Ubuntu.
  2) N2 parte 1 — fim de nov/2026: perfis (admin, operador, leitor), auditoria, tarefas;
     primeiros módulos de DNS, DHCP, laboratório virtual e PKI.
  3) N2 final — dez/2026: operação real e verificada, os 4 incrementos completos, HTTPS,
     privilégio mínimo, recuperação independente do SSH, migrações, documentação e evidências.
Abaixo, 4 cartões "Incrementos N2" com ícone:
  DNS (BIND 9) · DHCP (Kea) · Laboratório virtual sob demanda (VirtualBox) ·
  Serviço exclusivo: Autoridade Certificadora (OpenSSL)
Nota pequena: "Cenário de aplicação: laboratório do IFCE Campus Acopiara com desktops
padronizados sob demanda."

------------------------------------------------------------------
SLIDE 2 — TECNOLOGIA EMPREGADA
Título: "Tecnologia e arquitetura"
Lado esquerdo: diagrama de arquitetura em camadas, de cima para baixo, com setas rotuladas:
  [Navegador] --HTTPS 8443, sessão + CSRF--> [Backend Spring Boot 3.2 / Java 17
  (autorização, validação, tarefas, auditoria)] --> [SQLite + Flyway]
  O backend se liga a três canais:
   - "SSH por chave (known_hosts)" --> conta console-exec --> n2-priv (lista fixa de operações root)
   - "HTTP 8090 + token" --> console-agent (sem root, polkit) --> systemctl
   - "HTTP 8095 + token, host-only" --> Agente VDI no Windows --> VBoxManage --> clones
Lado direito: grade de "chips" agrupados:
  Aplicação: Java 17 · Spring Boot 3.2 · Spring Security · Thymeleaf · Chart.js · Bootstrap 5
  Dados: SQLite · Flyway (migrações versionadas)
  Integração: JSch (SSH ed25519) · Commons Net (FTP) · JavaMail (SMTP/IMAP) · Python (agentes)
  Serviços de rede: Apache 2.4 · vsftpd · Postfix · Dovecot · OpenSSH · BIND 9.20 · Kea 2.6 ·
                    OpenSSL 3.5 · XRDP
  Virtualização: VirtualBox 7.2 · clones vinculados · Debian 13 + GNOME
Faixa inferior com 3 princípios em ícones:
  "Sucesso só após confirmação no servidor" · "Privilégio mínimo (painel sem sudo)" ·
  "Toda ação auditada com correlação"

------------------------------------------------------------------
SLIDE 3 — REDES (DETALHADO) — este é o slide mais importante, pode ser o mais denso
Título: "Topologia e serviços de rede"
Diagrama de topologia (ocupa ~60% do slide):
  Caixa grande "Host físico Windows 11 — VirtualBox 7.2 (i5 4C/8T, 32 GB)" contendo:
   - Agente VDI 192.168.56.1:8095
   - Três redes desenhadas como barramentos coloridos:
     * "lab — rede interna 192.168.100.0/24" (azul): Debian-Servidor .10 (estático),
       Ubuntu-Cliente .20 (reserva DHCP), Desktops LAB-* .100–.150 (DHCP)
     * "host-only 192.168.56.0/24" (roxo): Windows .1, Debian .10 — canal painel ↔ agente VDI
     * "NAT 10.0.3.0/24" (cinza): só atualização de pacotes
  Setas de fluxo rotuladas:
     Ubuntu → Debian: HTTPS 8443 (painel) · DNS 53 · DHCP 67 · HTTP/HTTPS 80/443 ·
     FTP 21 · SMTP 25 / IMAP 143
     Ubuntu → Desktop LAB-*: RDP 3389
     Debian → Windows: HTTP 8095 + token (host-only)
Coluna da direita, dois cartões:
  DNS — BIND 9.20
   - Zona direta empresa.test: SOA/NS ns1, MX 10 mail, A site/mail/console → .10
   - Zona reversa 100.168.192.in-addr.arpa (PTR)
   - Consulta e recursão só para 192.168.100.0/24 (não é resolvedor aberto)
   - Painel cria/altera/remove A, CNAME, TXT: valida → named-checkzone → serial → reload → confere
  DHCP — Kea DHCPv4 2.6
   - Escuta só em enp0s3 (rede lab); DHCP do VirtualBox desligado
   - Faixa .100–.150, concessão 3600 s, DNS entregue 192.168.100.10, sem gateway
   - Reserva 08:00:27:77:F8:86 → .20 (Ubuntu)
   - Painel: concessões reais + reservas validadas (kea-dhcp4 -t antes de aplicar)
Linha inferior pequena: "Reserva = regra MAC→IP · Concessão = empréstimo em vigor ·
Remover reserva não derruba concessão ativa".

------------------------------------------------------------------
SLIDE 4 — RESULTADOS, EVIDÊNCIAS E LIMITES
Título: "Resultados medidos"
Três cartões de números grandes, lado a lado:
  1) Laboratório virtual
     "≈ 2 min 20 s" até o desktop pronto (139 s Avançado, 138 s Básico)
     "0,9 s" para responder à solicitação · "1,3 GB" de RAM real por VM em regime
     Perfis: Básico 1 vCPU/2 GiB · Avançado 2 vCPU/4 GiB · cota 1/usuário · capacidade 2
  2) Serviço exclusivo — PKI (experimento HTTP × HTTPS, 11 520 requisições, 0 erros)
     Keep-alive: HTTPS −12 % a −25 % de vazão
     Conexão nova: −50 % a −66 %
     Handshake TLS 1.3 RSA 2048 ≈ 4 ms de CPU (gargalo: 1 vCPU)
  3) Segurança e recuperação
     Painel sem root/sudo; único sudo = n2-priv (lista fixa)
     SSH parado e religado pelo agente independente
     Agente VDI morto durante a clonagem → instância INTERROMPIDA e limpeza segura
Faixa inferior:
  "Repositório: github.com/neyadrian/console-n2 · tag entrega-final-n2 · commit <HASH>"
  "Documentação: requisitos, casos de uso, rastreabilidade, 5 ADRs, testes e evidências em docs/"
  "Limites: um único host de virtualização; uma sessão ativa medida por vez; sem OCSP."
------------------------------------------------------------------

Regras finais:
- Exatamente 4 slides, 16:9.
- No máximo ~45 palavras visíveis por slide, exceto o slide 3, que pode ter mais.
- Sem fotos de banco de imagens; só diagramas, ícones e números.
- Inclua notas do apresentador em cada slide com 2 a 3 frases do que falar.
```

---

## Dicas

- **Gamma / Canva:** cole o prompt e, se ela gerar mais de 4 slides, peça "una em 4 slides conforme o roteiro".
- **Claude ou ChatGPT:** peça "gere como arquivo .pptx" ou "gere em HTML com reveal.js" e confira os números contra este arquivo.
- O diagrama do slide 3 costuma sair errado nas ferramentas automáticas. Se sair, copie a topologia de `docs/infraestrutura.md` (seção "Topologia e fluxos") ou use a figura do documento LaTeX (`docs/latex/`), que tem o diagrama desenhado.
- Ensaie com o cronômetro: os slides 1 a 3 somam ~1 min 40 s no roteiro (`docs/roteiro-apresentacao.md`).
