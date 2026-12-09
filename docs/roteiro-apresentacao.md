# Roteiro da apresentação

**Duração-alvo: 9 min 15 s.** O máximo é 10 e quem passar é penalizado, então sobram 45 s de folga.

O professor pediu três coisas:

1. **Slides (3 a 4 páginas)**, obrigatoriamente sobre:
   - a **evolução** do projeto;
   - a **tecnologia empregada**;
   - a **parte de redes, detalhada**.
2. O **código funcionando ao vivo**.
3. A **documentação no GitHub**.

O enunciado (§13) pede demonstração das novas funcionalidades sem instalar nada na hora. Ele também pede para **iniciar o provisionamento da VM logo no começo** e manter uma instância de apoio pronta caso o tempo estoure. Os slides **apenas apoiam** a demonstração ao vivo, então ficam curtos e o tempo vai para os incrementos, principalmente o laboratório virtual (que vale 3 pontos).

Comparação com a divisão sugerida no §13:

| Conteúdo (§13) | Sugerido | Neste roteiro |
| --- | --- | --- |
| Problema, arquitetura e aplicação no Campus Acopiara | 1 min | 1 min 55 s (inclui disparar a VM e os 3 slides pedidos pelo professor) |
| DNS e DHCP: console e efeito no cliente | 2 min | 1 min 45 s |
| Laboratório virtual: solicitação, perfil, progresso e acesso | 3 min | 2 min 30 s (+ o pedido feito no início) |
| Serviço exclusivo: operação e experimento | 2 min | 1 min 30 s |
| Autorização, auditoria e recuperação | 1 min | 50 s |
| Repositório, documentação, versão e limites | 1 min | 45 s |
| **Total** | 10 min | **9 min 15 s** |

**Slides:** [apresentacao/slides.html](apresentacao/slides.html), com plano B em PDF ([claro](apresentacao/slides-claro.pdf) e [escuro](apresentacao/slides-escuro.pdf)). Passo a passo de cada serviço: [guia-servicos.md](guia-servicos.md).

| Slide | Título | Conteúdo na tela |
| --- | --- | --- |
| 1 | Evolução do projeto | Problema, fases N1 → N2 parte 1 → N2 final; **Tabela 1** (base N1 × incrementos N2) |
| 2 | Tecnologia empregada | Pilha de tecnologias; **Figura 1** (arquitetura e os três canais de execução) |
| 3 | Redes: topologia, endereçamento e serviços | **Figura 2** (três segmentos, interfaces, portas e fluxos); DNS e DHCP com configuração e validação |
| 4 | Resultados medidos | **Figura 3** (vazão HTTP × HTTPS nos 6 cenários); tabela de números da PKI, do laboratório virtual e da recuperação |

**Teclas no HTML:** → / espaço / passador avança, ← volta, **1–4** vai direto ao slide, **T** troca claro/escuro, **N** mostra as notas de fala, **F** tela cheia. Abra pelo repositório clonado: a fonte vem da pasta do projeto e funciona sem internet.

**Qual tema usar:** teste os dois no projetor antes de começar. Sala clara ou projetor fraco → **claro**; sala escura → **escuro**.

---

## 1. Preparação

### Na véspera (ensaio completo, cronometrado)

- [ ] Ligar Debian-Servidor e Ubuntu-Cliente. **Não** ligar a BASE-LINUX-v1: ela fica desligada.
- [ ] No Windows, confirmar que o agente VDI está rodando: `Get-ScheduledTask ConsoleN2-VdiAgent`. Se não estiver, rodar `Start-ScheduledTask ConsoleN2-VdiAgent`.
- [ ] No painel, em **Laboratório virtual**, conferir "Agente online" e **nenhuma** instância cadastrada (as 2 vagas livres).
- [ ] Ensaiar o roteiro inteiro com cronômetro e **excluir** a VM criada no ensaio.
- [ ] Conferir o `git log -1` e a tag `entrega-final-n2` no GitHub (o slide 4 mostra a tag).
- [ ] Abrir `docs/apresentacao/slides.html` no computador da apresentação, testar o passador e as teclas **T** e **F**. Levar os dois PDFs num pendrive.

### 15 minutos antes

1. **Criar a instância de apoio:** como `admin`, pedir um desktop **Básico** e esperar ficar DISPONIVEL (~2 min 20 s). Anotar o IP.
2. **No Ubuntu, deixar abertos:**
   - Firefox na tela de login do painel `https://console.empresa.test:8443`;
   - terminal com os comandos abaixo já digitados no histórico (seta para cima):

     ```bash
     resolvectl query demo.empresa.test
     dig @192.168.100.10 demo.empresa.test A
     networkctl status enp0s3 | grep -iE 'address|dhcp|dns'
     xfreerdp3 /v:<IP-da-instância-de-apoio> /u:vboxuser /p:'<senha>' /cert:ignore
     ```

3. **No Windows, abrir em abas:**
   - painel como `admin` (Visão geral);
   - janela anônima com o painel como `operador`;
   - GitHub do repositório (README);
   - slides.
4. Fechar a interface gráfica do VirtualBox. Com ela aberta, o VirtualBox já falhou uma leitura em teste.
5. Celular no silencioso e cronômetro visível.

---

## 2. Cronograma

| Tempo | Bloco | Mostrar | Duração |
| --- | --- | --- | --- |
| 0:00–0:15 | **Disparar a VM** | Operador pede o desktop **Avançado** (roda ao fundo) | 15 s |
| 0:15–1:55 | **Slides 1 a 3** | Problema + Campus Acopiara + evolução (30 s), tecnologia (25 s), redes (45 s) | 1 min 40 s |
| 1:55–3:40 | **Demo DNS e DHCP** | Criar registro → Ubuntu resolve → remover → NXDOMAIN; concessão real e reserva | 1 min 45 s |
| 3:40–6:10 | **Demo laboratório virtual** | Progresso da tarefa; VM pronta; RDP; `hostnamectl`; atribuído × medido; cota | 2 min 30 s |
| 6:10–7:40 | **Demo PKI + slide 4** | Teste TLS ok × nome errado; resultados medidos (Figura 3) | 1 min 30 s |
| 7:40–8:30 | **Segurança, auditoria e recuperação** | Leitor recusado; auditoria por correlação; SSH religado pelo agente | 50 s |
| 8:30–9:15 | **GitHub e fechamento** | README, `docs/`, tag e hash; limitações | 45 s |

**Se o tempo apertar** (corte para ~6 min): no slide 3 fale só a figura (os quadros de DNS/DHCP você vai demonstrar), pule a reserva DHCP, o renovar da PKI e as notificações. **Nunca corte:** os 3 slides pedidos pelo professor, a VM funcionando com RDP e o GitHub.

---

## 3. Roteiro detalhado com falas

As falas são sugestões: fale com suas palavras, mas mantenha a ordem e o tempo.

### 0:00–0:15 · Disparar a VM

**Ação:** na aba do `operador`, abra **Laboratório virtual**, escolha **Avançado · 2 vCPUs e 4 GiB** e clique em **Solicitar** e **OK**.

> "Antes de começar, já vou pedir um desktop virtual pelo painel, porque ele leva uns dois minutos para ficar pronto. Ele vai sendo criado enquanto eu apresento."

A linha aparece em EM_CRIACAO. Volte para os slides.

### 0:15–1:55 · Slides

Fale pouco em cada slide: o detalhe aparece na demonstração.

**Slide 1: Evolução do projeto (≈ 30 s)**

*Na tela: quatro tópicos à esquerda e a Tabela 1 à direita.* Abra com o problema e a aplicação no campus e termine apontando as linhas marcadas como **novo** na tabela.

> "O problema é o do nosso laboratório aqui no IFCE Campus Acopiara: Apache, FTP, e-mail e SSH administrados por comando manual, com o conhecimento concentrado em poucas pessoas e sem registro de quem mudou o quê.
> E a aplicação proposta é no mesmo laboratório: um servidor potente fornecendo desktops padronizados sob demanda para estações leves. O protótipo valida isso num único host.
> *(apontando a tabela)* Da N1 para a N2 o painel foi para o Debian com HTTPS, perdeu o sudo irrestrito, e entraram os quatro incrementos: DNS, DHCP, laboratório virtual e, como serviço exclusivo, uma autoridade certificadora."

**Slide 2: Tecnologia empregada (≈ 25 s)**

*Na tela: a pilha à esquerda e a Figura 1 à direita.* Não leia a pilha; fale a figura.

> "Java 17 com Spring Boot, Thymeleaf e SQLite com Flyway; agentes em Python.
> *(Figura 1)* O navegador só fala com o painel por HTTPS. O painel autoriza, valida, executa, confere e audita, sem sudo. Quem executa são três canais com credencial própria: SSH restrito ao n2-priv, o agente de serviços na 8090, que religa o SSH, e o agente do Windows na 8095, que clona as VMs."

**Slide 3: Redes: topologia, endereçamento e serviços (≈ 45 s)**: é o slide mais importante para o professor.

*Na tela: a Figura 2 em cima e os quadros de DNS e DHCP embaixo.* Siga a figura de cima para baixo: host-only (roxa), Debian, NAT, rede lab (azul), clientes.

> "São três segmentos.
> - Em roxo, a **host-only** 192.168.56.0/24, entre o Windows e o Debian: por ela o painel chama o agente do VirtualBox, com token.
> - O **Debian** tem três interfaces: enp0s3 na rede lab com o .10 fixo, enp0s9 na host-only e enp0s8 na **NAT**, que só serve para atualizar pacotes.
> - Em azul, a **rede lab** 192.168.100.0/24: o Ubuntu recebe o .20 por reserva, e os desktops virtuais pegam IP da faixa .100 a .150 e são acessados por RDP na 3389.
>
> *(quadros de baixo)* O BIND só responde para a rede lab, então não é resolvedor aberto. O Kea escuta só na enp0s3 e não anuncia gateway. Toda alteração passa pelo validador oficial antes de aplicar e é conferida depois. É o que eu vou mostrar agora."

### 1:55–3:40 · Demo DNS e DHCP

**Ação (painel como operador, aba DNS):**

1. Preencha Nome na zona = `demo`, Tipo = `A`, Valor = `192.168.100.10` e clique em **Aplicar registro**.
   > "O painel valida o nome e o IP, gera a zona com serial novo, valida com named-checkzone e confere o serial que o BIND responde."
2. No **Ubuntu**, rode `resolvectl query demo.empresa.test`, que retorna `192.168.100.10`.
   > "Aqui é o resolvedor normal do Ubuntu, que recebeu o DNS pelo DHCP. Não há nada no /etc/hosts."
3. No painel, clique em **Remover** na linha `demo`. No Ubuntu, `dig @192.168.100.10 demo.empresa.test A` mostra `status: NXDOMAIN`.

**Ação (aba DHCP):**

4. Mostre a tabela **Concessões do Kea**: o Ubuntu `.20` com MAC e validade, e o desktop que está sendo criado com IP da faixa `.10x`.
   > "Reserva é a regra MAC→IP, concessão é o empréstimo em vigor. Remover uma reserva não derruba a concessão ativa: o cliente mantém o IP até renovar."
5. *(Opcional, se houver tempo)* Tentar reservar `192.168.100.20` para outro MAC: recusado por conflito.

### 3:40–6:10 · Demo laboratório virtual

**Ação:** volte à aba **Laboratório virtual** do operador. A VM pedida no início deve estar DISPONIVEL.

> "Eu pedi o perfil Avançado, 2 vCPUs e 4 GiB. Antes de clonar, o painel conferiu a cota do usuário e reservou a capacidade do host. Ela passou por EM_CRIACAO e INICIANDO. Só ficou disponível depois que o Kea deu o IP e a porta do RDP respondeu, porque VM ligada não é desktop pronto."

0. Clique no identificador da tarefa (ou abra a Auditoria filtrando pela correlação) para mostrar o **progresso**: solicitação, clonagem, início e prontidão, cada um com horário.

1. No **Ubuntu**, rode o `xfreerdp3` com o IP mostrado. Abre o desktop GNOME.
2. No terminal do desktop remoto: `hostnamectl; nproc; free -h`.
   > "O hostname é o da instância, não o do Ubuntu. Cada clone gera no primeiro boot hostname, machine-id e chaves SSH próprios. São 2 vCPUs e quase 4 GiB, que é o perfil Avançado."
3. Volte ao painel e mostre a coluna **Recursos: atribuído × medido**.
   > "À esquerda, o que foi reservado; à direita, o que o VirtualBox mede de verdade: CPU no host, memória no host e no convidado. A reserva usa o pior caso, mas o consumo real em regime ficou em 1,3 GB por VM."
4. Peça outro desktop com o mesmo operador: **recusado pela cota** (1 por usuário).

**Plano B:** se a VM nova não estiver pronta, mostre o estado real dela (INICIANDO) e faça o RDP na **instância de apoio** do admin.

### 6:10–7:40 · Demo PKI e slide 4

**Ação (painel, aba Certificados):**

1. **Testar cadeia TLS** com `site.empresa.test` e `443 · Apache`: `Verify return code: 0 (ok)`.
2. Mesmo host com `8443 · painel`: `62 (hostname mismatch)`.
   > "O teste confere cadeia, nome e lista de revogação. Aqui o certificado é válido, mas é de outro nome, então o cliente recusa."
3. *(Se houver tempo)* **Renovar** o certificado do site: sai um novo serial, o antigo vai para a CRL e o Apache é recarregado.

**Slide 4: Resultados medidos (≈ 45 s)**

*Na tela: a Figura 3 (barras azuis = HTTP, laranja = HTTPS) e a tabela de números à direita.* Aponte primeiro um par **keep-alive** e depois um par **nova**.

> "Este é o experimento do serviço exclusivo: o mesmo site servido por HTTP e por HTTPS com o certificado da minha CA, com 1, 4 e 16 clientes, 11 520 requisições e nenhum erro.
> *(par keep-alive)* Reaproveitando a conexão, o HTTPS perde de 12 a 25 % de vazão.
> *(par nova)* Abrindo conexão nova a cada requisição, a perda chega a 66 %, porque o handshake TLS 1.3 custa uns 4 ms de CPU numa VM de uma vCPU. A conclusão prática é manter keep-alive ligado.
> *(tabela)* No laboratório virtual, o pedido é aceito em 0,9 s e o desktop fica pronto em cerca de 2 minutos e 20 segundos, com 1,3 GB de RAM real por VM. E a recuperação foi testada: o SSH parado é religado pelo agente, e uma queda do agente no meio da clonagem termina numa limpeza segura."

### 7:40–8:30 · Segurança, auditoria e recuperação

1. Em uma janela anônima, entre como `leitor` e tente **Reiniciar** em Serviços: não há botão, e um POST direto recebe acesso negado.
   > "A permissão é conferida no backend a cada requisição. Esconder botão não é controle de acesso."
2. Como `admin`, abra **Auditoria** e filtre Resultado = `RECUSADO`: a tentativa do leitor aparece. Depois busque pela correlação da VM criada: solicitação, provisionamento e transições juntos.
3. Mostre o **sino** de notificações.
4. Fala sobre privilégio mínimo:
   > "O painel roda como uma conta sem sudo. O SSH dele só pode executar como root um programa, o n2-priv, com uma lista fixa de operações que revalida cada argumento."
5. Evidência de recuperação (fala, sem parar o SSH ao vivo):
   > "A recuperação foi testada: parei o SSH pelo painel, a coleta virou 'desconhecido' depois de três ciclos e o agente independente religou o serviço. O registro está em evidencias/ssh-recuperacao.txt."

### 8:30–9:15 · GitHub e fechamento

**Ação:** aba do GitHub.

1. Mostre o README: problema, funcionalidades, arquitetura, como rodar. Abra `docs/` (requisitos, rastreabilidade, testes, ADRs) e `evidencias/`.
2. Mostre a tag `entrega-final-n2` e o hash do commit, e a licença MIT no fim do README.
   > "Tudo o que mostrei está no repositório, com requisitos ligados a componente, teste e evidência, cinco registros de decisão, instalação reproduzível e nenhum segredo versionado."
3. Limitações, com honestidade:
   > "É um único host de virtualização, então não comprova alta disponibilidade nem uma turma inteira. Testei uma sessão ativa por vez. A capacidade está configurada em 2 pelo limite de RAM medido."
4. Encerramento:
   > "Obrigado. Fico à disposição para perguntas."

**Depois:** excluir a VM criada na apresentação e a instância de apoio, para liberar as vagas.

---

## 4. Plano B (problemas na hora)

| Problema | O que fazer |
| --- | --- |
| VM nova não ficou pronta | Mostrar o estado real (EM_CRIACAO/INICIANDO) e usar a instância de apoio |
| Painel mostra "Agente offline" | No Windows, `Start-ScheduledTask ConsoleN2-VdiAgent`; contar que a reconciliação está testada em `evidencias/vdi/interrupcao-agente.txt` |
| "Limite de instâncias cadastradas" | Excluir a instância de apoio (o host comporta 2 cadastradas) |
| Ubuntu não resolve o nome | `resolvectl flush-caches` e repetir; ou usar `dig @192.168.100.10` |
| RDP pede senha e falha | Passar a senha no comando com `/p:` (a caixa de login do XRDP altera a senha) |
| Painel lento logo após ligar o Debian | A JVM leva ~25 s para subir com 1 vCPU; ligar o Debian com antecedência |
| Firefox reclama do certificado | O Ubuntu já confia na CA; se for outra máquina, importar `http://192.168.100.10/pki/ca-root.crt` |

---

## 5. Perguntas prováveis e respostas

**Arquitetura e escolhas**

1. **Por que Spring Boot e SQLite, e não PostgreSQL?**
   O painel tem poucos usuários e roda numa VM de 2 GiB e 1 vCPU. O SQLite não precisa de outro serviço, o backup é copiar um arquivo, e o Flyway versiona o esquema. O PostgreSQL gastaria ~100 MiB a mais numa VM já em 70 % de RAM (ADR 0005).

2. **Por que três canais (SSH, agente do Debian, agente do Windows)?**
   Cada um tem um papel:
   - O SSH lê métricas e aplica configuração validada.
   - O agente do Debian só inicia, para e reinicia serviços. Ele existe para religar o SSH, porque se tudo dependesse de SSH, pará-lo cortaria o próprio canal.
   - O agente do Windows existe porque as VMs rodam no host físico, não no Debian (ADR 0001 e 0003).

3. **Onde fica a fila de tarefas?**
   Na própria tabela `tarefas` do banco, com os estados SOLICITADA, EM_EXECUCAO, CONCLUIDA, FALHA e RESULTADO_DESCONHECIDO. Ao reiniciar, o backend reconcilia o que ficou pendente consultando o estado real; ele nunca repete uma operação às cegas.

4. **O que é "resultado desconhecido"?**
   É quando o agente não respondeu a tempo. A operação pode ou não ter acontecido. O painel não declara sucesso nem falha: consulta o estado real e reconcilia.

**Redes**

5. **Por que o Debian não é gateway no DHCP?**
   Ele não está configurado para rotear, e a comunicação interna não precisa de gateway (o enunciado pede isso). A saída para a internet é só pela NAT de cada VM, para atualizar pacotes.

6. **Como você garante que o DHCP não vaza para outras redes?**
   O Kea escuta só na `enp0s3` (rede interna `lab`). A host-only está com o DHCP do VirtualBox desligado, e a rede `lab` não tem servidor do hipervisor. O Kea é o único servidor do segmento.

7. **O DNS é um resolvedor aberto?**
   Não. `allow-query` e `allow-recursion` estão limitados à ACL da rede do laboratório, e ele escuta só no loopback e no `.10`.

8. **Qual a diferença entre reserva, concessão e renovação?**
   - A reserva é a regra (este MAC recebe este IP).
   - A concessão é o empréstimo em vigor, com validade de 1 h.
   - A renovação é o cliente estendendo o empréstimo.

   Apagar a reserva não tira o IP de quem já tem concessão.

9. **Por que uma rede host-only separada para o agente VDI?**
   A rede interna `lab` do VirtualBox não alcança o host Windows. A host-only liga o Debian ao host sem passar pela rede física, e o agente só aceita conexões vindas do `192.168.56.10`, com token.

10. **Como o Ubuntu passou de IP fixo para DHCP sem perder acesso?**
    Pelo Netplan, com backup da configuração anterior e acesso pelo console da VM. A reversão é restaurar o backup e rodar `netplan apply` (documentado em infraestrutura.md).

**Laboratório virtual**

11. **O desktop roda no Ubuntu ou no servidor?**
    No servidor (o host físico, no VirtualBox). O Ubuntu só transmite teclado e mouse e mostra a tela por RDP.

12. **O que impede dois clones iguais ou duas VMs com o mesmo pedido?**
    O pedido carrega uma chave única. A reserva é feita num bloco sincronizado que confere chave, cota e capacidade antes de gravar. Reenviar o formulário devolve a mesma instância.

13. **E se o agente cair no meio da clonagem?**
    Foi testado. Quando o agente volta, marca o cadastro como INTERROMPIDA. A exclusão remove só o clone parcial daquela operação, e a base e as outras VMs nunca são tocadas.

14. **Como cada clone ganha identidade própria?**
    O VirtualBox gera UUID e MAC novos. O agente grava o nome da instância numa propriedade do convidado, e um serviço da imagem-base (`n2-identidade`) aplica no 1º boot o hostname, um novo `machine-id` e novas chaves SSH e RDP.

15. **Por que a capacidade é 2?**
    Medi: o host tem 32,5 GB de RAM, e o Windows mais as VMs fixas usam ~19,6 GB. Sobram ~12,9 GB; com margem de 2 GB cabem duas Avançado (4 GiB cada). A reserva usa o valor atribuído (pior caso), não o consumo médio.

16. **O desktop é persistente?**
    Sim, enquanto a instância existir. Excluir apaga o disco dela. Uma nova versão da base vale só para novos clones.

**Serviço exclusivo**

17. **Por que uma CA conta como serviço de rede?**
    É a categoria 16 do enunciado, validada em aula. O serviço é o ciclo de vida dos certificados (emitir, renovar, revogar, publicar a CRL) e a verificação de confiança do cliente. O HTTPS do painel é consequência, não o serviço.

18. **Como o cliente sabe que um certificado foi revogado?**
    Pela CRL publicada em `http://192.168.100.10/pki/`. O teste do painel usa `-crl_check`. Sem a CRL, o revogado ainda seria aceito (mostrado em `evidencias/pki/falha-2-revogado.txt`). OCSP não foi implementado.

19. **O que o experimento mostrou?**
    O custo do HTTPS está no handshake (~4 ms de CPU). Com keep-alive a perda é de 12–25 %; com conexão nova por requisição é de 50–66 %, e há um teto de vazão.

**Segurança**

20. **O painel roda como root?**
    Não. Roda como `console-n2`, sem shell e sem sudo. O SSH entra como `console-exec`, cujo único comando como root é o `n2-priv`, com uma lista fixa de operações e argumentos revalidados. `sudo bash` é negado (`evidencias/sudo-restrito.txt`).

21. **Como evita injeção de comandos?**
    Serviços, ações e parâmetros vêm de listas fechadas, validados no painel e de novo no agente ou no `n2-priv`. Os processos são chamados com lista de argumentos, sem concatenar texto do usuário em shell. As consultas ao banco são parametrizadas e toda saída é codificada.

22. **A auditoria pode ser apagada?**
    Pelo painel, não: não há rota de edição nem exclusão, e as colunas são imutáveis no código. Quem tem acesso root ao Debian consegue alterar o arquivo do banco; por isso a exportação CSV serve de cópia externa.

23. **Onde ficam as senhas?**
    - As senhas dos usuários ficam no banco, só como hash BCrypt.
    - Os segredos dos serviços ficam em `/etc/console-n2/console.env`, com permissão 0640, fora do Git.
    - O token do agente VDI fica no perfil do usuário Windows.

    Senhas antigas que estavam no histórico do Git foram trocadas.

**Engenharia**

24. **Como outra pessoa instala?**
    1. Clona o repositório.
    2. Roda `mvnw package`.
    3. Copia o JAR e `infra/debian` para o Debian.
    4. Executa `instalar.sh`, que é idempotente: cria as contas técnicas, chaves, certificado e unidades, e migra o banco.

    O passo a passo, com máquina e usuário de cada comando, está em implantacao.md.

25. **E se a versão nova der problema?**
    O `instalar.sh` guarda o JAR e o banco anteriores com carimbo de data. Voltar é restaurar os dois. As migrações até agora só acrescentam colunas, e o JAR anterior foi testado sobre o banco migrado (`evidencias/rollback-banco.txt`).

26. **Quantas sessões VDI você testou?**
    Uma sessão ativa por vez, com os perfis Básico e Avançado medidos em sequência. O limite foi verificado pela recusa do agente quando já havia 2 instâncias cadastradas. Duas sessões ativas simultâneas não foram medidas, e isso está registrado como limite.

27. **As VMs estão no repositório?**
    Não, de propósito. Os discos somam dezenas de GB (o GitHub recusa arquivos acima de 100 MB) e contêm segredos: a chave privada da CA, chaves SSH, tokens e senhas. O repositório guarda o que é necessário para **reconstruir** o ambiente: scripts, unidades e agentes em `infra/` (incluindo o serviço que dá identidade aos clones) e, em `infraestrutura.md` e `implantacao.md`, a configuração de DNS e DHCP e o passo a passo de montagem das VMs.
