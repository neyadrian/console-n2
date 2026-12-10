# Roteiro da apresentação

**Tempo máximo: 10 min** (quem passar é penalizado). O roteiro segue **exatamente a divisão sugerida no §13 do enunciado**: cada bloco começa e termina no minuto que o professor indicou. Dentro de cada bloco, o conteúdo foi planejado para ocupar **menos** que o tempo do bloco: a folga já vem embutida, e o total falado fica em ~8 min 45 s.

**Regra de ouro:** se terminou um bloco adiantado, siga para o próximo. **Nunca** estique um bloco para "gastar" a folga; se atrasou, use os cortes indicados.

O professor pediu três coisas:

1. **Slides (3 a 4 páginas)**, obrigatoriamente sobre a **evolução** do projeto, a **tecnologia empregada** e a **parte de redes, detalhada**.
2. O **código funcionando ao vivo**.
3. A **documentação no GitHub**.

O §13 pede ainda que a criação da VM comece **logo no início** e que haja uma **instância de apoio** pronta, caso o tempo estoure.

| Tempo (§13) | Bloco | Conteúdo planejado | Folga |
| --- | --- | --- | --- |
| 0:00–1:00 | Problema, arquitetura e aplicação | Pedir a VM (10 s) + slide 1 (25 s) + slide 2 (20 s) | 5 s |
| 1:00–3:00 | DNS e DHCP | Slide 3 (35 s) + DNS ao vivo (50 s) + DHCP ao vivo (25 s) | 10 s |
| 3:00–6:00 | Laboratório virtual | Estado da VM, histórico, cota, recursos, abrir o desktop por RDP | 20 s |
| 6:00–8:00 | Serviço exclusivo (PKI) | Teste aceito e teste recusado (50 s) + slide 4 (40 s) | 30 s |
| 8:00–9:00 | Autorização, auditoria e recuperação | Leitor sem permissão + auditoria + fala da recuperação | 10 s |
| 9:00–10:00 | Repositório, versão e limites | README, `docs/`, tag, limitações | 20 s |

**Slides:** [apresentacao/slides.html](apresentacao/slides.html), com plano B em PDF ([claro](apresentacao/slides-claro.pdf) e [escuro](apresentacao/slides-escuro.pdf)).

**Teclas no HTML:** → / espaço / passador avança, ← volta, **1–4** vai direto ao slide, **T** troca claro/escuro, **N** mostra as notas de fala, **F** tela cheia. Sala clara ou projetor fraco → tema **claro**; sala escura → **escuro**.

---

## 0. Cola: cada serviço em palavras simples

Leia isto antes de ensaiar. Se você entender estas frases, consegue explicar tudo sem decorar termo técnico. Os termos entre parênteses só aparecem se o professor perguntar.

| Coisa | Em uma frase | Comparação para usar na fala |
| --- | --- | --- |
| **Painel** | Um site onde a equipe do laboratório administra os servidores sem digitar comando | "Em vez de entrar no servidor e digitar comando, a pessoa clica, e o painel faz, confere e anota quem fez." |
| **DNS** (BIND) | Traduz nome em número (IP) | "É a **lista de contatos** da rede: eu procuro pelo nome e ela me devolve o número." |
| **DHCP** (Kea) | Entrega o endereço IP para cada máquina que liga na rede | "É a **recepção** que entrega o crachá com o endereço de cada máquina que chega." |
| **Reserva** | Uma máquina específica sempre recebe o mesmo IP | "**Lugar marcado**: o Ubuntu sempre senta na cadeira 20." |
| **Concessão** | O IP que a máquina está usando agora, por um tempo | "**Empréstimo** de 1 hora, que a máquina vai renovando." |
| **Laboratório virtual** (VDI) | Computadores que rodam dentro do servidor e são usados à distância | "O computador fica **no servidor**; a máquina do aluno só **mostra a tela**, como assistir a um computador pela rede." |
| **Perfil Básico / Avançado** | Tamanho do computador virtual | "Básico é o computador mais simples (1 processador, 2 GB); Avançado é o mais forte (2 processadores, 4 GB)." |
| **Cota** | Limite de computadores por pessoa | "Cada pessoa pode ter **um** desktop por vez." |
| **RDP** | O jeito de ver e usar a tela do computador virtual | "É a **janela** que mostra o desktop que está no servidor." |
| **PKI / CA** (serviço exclusivo) | Um "cartório" que emite as identidades dos sites | "É o **cartório** do laboratório: ele emite a **carteira de identidade** de cada site. Quando o site mostra a carteira, o navegador confere se foi o nosso cartório que emitiu e se o nome bate. É isso que faz aparecer o **cadeado**." |
| **Revogar** | Cancelar uma identidade antes do vencimento | "Como **cancelar um documento roubado**: ele entra numa lista de cancelados que todo mundo consulta." |
| **HTTPS** | Site com conversa criptografada | "É o site com o **cadeado**: ninguém no meio do caminho consegue ler." |
| **Auditoria** | Registro de tudo que foi feito no painel | "É o **livro de registro**: quem fez, o quê, quando e se deu certo." |
| **Agente** | Programa pequeno que executa a ação a pedido do painel | "É o **funcionário** que executa: o painel pede, ele faz, e o painel confere." |

---

## 1. Preparação

### Na véspera

- [ ] Ligar Debian-Servidor e Ubuntu-Cliente. **Não** ligar a BASE-LINUX-v1.
- [ ] No Windows: `Get-ScheduledTask ConsoleN2-VdiAgent` deve mostrar `Running`. Se não, `Start-ScheduledTask ConsoleN2-VdiAgent`.
- [ ] No painel, em **Laboratório virtual**: **Agente Windows** online e **Instâncias em uso** 0 de 2.
- [ ] Um ensaio completo com cronômetro, conferindo os **marcos** (1:00, 3:00, 6:00, 8:00, 9:00).
- [ ] Ao fim, **Excluir** todas as instâncias do ensaio (Laboratório virtual › Operações › **Excluir**).
- [ ] Conferir no GitHub a tag `entrega-final-n2` (o slide 4 mostra a tag).
- [ ] Testar `slides.html` no computador da apresentação (passador, **T**, **F**). Levar os dois PDFs num pendrive.

### 20 minutos antes

1. **Ligar** Debian e depois Ubuntu (se ainda não estiverem). O painel leva ~25 s para responder depois que o Debian sobe.
2. **Criar a instância de apoio:** painel como `admin` › **Laboratório virtual** › **Básico** › **Solicitar** › **OK**. Esperar **DISPONIVEL** (~2 min 20 s) e anotar o IP. Se passar de 4 min em INICIANDO, use o socorro da seção 4.1 com `LAB-ADMIN`.
3. **Testar o RDP da instância de apoio** no Ubuntu. Abriu o desktop? Feche a janela. Assim o comando fica no histórico com o IP certo.
4. **No Ubuntu, terminal aberto** com estes comandos já usados uma vez (achar com a seta para cima):

   ```bash
   resolvectl query demo.empresa.test
   dig @192.168.100.10 demo.empresa.test A
   xfreerdp3 /v:<IP> /u:vboxuser /p:'<senha>' /cert:ignore
   ```

   Depois rode `resolvectl flush-caches` para limpar o resultado de teste.
5. **No Windows, deixar abertos:**
   - painel como `admin`;
   - janela anônima com o painel como `operador`, já na página **Laboratório virtual**;
   - GitHub do repositório;
   - PowerShell com o bloco de socorro da seção 4.1 já colado (sem apertar Enter);
   - slides em tela cheia (**F**) no slide 1.
6. Fechar a interface gráfica do VirtualBox (com ela aberta, uma leitura já falhou em teste).
7. Celular no silencioso e cronômetro visível.

**Estado esperado ao começar:** 1 de 2 instâncias em uso (a de apoio, do `admin`); o `operador` sem nenhuma.

---

## 2. Cronograma e marcos

| Marco | Onde você deve estar | Se estiver atrasado |
| --- | --- | --- |
| **1:00** | Saindo do slide 2 para o slide 3 | Fale só a figura do slide 3 |
| **3:00** | Saindo do DHCP para o Laboratório virtual | Pule a explicação de reserva × concessão |
| **6:00** | Abrindo a página de Certificados | Faça só o teste aceito e o recusado; slide 4 em 25 s |
| **8:00** | Entrando como `leitor` | Pule o sino de notificações |
| **9:00** | No GitHub | Só README, tag e uma frase de limitação |

**Nunca corte:** os 3 slides pedidos (evolução, tecnologia, redes), a VM aberta por RDP e o GitHub.

---

## 3. Roteiro com falas

As falas estão em linguagem simples, para você falar com naturalidade. Não precisa decorar: entenda a ideia e diga do seu jeito. **Ação** = o que fazer; **Na tela** = o que deve aparecer.

### 0:00–1:00 · Problema, arquitetura e aplicação (conteúdo: 55 s)

**0:00 · Pedir a VM (10 s)**

**Ação:** janela anônima do `operador` › **Laboratório virtual** › escolha **Avançado · 2 vCPUs e 4 GiB de RAM** › **Solicitar** › **OK**. Guarde os 6 últimos caracteres do nome `LAB-OPERADOR-xxxxxx`. Alt+Tab para os slides, **sem esperar**.

> "Antes de começar, já vou pedir um computador virtual pelo painel. Ele leva uns dois minutos para ficar pronto, então vai sendo criado enquanto eu apresento."

**Slide 1: Evolução do projeto (25 s)**

> "O problema é o do nosso laboratório aqui no IFCE Campus Acopiara: os servidores eram administrados digitando comando, só poucas pessoas sabiam fazer, e não ficava registrado quem mudou o quê.
> A solução é um painel web, onde a equipe administra tudo clicando, e o painel confere e registra cada ação.
> *(apontando a tabela)* Na N1 o painel só mostrava o estado dos serviços. Na N2 ele passou a operar de verdade, com segurança, e ganhou quatro coisas novas: DNS, DHCP, o laboratório virtual e, como serviço exclusivo, uma autoridade certificadora."

**Slide 2: Tecnologia empregada (20 s)**

Não leia a lista; aponte a figura.

> "O painel é feito em Java com Spring Boot e guarda os dados num banco SQLite.
> *(figura)* O navegador só conversa com o painel, e sempre por conexão segura. O painel não executa nada sozinho com poder total: ele pede para três 'funcionários' de confiança, cada um com sua própria senha: um no servidor Debian, outro que só liga e desliga serviços, e um no Windows, que cria os computadores virtuais."

### 1:00–3:00 · DNS e DHCP (conteúdo: 1 min 50 s)

**Slide 3: Redes (35 s)**: é o slide que o professor mais quer ver. Siga a figura de cima para baixo.

> "A rede tem três partes.
> - Em **azul**, a **rede do laboratório**, 192.168.100.0/24. O servidor Debian fica sempre no endereço .10, e é ele que faz o DNS e o DHCP. O Ubuntu, que faz o papel da máquina do aluno, recebe sempre o .20, e os computadores virtuais recebem endereços do .100 ao .150.
> - Em **roxo**, uma rede separada só entre o Debian e o Windows, por onde o painel pede para criar os computadores virtuais.
> - E a **NAT**, que serve só para baixar atualizações.
>
> *(quadros de baixo)* O DNS só atende a rede do laboratório, e toda mudança é conferida antes e depois de aplicar. Vou mostrar funcionando."

**Transição:** **F**/Esc e Alt+Tab para o painel do `operador`.

**DNS ao vivo (50 s)**

1. Menu **DNS** › **Criar ou atualizar registro**: **Nome na zona** = `demo`, **Tipo** = `A`, **Valor** = `192.168.100.10` › **Aplicar registro**.
   > "O DNS é a lista de contatos da rede. Estou cadastrando o nome 'demo' apontando para o servidor. O painel confere se está tudo certo antes de aplicar e depois confirma que o servidor realmente pegou a mudança."
2. Ubuntu: seta para cima até `resolvectl query demo.empresa.test` › Enter. **Na tela:** `192.168.100.10`.
   > "Aqui na máquina do aluno, o nome já funciona. Não configurei nada nela: ela aprendeu quem é o DNS pelo próprio DHCP."
3. Painel: **Remover** na linha `demo`. Ubuntu: `dig @192.168.100.10 demo.empresa.test A`. **Na tela:** `NXDOMAIN`.
   > "Removi, e agora o servidor responde que esse nome não existe."

*Se o Ubuntu ainda mostrar o resultado antigo:* `resolvectl flush-caches` e repita, ou use direto o `dig`.

**DHCP ao vivo (25 s)**

4. Menu **DHCP** › tabela **Concessões do Kea**.
   > "O DHCP é a recepção da rede: entrega o endereço de cada máquina que liga. Aqui estão os empréstimos ativos: o Ubuntu com o .20, que é lugar marcado para ele, e *(apontando)* o computador virtual que eu pedi no começo já ganhou endereço e já se apresentou com o nome dele."

> **Checagem da VM (≈ 2:40).** Procure na tabela o nome `lab-operador-xxxxxx`. **Se não estiver lá**, a VM travou ao ligar (seção 4.1): sem comentar, Alt+Tab para o PowerShell, **Enter** no socorro e volte. Ela fica pronta em ~1 min 45 s, a tempo do fim do próximo bloco.

### 3:00–6:00 · Laboratório virtual (conteúdo: 2 min 40 s)

A ordem foi pensada para **não ficar esperando** o desktop: você manda abrir o RDP primeiro e, enquanto ele carrega, mostra o resto no painel.

**1. Estado da VM (30 s)**: painel do `operador` › **Laboratório virtual**. **Na tela:** `LAB-OPERADOR-xxxxxx`, **AVANCADO**, **DISPONIVEL**, com o IP.

> "Esse é o computador que eu pedi no início, no perfil Avançado: 2 processadores e 4 GB. Antes de criar, o painel conferiu se eu tinha direito e se o servidor tinha espaço. Ele só aparece como disponível quando já recebeu endereço da rede **e** já aceita conexão. Não basta estar ligado: tem que estar pronto para usar."

- **Se ainda estiver INICIANDO:** "Ele ainda está ligando. O painel só libera quando o computador realmente pode ser usado. Enquanto isso, mostro o resto." Pule para o item 3 e volte aqui no fim.

**2. Mandar abrir o desktop (10 s)**: Ubuntu: seta para cima até o `xfreerdp3`, troque o IP pelo da VM nova › Enter. **Não espere** carregar: Alt+Tab de volta para o Windows.

> "Já mandei abrir a tela dele lá na máquina do aluno. Enquanto carrega, mostro outras coisas."

**3. Histórico do pedido (35 s)**: painel do `admin` › **Auditoria** › digite os 6 caracteres em **Recurso, ação ou correlação** › **Filtrar**.

> "Cada pedido fica registrado passo a passo: quem pediu, a criação, a hora que ligou e a hora que ficou pronto. Dá para ver quanto tempo levou cada etapa."

**4. Cota (20 s)**: painel do `operador` › escolha **Básico** › **Solicitar** › **OK**. **Na tela:** recusado.

> "Se eu tentar pedir um segundo computador, o painel recusa: é um por pessoa, para não faltar para os outros."

**5. Recursos (25 s)**: coluna **Recursos: atribuído × medido**.

> "À esquerda, o que foi reservado para ele. À direita, o que ele está gastando de verdade no servidor. A reserva sempre conta o pior caso, para nunca prometer mais do que o servidor aguenta."

**6. Mostrar o desktop (40 s)**: Alt+Tab para o Ubuntu. O desktop já deve estar aberto.

> "E aqui está: um desktop Linux completo, rodando lá no servidor, e o Ubuntu só mostra a tela. Na prática, a máquina do aluno pode ser simples, porque quem trabalha é o servidor. Cada computador criado ganha nome e identidade próprios, que é o nome que apareceu na tabela do DHCP."

- **Não** abra terminal nem rode comando dentro do desktop: é lento e não acrescenta nada.
- Se a tela estiver preta ou demorando: "Está terminando de carregar a área de trabalho." Espere no máximo 15 s; se não abrir, feche e abra o RDP da **instância de apoio** (Ctrl+C no terminal, seta para cima, IP da de apoio): "Esta é a instância de apoio, igual, só que no perfil Básico."

Feche a janela do RDP e volte para o Windows.

### 6:00–8:00 · Serviço exclusivo: autoridade certificadora (conteúdo: 1 min 30 s)

**1. Teste aceito (25 s)**: painel › **Certificados** › **Testar cadeia TLS**: **Host** = `site.empresa.test`, **Porta** = `443 · Apache` › **Testar**. **Na tela:** `Verify return code: 0 (ok)`.

> "Meu serviço exclusivo é o cartório de identidades do laboratório. Ele emite a 'carteira de identidade' de cada site, e é isso que faz o navegador mostrar o cadeado. Aqui o painel faz o mesmo que um navegador: pede a identidade do site e confere. Resultado 'ok': a identidade é válida, foi o nosso cartório que emitiu e o nome bate."

**2. Teste recusado (25 s)**: mesmo host, **Porta** = `8443 · painel` › **Testar**. **Na tela:** `62 (hostname mismatch)`.

> "Agora pedi a mesma página, mas quem respondeu foi outro serviço, com a identidade de outro nome. A identidade é verdadeira, mas o nome não bate, então é recusada. É exatamente o que protege contra um site falso. E se uma identidade for roubada, eu consigo cancelar, e ela entra numa lista de cancelados que é consultada em todo teste."

**3. Slide 4 (40 s)**: Alt+Tab para os slides, tecla **4**.

> "O experimento foi medir quanto essa segurança custa. Servi o mesmo site sem cadeado e com cadeado, com 1, 4 e 16 usuários ao mesmo tempo: mais de 11 mil acessos, sem nenhum erro.
> *(barras do par keep-alive)* Quando a conexão é reaproveitada, o site com cadeado fica só de 12 a 25 % mais lento.
> *(barras do par nova)* Quando cada acesso abre uma conexão nova, fica até 66 % mais lento, porque toda vez é preciso conferir a identidade de novo. A lição é: manter a conexão reaproveitada.
> *(tabela)* E no laboratório virtual: o pedido é aceito em menos de 1 segundo e o desktop fica pronto em cerca de 2 minutos e 20 segundos."

### 8:00–9:00 · Autorização, auditoria e recuperação (conteúdo: 50 s)

1. **Leitor (20 s)**: janela anônima › **Sair** › entre como `leitor` › **Serviços**. **Na tela:** sem botões de Iniciar/Parar/Reiniciar, com **Somente consulta**.
   > "Cada pessoa só faz o que tem permissão. Esta conta só pode olhar. E não é só esconder o botão: se alguém tentar mandar a ordem direto, o servidor recusa e registra."
2. **Auditoria (15 s)**: painel do `admin` › **Auditoria** › **Resultado** = `RECUSADO` › **Filtrar**.
   > "Aqui ficam as tentativas recusadas, com quem tentou e quando. Esse registro não pode ser editado nem apagado pelo painel."
3. **Recuperação (15 s, só fala):**
   > "O painel também não tem poder total no servidor: ele só pode executar uma lista fechada de operações. E testei a recuperação: desliguei o acesso remoto ao servidor de propósito, e o agente percebeu e religou sozinho. Está registrado nas evidências."

### 9:00–10:00 · Repositório, versão e limites (conteúdo: 40 s)

**Ação:** Alt+Tab para o GitHub.

1. Role o README e abra `docs/` e `evidencias/`.
   > "Tudo o que mostrei está documentado aqui: o problema, os requisitos, os testes com as evidências, as decisões e o passo a passo para instalar do zero. Nenhuma senha está no repositório."
2. Mostre a tag `entrega-final-n2` (menu de branches › **Tags**).
   > "Esta é a versão entregue, marcada com a tag."
3. Limitações:
   > "O limite é que tudo roda em um único computador, então testei até dois desktops cadastrados, que é o que a memória dele aguenta. Para uma turma inteira, seria preciso um servidor maior."
4. > "Obrigado. Fico à disposição para perguntas."

**Depois:** **Excluir** a VM da apresentação e a instância de apoio.

---

## 4. Plano B (problemas na hora)

### 4.1 VM parada em INICIANDO (travou ao ligar)

**Sintoma:** a VM fica em **INICIANDO** por mais de 3 min e **não aparece** em Concessões do Kea. A tela dela fica preta, só com um cursor.

**Causa (diagnosticada em 09/12/2026):** neste Windows o Hyper-V está ativo, então o VirtualBox roda por cima dele (modo NEM; no `VBox.log`: "Attempting fall back to NEM: VT-x is not available"). Nesse modo, um convidado com **2 vCPUs** às vezes trava logo depois de carregar o kernel, antes de pedir IP. É intermitente: o mesmo perfil ficou pronto em 139 s em 08/12. Não é falha do painel, do Kea nem da rede.

**Em palavras simples, se perguntarem:** "O computador virtual às vezes trava ao ligar por causa de um conflito do VirtualBox com o Windows. O painel não finge que está pronto: só libera quando ele realmente pegou endereço e aceita conexão. A solução é reiniciar o computador virtual."

**Socorro (PowerShell no Windows, deixar colado antes de começar):**

```powershell
$vb = "C:\Program Files\Oracle\VirtualBox\VBoxManage.exe"
$vm = (& $vb list runningvms | Select-String '"(LAB-OPERADOR-[0-9A-F]+)"').Matches[0].Groups[1].Value
& $vb controlvm $vm reset; "reset em $vm"
```

O reset reinicia só o convidado. O painel **continua** em INICIANDO e passa sozinho para DISPONIVEL quando o Kea dá o IP e o RDP responde: no teste de 09/12, **~1 min 45 s** depois do reset. Para a instância de apoio, troque `LAB-OPERADOR` por `LAB-ADMIN`.

**Se nem o reset resolver a tempo:** mostre o estado real (INICIANDO), explique que o painel só libera quando está pronto de verdade e faça o RDP na instância de apoio.

**Correção definitiva (só depois da entrega):** desligar o Hyper-V do Windows (`bcdedit /set hypervisorlaunchtype off`, "Integridade de memória" desligada e reinício). Afeta WSL, Docker e Windows Sandbox e exigiria repetir as medições.

### 4.2 Outros problemas

| Problema | O que fazer |
| --- | --- |
| Painel mostra "Agente offline" | No Windows, `Start-ScheduledTask ConsoleN2-VdiAgent` |
| "Limite de instâncias cadastradas" | Excluir uma instância que sobrou do ensaio (cabem 2: a de apoio e a da demo) |
| "Desligue a imagem-base para liberar novas solicitações" | A BASE-LINUX-v1 foi ligada por engano: `VBoxManage controlvm BASE-LINUX-v1 acpipowerbutton` |
| Ubuntu não resolve o nome | `resolvectl flush-caches` e repetir; ou usar `dig @192.168.100.10` |
| RDP pede senha e falha | Passar a senha no comando com `/p:` |
| RDP abre tela preta | Esperar 15 s; se continuar, usar a instância de apoio |
| Painel lento logo após ligar o Debian | Esperar ~25 s; ligar o Debian com antecedência |
| Firefox reclama do certificado | O Ubuntu já confia na CA; em outra máquina, importar `http://192.168.100.10/pki/ca-root.crt` |
| Conta bloqueada no login | O painel bloqueia após 5 tentativas erradas: usar outra conta (ex.: `admin`) |
| Projetor/HTML falha | Abrir o PDF do pendrive |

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
    Em palavras simples: o VirtualBox, neste Windows, roda por cima do Hyper-V e, com 2 processadores, às vezes trava ao ligar. Tecnicamente: sem VT-x direto ele usa o modo NEM, e convidados SMP ocasionalmente param logo após carregar o kernel, antes do DHCP. O painel não mascara isso: só marca DISPONIVEL com IP do Kea e porta 3389 respondendo. Reiniciar o convidado resolve; a correção definitiva é desligar o Hyper-V no host, fora do escopo da entrega.
