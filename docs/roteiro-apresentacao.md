# Roteiro da apresentação

**Duração-alvo: 9 minutos.** O máximo é 10 e quem passar é penalizado, então sobra 1 minuto de folga.

O professor pediu três coisas:

1. **Slides (3 a 4 páginas)**, obrigatoriamente sobre:
   - a **evolução** do projeto;
   - a **tecnologia empregada**;
   - a **parte de redes, detalhada**.
2. O **código funcionando ao vivo**.
3. A **documentação no GitHub**.

O enunciado (§13) pede demonstração das novas funcionalidades sem instalar nada na hora. Ele também pede para **iniciar o provisionamento da VM logo no começo** e manter uma instância de apoio pronta caso o tempo estoure.

Prompt para gerar os slides: [apresentacao/prompt-slides.md](apresentacao/prompt-slides.md). Passo a passo de cada serviço: [guia-servicos.md](guia-servicos.md).

---

## 1. Preparação

### Na véspera (ensaio completo, cronometrado)

- [ ] Ligar Debian-Servidor e Ubuntu-Cliente. **Não** ligar a BASE-LINUX-v1: ela fica desligada.
- [ ] No Windows, confirmar que o agente VDI está rodando: `Get-ScheduledTask ConsoleN2-VdiAgent`. Se não estiver, rodar `Start-ScheduledTask ConsoleN2-VdiAgent`.
- [ ] No painel, em **Laboratório virtual**, conferir "Agente online" e **nenhuma** instância cadastrada (as 2 vagas livres).
- [ ] Ensaiar o roteiro inteiro com cronômetro e **excluir** a VM criada no ensaio.
- [ ] Conferir o `git log -1` e a tag `n2-entrega` no GitHub, com o hash anotado no slide 4.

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
| 0:00–0:20 | **Disparar a VM** | Operador pede o desktop **Avançado** (roda ao fundo) | 20 s |
| 0:20–2:30 | **Slides 1 a 3** | Evolução, tecnologia, redes detalhada | 2 min 10 s |
| 2:30–4:00 | **Demo DNS e DHCP** | Criar registro → Ubuntu resolve → remover → NXDOMAIN; concessão real e reserva | 1 min 30 s |
| 4:00–5:45 | **Demo laboratório virtual** | VM pedida no início já pronta; RDP; `hostnamectl`; atribuído × medido; cota | 1 min 45 s |
| 5:45–7:00 | **Demo PKI + slide 4** | Teste TLS ok × nome errado; renovar; resultado do experimento | 1 min 15 s |
| 7:00–8:00 | **Segurança e auditoria** | Leitor recusado; auditoria por correlação; notificações; `n2-priv` | 1 min |
| 8:00–9:00 | **GitHub e fechamento** | README, `docs/`, tag e hash; limitações | 1 min |

**Se o tempo apertar** (corte para ~6 min): pule a reserva DHCP, o renovar da PKI e as notificações. **Nunca corte:** os 3 slides obrigatórios, a VM funcionando e o GitHub.

---

## 3. Roteiro detalhado com falas

As falas são sugestões: fale com suas palavras, mas mantenha a ordem e o tempo.

### 0:00–0:20 · Disparar a VM

**Ação:** na aba do `operador`, abra **Laboratório virtual**, escolha **Avançado · 2 vCPUs e 4 GiB** e clique em **Solicitar** e **OK**.

> "Antes de começar, já vou pedir um desktop virtual pelo painel, porque ele leva uns dois minutos para ficar pronto. Ele vai sendo criado enquanto eu apresento."

A linha aparece em EM_CRIACAO. Volte para os slides.

### 0:20–2:30 · Slides

**Slide 1: Evolução (≈ 40 s)**

> "O problema é uma empresa que opera Apache, FTP, e-mail e SSH na mão, com o conhecimento concentrado em poucas pessoas e sem registro de quem fez o quê.
> Na N1 eu fiz um painel que lia o estado dos serviços por SSH e testava FTP e e-mail.
> Na N2 o painel passou a operar de verdade:
> - tarefas verificadas no servidor, com perfis e auditoria;
> - os quatro incrementos: DNS, DHCP, laboratório virtual sob demanda e, como serviço exclusivo, uma autoridade certificadora;
> - HTTPS, privilégio mínimo e um caminho de recuperação independente do SSH.
> O cenário de aplicação é um laboratório do Campus Acopiara, com desktops padronizados sob demanda."

**Slide 2: Tecnologia (≈ 40 s)**

> "O backend é Java 17 com Spring Boot 3.2. O frontend é Thymeleaf, renderizado no servidor, com Chart.js para os gráficos. O banco é SQLite com migrações Flyway.
> A comunicação com o servidor tem três canais separados:
> - SSH por chave para leitura e configuração;
> - um agente HTTP no Debian só para iniciar e parar serviços, que é o que permite religar o SSH;
> - um agente HTTP no Windows que controla o VirtualBox.
> Os serviços de rede são BIND 9, Kea, Apache, vsftpd, Postfix, Dovecot, OpenSSH, OpenSSL e XRDP nos desktops."

**Slide 3: Redes (≈ 50 s)**: é o slide mais importante para o professor.

> "São três redes no VirtualBox:
> - A rede interna **lab**, 192.168.100.0/24, onde ficam os serviços. O Debian é o .10 fixo, o Ubuntu é o .20 por reserva DHCP, e os desktops pegam da faixa .100 a .150.
> - A **host-only**, 192.168.56.0/24, separada, só para o painel falar com o agente do VirtualBox no Windows, que fica no .1.
> - A **NAT**, que serve só para atualização de pacotes.
>
> O DNS é o BIND, com a zona empresa.test e a reversa. Ele só responde para a rede do laboratório, então não é resolvedor aberto.
> O DHCP é o Kea, escutando só na interface lab. Ele entrega o DNS .10 e não anuncia gateway, porque o Debian não roteia.
> As portas estão no slide: 8443 do painel, 53, 67, 22, 80 e 443, 21, 25 e 143, 3389 nos desktops, 8090 e 8095 dos agentes."

### 2:30–4:00 · Demo DNS e DHCP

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

### 4:00–5:45 · Demo laboratório virtual

**Ação:** volte à aba **Laboratório virtual** do operador. A VM pedida no início deve estar DISPONIVEL.

> "Ela passou por EM_CRIACAO e INICIANDO. Só ficou disponível depois que o Kea deu o IP e a porta do RDP respondeu, porque VM ligada não é desktop pronto."

1. No **Ubuntu**, rode o `xfreerdp3` com o IP mostrado. Abre o desktop GNOME.
2. No terminal do desktop remoto: `hostnamectl; nproc; free -h`.
   > "O hostname é o da instância, não o do Ubuntu. Cada clone gera no primeiro boot hostname, machine-id e chaves SSH próprios. São 2 vCPUs e quase 4 GiB, que é o perfil Avançado."
3. Volte ao painel e mostre a coluna **Recursos: atribuído × medido**.
   > "À esquerda, o que foi reservado; à direita, o que o VirtualBox mede de verdade: CPU no host, memória no host e no convidado. A reserva usa o pior caso, mas o consumo real em regime ficou em 1,3 GB por VM."
4. Peça outro desktop com o mesmo operador: **recusado pela cota** (1 por usuário).

**Plano B:** se a VM nova não estiver pronta, mostre o estado real dela (INICIANDO) e faça o RDP na **instância de apoio** do admin.

### 5:45–7:00 · Demo PKI e slide 4

**Ação (painel, aba Certificados):**

1. **Testar cadeia TLS** com `site.empresa.test` e `443 · Apache`: `Verify return code: 0 (ok)`.
2. Mesmo host com `8443 · painel`: `62 (hostname mismatch)`.
   > "O teste confere cadeia, nome e lista de revogação. Aqui o certificado é válido, mas é de outro nome, então o cliente recusa."
3. *(Se houver tempo)* **Renovar** o certificado do site: sai um novo serial, o antigo vai para a CRL e o Apache é recarregado.

**Slide 4: resultados e limites (≈ 30 s)**

> "Fiz um experimento: HTTP contra HTTPS, com e sem keep-alive, 11 mil requisições. Com keep-alive o HTTPS perde de 12 a 25 % de vazão; abrindo conexão nova a cada requisição perde de 50 a 66 %, porque o handshake custa uns 4 ms de CPU numa VM de 1 vCPU. A conclusão prática é manter keep-alive."

### 7:00–8:00 · Segurança e auditoria

1. Em uma janela anônima, entre como `leitor` e tente **Reiniciar** em Serviços: não há botão, e um POST direto recebe acesso negado.
   > "A permissão é conferida no backend a cada requisição. Esconder botão não é controle de acesso."
2. Como `admin`, abra **Auditoria** e filtre Resultado = `RECUSADO`: a tentativa do leitor aparece. Depois busque pela correlação da VM criada: solicitação, provisionamento e transições juntos.
3. Mostre o **sino** de notificações.
4. Fala sobre privilégio mínimo:
   > "O painel roda como uma conta sem sudo. O SSH dele só pode executar como root um programa, o n2-priv, com uma lista fixa de operações que revalida cada argumento. Se eu parar o SSH pelo painel, o agente HTTP religa."

### 8:00–9:00 · GitHub e fechamento

**Ação:** aba do GitHub.

1. Mostre o README: problema, funcionalidades, arquitetura, como rodar. Abra `docs/` (requisitos, rastreabilidade, testes, ADRs) e `evidencias/`.
2. Mostre a tag `n2-entrega` e o hash do commit.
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
