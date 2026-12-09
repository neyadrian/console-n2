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

### Onde cada coisa acontece

| Máquina | O que fica aberto | Usado nos blocos |
| --- | --- | --- |
| **Windows** (host, projetado) | Slides; Firefox/Edge com o painel como `admin`; janela anônima com o painel como `operador`; GitHub; um PowerShell com os comandos de socorro da VM | Todos |
| **Ubuntu-Cliente** (janela do VirtualBox, em tela cheia quando for usar) | Terminal com os comandos no histórico | DNS, DHCP, RDP |
| **Debian-Servidor** | Nada aberto: só precisa estar ligado | — |

Troca de janela: **Alt+Tab** no Windows. Para sair da tela cheia do Ubuntu, **Ctrl direito + F**.

---

## 1. Preparação

### Na véspera (ensaio completo, cronometrado)

- [ ] Ligar Debian-Servidor e Ubuntu-Cliente. **Não** ligar a BASE-LINUX-v1: ela fica desligada.
- [ ] No Windows, confirmar que o agente VDI está rodando: `Get-ScheduledTask ConsoleN2-VdiAgent` (Estado `Running`). Se não estiver, `Start-ScheduledTask ConsoleN2-VdiAgent`.
- [ ] No painel, em **Laboratório virtual**, conferir **Agente Windows** online e **Instâncias em uso** 0 de 2.
- [ ] Ensaiar o roteiro inteiro com cronômetro, **anotando quanto tempo a VM Avançado levou** até DISPONIVEL. O normal é ~2 min 20 s. Se travar, use o socorro da seção 4.1 e anote que precisou.
- [ ] Ao fim do ensaio, **Excluir** todas as instâncias criadas (Laboratório virtual › Operações › Excluir).
- [ ] Conferir o `git log -1` e a tag `entrega-final-n2` no GitHub (o slide 4 mostra a tag).
- [ ] Abrir `docs/apresentacao/slides.html` no computador da apresentação, testar o passador e as teclas **T** e **F**. Levar os dois PDFs num pendrive.

### 20 minutos antes

1. **Ligar as VMs fixas** (Debian primeiro, depois o Ubuntu) se ainda não estiverem ligadas. O painel leva ~25 s para responder depois que o Debian sobe.
2. **Verificação rápida no PowerShell do Windows:**

   ```powershell
   Get-ScheduledTask ConsoleN2-VdiAgent | Select-Object State
   & "C:\Program Files\Oracle\VirtualBox\VBoxManage.exe" list runningvms
   ```

   Deve aparecer `Running`, e só `Debian-Servidor` e `Ubuntu-Cliente` na lista.
3. **Criar a instância de apoio:** no painel como `admin`, **Laboratório virtual** › perfil **Básico · 1 vCPU e 2 GiB de RAM** › **Solicitar**. Esperar ficar **DISPONIVEL** (~2 min 20 s) e anotar o IP (normalmente `192.168.100.100`). Se em 4 min ela continuar em INICIANDO, use o socorro da seção 4.1 com o nome dela.
4. **Testar o RDP da instância de apoio** no Ubuntu (abre o GNOME? então fecha a janela). Assim o comando já fica no histórico com o IP certo.
5. **No Ubuntu, deixar o terminal aberto** com os comandos já digitados uma vez (para achar com a seta para cima):

   ```bash
   resolvectl query demo.empresa.test
   dig @192.168.100.10 demo.empresa.test A
   xfreerdp3 /v:<IP-da-instância-de-apoio> /u:vboxuser /p:'<senha>' /cert:ignore
   ```

   Rode `resolvectl query demo.empresa.test` uma vez **antes** de criar o registro: ele deve falhar. Depois `resolvectl flush-caches`, para não ficar resposta negativa guardada.
6. **No Windows, abrir em abas/janelas:**
   - painel como `admin` na **Visão geral**;
   - janela anônima com o painel como `operador`, já na página **Laboratório virtual**;
   - GitHub do repositório (README);
   - slides em tela cheia (**F**) no slide 1;
   - PowerShell com o bloco de socorro da seção 4.1 já colado (sem apertar Enter).
7. Fechar a interface gráfica do VirtualBox. Com ela aberta, o VirtualBox já falhou uma leitura em teste.
8. Celular no silencioso e cronômetro visível.

**Estado esperado ao começar:** Instâncias em uso 1 de 2 (a de apoio, do `admin`), o `operador` sem nenhuma instância.

---

## 2. Cronograma

| Tempo | Bloco | Mostrar | Duração |
| --- | --- | --- | --- |
| 0:00–0:15 | **Disparar a VM** | Operador pede o desktop **Avançado** (roda ao fundo) | 15 s |
| 0:15–1:55 | **Slides 1 a 3** | Problema + Campus Acopiara + evolução (30 s), tecnologia (25 s), redes (45 s) | 1 min 40 s |
| 1:55–3:40 | **Demo DNS e DHCP** | Criar registro → Ubuntu resolve → remover → NXDOMAIN; concessão real e reserva. **Checagem da VM** na tabela de concessões | 1 min 45 s |
| 3:40–6:10 | **Demo laboratório virtual** | Progresso na auditoria; VM pronta; RDP; `hostnamectl`; atribuído × medido; cota | 2 min 30 s |
| 6:10–7:40 | **Demo PKI + slide 4** | Teste TLS ok × nome errado; resultados medidos (Figura 3) | 1 min 30 s |
| 7:40–8:30 | **Segurança, auditoria e recuperação** | Leitor recusado; auditoria por correlação; SSH religado pelo agente | 50 s |
| 8:30–9:15 | **GitHub e fechamento** | README, `docs/`, tag e hash; limitações | 45 s |

**Marcos do cronômetro:** 1:55 terminou o slide 3 · 3:40 saiu do DHCP · 6:10 começou a PKI · 8:30 está no GitHub. Se atrasou mais de 30 s num marco, aplique os cortes abaixo.

**Se o tempo apertar** (corte para ~6 min): no slide 3 fale só a figura (os quadros de DNS/DHCP você vai demonstrar), pule a reserva DHCP, o renovar da PKI e as notificações. **Nunca corte:** os 3 slides pedidos pelo professor, a VM funcionando com RDP e o GitHub.

---

## 3. Roteiro detalhado com falas

As falas são sugestões: fale com suas palavras, mas mantenha a ordem e o tempo. Em cada bloco: **Ação** é o que você faz, **Na tela** é o que deve aparecer, **Se der errado** é a saída rápida.

### 0:00–0:15 · Disparar a VM

**Ação:**

1. Alt+Tab para a janela anônima do `operador` (já em **Laboratório virtual**).
2. Em **Solicitar desktop**, escolha **Avançado · 2 vCPUs e 4 GiB de RAM**.
3. Clique em **Solicitar** e confirme com **OK**.

**Na tela:** uma linha nova `LAB-OPERADOR-xxxxxx` em **EM_CRIACAO**; em ~8 s ela passa para **INICIANDO**. Olhe o nome e guarde os 6 últimos caracteres (servem no socorro e na auditoria).

> "Antes de começar, já vou pedir um desktop virtual pelo painel, porque ele leva uns dois minutos para ficar pronto. Ele vai sendo criado enquanto eu apresento."

Alt+Tab de volta para os slides. **Não espere** a linha mudar.

**Se der errado:** "Agente offline" ou erro ao solicitar → siga para os slides e, no bloco VDI, use a instância de apoio (seção 4).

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

**Transição:** saia da tela cheia (**F** ou Esc) e Alt+Tab para o painel do `operador`.

### 1:55–3:40 · Demo DNS e DHCP

**Ação (painel como operador, menu DNS):**

1. Em **Criar ou atualizar registro**, preencha **Nome na zona** = `demo`, **Tipo** = `A`, **Valor** = `192.168.100.10` e clique em **Aplicar registro**.
   - **Na tela:** mensagem de sucesso, a linha `demo.empresa.test` em **Registros** e o **Serial da zona** maior que antes.
   > "O painel valida o nome e o IP, gera a zona com serial novo, valida com named-checkzone e confere o serial que o BIND responde."
2. Vá ao **Ubuntu** (Alt+Tab para a janela do VirtualBox) e rode `resolvectl query demo.empresa.test`.
   - **Na tela:** `demo.empresa.test: 192.168.100.10`.
   > "Aqui é o resolvedor normal do Ubuntu, que recebeu o DNS pelo DHCP. Não há nada no /etc/hosts."
3. Volte ao painel e clique em **Remover** na linha `demo`. No Ubuntu, rode `dig @192.168.100.10 demo.empresa.test A`.
   - **Na tela:** `status: NXDOMAIN` no cabeçalho do `dig`.
   > "Removido no painel, o servidor responde na hora que o nome não existe."

**Se der errado:** o `resolvectl` ainda mostra o resultado antigo → `resolvectl flush-caches` e repita; ou mostre direto com `dig @192.168.100.10`, que não usa cache.

**Ação (menu DHCP):**

4. Mostre a tabela **Concessões do Kea**.
   - **Na tela:** o Ubuntu em `192.168.100.20` (MAC `08:00:27:77:f8:86`), a instância de apoio em `.100` e, se tudo correu bem, **a VM do operador com IP da faixa `.10x`** e o nome `lab-operador-xxxxxx`.
   > "Reserva é a regra MAC→IP, concessão é o empréstimo em vigor. Repare que o desktop que eu pedi no começo já pegou IP aqui. Remover uma reserva não derruba a concessão ativa: o cliente mantém o IP até renovar."
5. *(Opcional, se houver tempo)* Em **Reservas**, tente reservar `192.168.100.20` para outro MAC (ex.: `08:00:27:00:00:01`) e clique em **Salvar reserva**: recusado por conflito.

> **Checagem da VM (≈ 3:00 no cronômetro).** A VM foi pedida há ~3 min. Se ela **ainda não aparece** em Concessões do Kea, ela travou no boot (ver seção 4.1). Sem comentar, Alt+Tab para o PowerShell, aperte **Enter** no bloco de socorro e volte. Ela fica pronta em ~1 min 45 s, a tempo da segunda metade do bloco VDI.

### 3:40–6:10 · Demo laboratório virtual

A ordem deste bloco foi pensada para dar tempo à VM: primeiro o que **não depende** dela pronta, depois o RDP.

**Ação:**

1. Alt+Tab para o painel do `operador` › **Laboratório virtual**.
   - **Na tela (caminho normal):** a linha `LAB-OPERADOR-xxxxxx`, perfil **AVANCADO**, estado **DISPONIVEL**, coluna **Acesso RDP** com o IP e o comando.
   > "Eu pedi o perfil Avançado, 2 vCPUs e 4 GiB. Antes de clonar, o painel conferiu a cota do usuário e reservou a capacidade do host. Ela passou por EM_CRIACAO e INICIANDO. Só ficou disponível depois que o Kea deu o IP e a porta do RDP respondeu, porque VM ligada não é desktop pronto."
   - **Se ainda estiver INICIANDO:** diga a verdade, e é um ponto a favor:
   > "Ela ainda está em INICIANDO: o painel só marca disponível quando o Kea deu IP e a porta do RDP respondeu. Enquanto ela termina, mostro o resto e volto nela."
2. **Progresso da solicitação:** no painel do `admin`, abra **Auditoria**, digite `xxxxxx` (os 6 caracteres do nome) em **Recurso, ação ou correlação** e clique em **Filtrar**. Clique em **ver** na solicitação para mostrar a **correlação**.
   - **Na tela:** solicitação, provisionamento (clonagem e início) e as transições de estado (`RECONCILIAR … INICIANDO → DISPONIVEL`), cada um com horário.
   > "Cada pedido tem uma correlação que amarra a solicitação, a clonagem, o boot e a prontidão. Dá para ver quanto tempo levou cada etapa."
3. **Cota:** no painel do `operador`, peça outro desktop (**Básico** › **Solicitar** › **OK**).
   - **Na tela:** recusado, cota de 1 instância por usuário.
   > "A regra é uma instância por usuário, conferida no backend antes de reservar qualquer coisa."
4. **Atribuído × medido:** mostre a coluna **Recursos: atribuído × medido** da VM (ou da instância de apoio, se a do operador ainda estiver iniciando).
   > "À esquerda, o que foi reservado; à direita, o que o VirtualBox mede de verdade: CPU no host, memória no host e no convidado. A reserva usa o pior caso, mas o consumo real em regime ficou em 1,3 GB por VM."
5. **RDP** (por volta de 5:00): no **Ubuntu**, rode o `xfreerdp3` com o IP da VM do operador (seta para cima, troque só o final do IP). Abre o desktop GNOME.
   - Se a VM do operador não ficou pronta, use o IP da **instância de apoio** e diga: "Esta é a instância de apoio, igual, só com o perfil Básico."
6. No desktop remoto, abra o **Terminal** e rode `hostnamectl; nproc; free -h`.
   - **Na tela:** `Static hostname: lab-operador-xxxxxx`, `nproc` = 2 e ~3,8 Gi de memória (Avançado). Na de apoio: `lab-admin-…`, 1 e ~1,9 Gi.
   > "O hostname é o da instância, não o do Ubuntu. Cada clone gera no primeiro boot hostname, machine-id e chaves SSH próprios. São 2 vCPUs e quase 4 GiB, que é o perfil Avançado."
7. Feche a janela do RDP (o desktop continua ligado no servidor).

### 6:10–7:40 · Demo PKI e slide 4

**Ação (painel, menu Certificados):**

1. Em **Testar cadeia TLS**, preencha **Host** = `site.empresa.test`, **Porta** = `443 · Apache` e clique em **Testar**.
   - **Na tela:** `Verify return code: 0 (ok)`.
2. Mesmo host com **Porta** = `8443 · painel` › **Testar**.
   - **Na tela:** `Verify return code: 62 (hostname mismatch)`.
   > "O teste confere cadeia, nome e lista de revogação. Aqui o certificado é válido, mas é de outro nome, então o cliente recusa."
3. *(Se houver tempo)* Em **Certificados emitidos**, clique em **Renovar** no `site.empresa.test`: sai um novo serial, o antigo vai para a CRL e o Apache é recarregado.

**Transição:** Alt+Tab para os slides, tecla **4**.

**Slide 4: Resultados medidos (≈ 45 s)**

*Na tela: a Figura 3 (barras azuis = HTTP, laranja = HTTPS) e a tabela de números à direita.* Aponte primeiro um par **keep-alive** e depois um par **nova**.

> "Este é o experimento do serviço exclusivo: o mesmo site servido por HTTP e por HTTPS com o certificado da minha CA, com 1, 4 e 16 clientes, 11 520 requisições e nenhum erro.
> *(par keep-alive)* Reaproveitando a conexão, o HTTPS perde de 12 a 25 % de vazão.
> *(par nova)* Abrindo conexão nova a cada requisição, a perda chega a 66 %, porque o handshake TLS 1.3 custa uns 4 ms de CPU numa VM de uma vCPU. A conclusão prática é manter keep-alive ligado.
> *(tabela)* No laboratório virtual, o pedido é aceito em 0,9 s e o desktop fica pronto em cerca de 2 minutos e 20 segundos, com 1,3 GB de RAM real por VM. E a recuperação foi testada: o SSH parado é religado pelo agente, e uma queda do agente no meio da clonagem termina numa limpeza segura."

### 7:40–8:30 · Segurança, auditoria e recuperação

1. Na janela anônima, **Sair** do `operador` e entre como `leitor`. Abra **Serviços**.
   - **Na tela:** tabela com estados, mas sem os botões **Iniciar / Parar / Reiniciar** (aparece **Somente consulta**).
   > "A permissão é conferida no backend a cada requisição. Esconder botão não é controle de acesso: um POST direto desta conta recebe acesso negado e fica registrado."
2. Como `admin`, abra **Auditoria**, escolha **Resultado** = `RECUSADO` e clique em **Filtrar**: aparecem as tentativas recusadas, com usuário, ação e horário.
3. Mostre o **sino** de **Notificações** no topo (serviço parado, VM pronta etc.).
4. Fala sobre privilégio mínimo:
   > "O painel roda como uma conta sem sudo. O SSH dele só pode executar como root um programa, o n2-priv, com uma lista fixa de operações que revalida cada argumento."
5. Evidência de recuperação (fala, sem parar o SSH ao vivo):
   > "A recuperação foi testada: parei o SSH pelo painel, a coleta virou 'desconhecido' depois de três ciclos e o agente independente religou o serviço. O registro está em evidencias/ssh-recuperacao.txt."

### 8:30–9:15 · GitHub e fechamento

**Ação:** Alt+Tab para a aba do GitHub.

1. Role o README: problema (laboratório do IFCE Campus Acopiara), funcionalidades, arquitetura, como rodar. Abra `docs/` (requisitos, rastreabilidade, testes, ADRs) e `evidencias/`.
2. Mostre a tag `entrega-final-n2` (menu de branches › **Tags**) e o hash do commit, e a licença MIT no fim do README.
   > "Tudo o que mostrei está no repositório, com requisitos ligados a componente, teste e evidência, cinco registros de decisão, instalação reproduzível e nenhum segredo versionado."
3. Limitações, com honestidade:
   > "É um único host de virtualização, então não comprova alta disponibilidade nem uma turma inteira. Testei uma sessão ativa por vez. A capacidade está configurada em 2 pelo limite de RAM medido."
4. Encerramento:
   > "Obrigado. Fico à disposição para perguntas."

**Depois:** **Excluir** a VM criada na apresentação e a instância de apoio (Laboratório virtual › Operações › Excluir), para liberar as vagas.

---

## 4. Plano B (problemas na hora)

### 4.1 VM parada em INICIANDO (boot travado)

**Sintoma:** a VM fica em **INICIANDO** por mais de 3 min e **não aparece** em Concessões do Kea. A tela do convidado fica preta, só com um cursor, e o processo da VM gasta CPU sem avançar.

**Causa (diagnosticada em 09/12/2026):** neste Windows o Hyper-V está ativo, então o VirtualBox roda sobre ele (modo NEM, registrado no `VBox.log` como "Attempting fall back to NEM: VT-x is not available"). Nesse modo, um convidado com **2 vCPUs** às vezes trava logo depois de carregar o kernel, antes de pedir IP. É intermitente: o mesmo perfil ficou pronto em 139 s em 08/12. Não é falha do painel, do Kea nem da rede: o pedido de DHCP nunca chega a sair.

**Socorro (PowerShell no Windows, deixar colado antes de começar):**

```powershell
$vb = "C:\Program Files\Oracle\VirtualBox\VBoxManage.exe"
$vm = (& $vb list runningvms | Select-String '"(LAB-OPERADOR-[0-9A-F]+)"').Matches[0].Groups[1].Value
& $vb controlvm $vm reset; "reset em $vm"
```

O reset reinicia só o convidado. O painel **continua** em INICIANDO e passa sozinho para DISPONIVEL quando o Kea dá o IP e o RDP responde. No teste de 09/12, depois do reset: concessão e RDP em **~1 min 45 s**. Para a instância de apoio, troque `LAB-OPERADOR` por `LAB-ADMIN`.

**Para conferir sem o painel** (opcional):

```powershell
& $vb controlvm $vm screenshotpng "$env:TEMP\vm.png"; Start-Process "$env:TEMP\vm.png"
```

Tela preta com cursor depois de 2 min = travou; tela de login do GNOME = está subindo normal.

**Se nem o reset resolver a tempo:** mostre o estado real (INICIANDO), explique a regra de prontidão (IP do Kea + porta 3389) e faça o RDP na instância de apoio.

**Correção definitiva (não fazer na véspera):** desligar o Hyper-V do Windows (`bcdedit /set hypervisorlaunchtype off` em PowerShell de administrador, mais o "Isolamento de núcleo › Integridade de memória" desligado e reinício) faz o VirtualBox usar o VT-x direto. Isso afeta WSL, Docker e o Windows Sandbox, e exigiria repetir as medições, então só vale depois da entrega.

### 4.2 Outros problemas

| Problema | O que fazer |
| --- | --- |
| Painel mostra "Agente offline" | No Windows, `Start-ScheduledTask ConsoleN2-VdiAgent`; contar que a reconciliação está testada em `evidencias/vdi/interrupcao-agente.txt` |
| "Limite de instâncias cadastradas" | Excluir uma instância que sobrou do ensaio (o host comporta 2 cadastradas: a de apoio e a da demo) |
| "Desligue a imagem-base para liberar novas solicitações" | A BASE-LINUX-v1 foi ligada por engano: desligar (`VBoxManage controlvm BASE-LINUX-v1 acpipowerbutton`) |
| Ubuntu não resolve o nome | `resolvectl flush-caches` e repetir; ou usar `dig @192.168.100.10` |
| RDP pede senha e falha | Passar a senha no comando com `/p:` (a caixa de login do XRDP altera a senha) |
| RDP abre tela preta | Fechar e repetir o `xfreerdp3`; se persistir, usar a instância de apoio |
| Painel lento logo após ligar o Debian | A JVM leva ~25 s para subir com 1 vCPU; ligar o Debian com antecedência |
| Firefox reclama do certificado | O Ubuntu já confia na CA; se for outra máquina, importar `http://192.168.100.10/pki/ca-root.crt` |
| Conta bloqueada no login | O painel bloqueia após 5 tentativas erradas: entrar com outra conta (ex.: `admin`) e seguir |
| Projetor/HTML falha | Abrir o PDF do pendrive (claro ou escuro) |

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

28. **Por que a VM às vezes demora ou trava em INICIANDO?**
    O Hyper-V do Windows está ativo, então o VirtualBox roda sobre ele (modo NEM) e não usa o VT-x direto. Nesse modo, convidados com 2 vCPUs ocasionalmente travam logo após carregar o kernel, antes do DHCP. O painel não mascara isso: só marca DISPONIVEL com IP do Kea e porta 3389 respondendo. Reiniciar o convidado resolve; a correção definitiva é desligar o Hyper-V no host, o que fica fora do escopo da entrega.
