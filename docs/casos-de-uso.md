# Casos de uso

Atores: **Administrador**, **Operador**, **Leitor**, **Sistema** (tarefas automáticas do backend). Todos os casos pressupõem sessão autenticada; toda ação, inclusive recusa, gera evento de auditoria com o identificador de correlação da requisição.

## UC-01 – Operar um serviço

| | |
| --- | --- |
| Ator | Operador ou administrador (parar SSH: só administrador) |
| Pré-condições | Serviço na lista permitida; agente de serviços ativo |
| Fluxo principal | 1. Em Serviços, escolhe Iniciar/Reiniciar/Parar. 2. Confirma o diálogo que mostra servidor, serviço e consequência. 3. O backend grava a tarefa como SOLICITADA com a chave do formulário e redireciona para `/tarefas/{id}`. 4. O executor lê o estado anterior, chama o agente, aguarda o estado esperado por até 10 s. 5. A tarefa termina CONCLUIDA com estado antes/depois e duração. |
| Alternativas | 3a. Mesma chave já usada: devolve a tarefa existente (auditoria REPETIDA). 3b. Outra tarefa em andamento no serviço: recusa por concorrência. 4a. Agente recusa: FALHA. 4b. Agente não responde: consulta o estado; se não conseguir confirmar, RESULTADO_DESCONHECIDO. |
| Resultado | Estado real do serviço exibido e auditado |

## UC-02 – Gerenciar registro DNS

| | |
| --- | --- |
| Ator | Operador ou administrador |
| Pré-condições | BIND ativo, zona `empresa.test` carregada |
| Fluxo principal | 1. Em DNS, informa nome, tipo (A, CNAME ou TXT) e valor. 2. Backend valida nome, tipo, IPv4 da sub-rede, duplicidade e registros protegidos. 3. Gera zona temporária com serial novo, valida com `named-checkzone`, publica e recarrega. 4. Consulta o BIND e confere o serial respondido. 5. Guarda a versão anterior. |
| Alternativas | 2a. Valor inválido ou registro protegido (`@`, `ns1`, `mail`, `site`, `console`): recusado, zona intacta. 3a. Falha de validação/carga: restaura a zona anterior. |
| Resultado | O Ubuntu resolve o novo nome pelo resolvedor normal; a restauração volta ao estado anterior |

## UC-03 – Gerenciar reserva DHCP

| | |
| --- | --- |
| Ator | Operador ou administrador |
| Pré-condições | Kea ativo em `enp0s3` |
| Fluxo principal | 1. Em DHCP, informa MAC, IP e nome. 2. Backend valida formato, sub-rede, faixa dinâmica, duplicidade de MAC e IP. 3. Gera configuração temporária, testa com `kea-dhcp4 -t` como o usuário da unidade, aplica e reinicia. 4. Confere `systemctl is-active`. |
| Alternativas | 2a. Conflito de IP/MAC: recusa. 3a. Teste falha: configuração vigente preservada. |
| Resultado | Reserva aplicada. Remover a reserva não revoga a concessão ativa: o cliente mantém o IP até renovar. |

## UC-04 – Solicitar desktop virtual

| | |
| --- | --- |
| Ator | Operador ou administrador |
| Pré-condições | Agente VDI online, imagem-base desligada com snapshot |
| Fluxo principal | 1. Escolhe o perfil e confirma. 2. O backend, dentro de bloco sincronizado, confere chave, cota do usuário e capacidade do host e grava a instância EM_CRIACAO (reserva). 3. Responde imediatamente; o clone roda em segundo plano. 4. O agente clona a base (vinculado), aplica CPU/RAM/rede, remove ISO herdada, confere MAC próprio e inicia headless. 5. Estado INICIANDO; a página atualiza sozinha. 6. Quando o Kea entrega IP e a porta 3389 responde, estado DISPONIVEL e o comando `xfreerdp` aparece. |
| Alternativas | 2a. Cota ou capacidade esgotada: recusa auditada. 2b. Mesma chave: devolve a instância existente. 4a. Agente recusa: FALHA com motivo. 4b. Agente não confirma: permanece EM_CRIACAO com o erro; a consulta de estado reconcilia (FALHA após 4 min sem a VM). |
| Resultado | Desktop acessível só ao proprietário (e administrador) |

## UC-05 – Ligar, desligar e excluir desktop

| | |
| --- | --- |
| Ator | Proprietário ou administrador |
| Fluxo principal | Ligar (só DESLIGADA, reconfere capacidade), Desligar (ACPI, aguarda até 30 s), Excluir (só desligada; mídias fora da pasta da instância bloqueiam a exclusão, ISO é ejetada antes) |
| Alternativas | Usuário não proprietário: SecurityException auditada. Ação incompatível com o estado: recusa. |
| Resultado | Excluir remove clone e disco de alterações; a base e outras VMs nunca são tocadas |

## UC-06 – Emitir, renovar e revogar certificado

| | |
| --- | --- |
| Ator | Operador ou administrador (inicializar CA: administrador) |
| Fluxo principal | Emitir: CN e SAN validados, chave RSA 2048, CSR, assinatura pela CA, opcionalmente ativa no Apache. Renovar: novo serial a partir do mesmo CSR, anterior revogado como `superseded`, CRL publicada, Apache recarregado se usar o certificado. Revogar: entra na CRL, publicada em `http://192.168.100.10/pki/`. |
| Alternativas | CN inválido, serial inválido, certificado já revogado: recusa. Falha do `apache2ctl configtest`: Apache não é recarregado. |
| Resultado | Cliente que confia na CA aceita o certificado válido e recusa o revogado ou com nome errado |

## UC-07 – Testar confiança TLS

| | |
| --- | --- |
| Ator | Qualquer perfil |
| Fluxo principal | Informa host e porta (443 Apache ou 8443 painel). O backend resolve pelo BIND interno, conecta com SNI, valida cadeia, nome e CRL. |
| Resultado | `Verify return code: 0 (ok)`, `62 (hostname mismatch)` ou `23 (certificate revoked)` |

## UC-08 – Enviar mensagem de teste

| | |
| --- | --- |
| Ator | Operador ou administrador com a caixa remetente atribuída |
| Fluxo principal | 1. Escolhe a caixa, destinatário, assunto e texto. 2. Postfix aceita (evidência 1). 3. Cópia gravada em Enviados por IMAP (evidência 2). 4. Busca pelo cabeçalho `X-Console-N2-Id` na INBOX do destinatário por 10 s (evidência 3). |
| Alternativas | Caixa não atribuída: recusa auditada. Destinatário externo: entrega não verificável, informado. |

## UC-09 – Consultar e exportar auditoria

| | |
| --- | --- |
| Ator | Administrador (tudo) ou operador (só as próprias ações) |
| Fluxo principal | Filtra por usuário, resultado e texto; página de 50; exporta CSV com os mesmos filtros |
| Alternativas | Leitor: acesso negado auditado |
| Resultado | Exportação registrada como EXPORTAR_CSV; células iniciadas por `= + - @` neutralizadas |

## UC-10 – Recuperar o SSH parado

| | |
| --- | --- |
| Ator | Administrador |
| Pré-condições | Agente de serviços ativo (HTTP 8090, independente do SSH) |
| Fluxo principal | 1. Para o SSH pelo painel (tarefa via agente). 2. A coleta falha; após 3 ciclos o painel marca dados desatualizados e serviços como desconhecidos. 3. Inicia o SSH pelo painel; o agente executa `systemctl start ssh`. 4. A coleta volta no ciclo seguinte. |
| Contingência | Se o agente também estiver parado: console da VM no VirtualBox, `sudo systemctl start ssh console-agent`. |

## UC-11 – Recuperação após reinício do backend

| | |
| --- | --- |
| Ator | Sistema |
| Fluxo principal | Ao iniciar: Flyway aplica migrações pendentes; tarefas SOLICITADA/EM_EXECUCAO são reconciliadas com o estado do serviço (CONCLUIDA ou RESULTADO_DESCONHECIDO); instâncias VDI ativas são consultadas no agente e ajustadas. Cada ajuste gera evento RECONCILIAR do usuário SISTEMA. |

## UC-12 – Restaurar configuração

| | |
| --- | --- |
| Ator | Administrador |
| Fluxo principal | Em Serviços, histórico de versões; Restaurar aplica o valor anterior com o mesmo fluxo de validação, e a restauração vira nova versão |
| Alternativa | Validação falha: arquivo volta ao backup, resultado RECUSADO |
