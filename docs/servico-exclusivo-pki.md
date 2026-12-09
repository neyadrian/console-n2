# Serviço exclusivo: autoridade certificadora interna (categoria 16)

## Registro

| Campo | Valor |
| --- | --- |
| Responsável | Ney Adrian |
| Categoria | 16 – Autoridade certificadora |
| Software | OpenSSL 3.5 (`openssl ca`), Apache 2.4 (`mod_ssl`) como serviço consumidor, Tomcat do próprio painel |
| Problema | Os serviços do laboratório usam texto claro ou certificados autoassinados que o cliente aceita "às cegas". Não há como revogar uma chave comprometida nem saber quais certificados estão em uso. |
| Operações no console | Inicializar a CA; emitir certificado de serviço (CN + SAN DNS/IP, validade 30–825 dias, ativação opcional no Apache); renovar (mesma chave, novo serial, anterior revogado como `superseded`); revogar; gerar e publicar a CRL; baixar o certificado raiz; testar a confiança TLS de um host (cadeia, nome, CRL) em 443 ou 8443 |
| Recursos | Debian existente (CA em `/etc/pki/ca-n2`, publicação em `http://192.168.100.10/pki/`), nenhum pacote extra além de `openssl` e `mod_ssl` |
| Utilidade empresarial | O laboratório do IFCE, como qualquer empresa com vários serviços internos (site, correio, painel administrativo), precisa que os clientes confiem neles sem aceitar alertas de certificado e que uma chave comprometida possa ser invalidada. A CA interna centraliza emissão, renovação e revogação, publica a CRL e permite verificar pelo console quais certificados estão válidos, sem custo de certificados públicos para nomes que só existem na rede interna (`empresa.test`). |
| Testes | T-PKI-01 a T-PKI-07 em [testes.md](testes.md) |
| Hipótese, carga e comparação (§8.5) | Ver [Hipótese de desempenho](#hipótese-de-desempenho), [Método](#método) e [Resultados](#resultados): mesmo site por HTTP e por HTTPS com certificado desta CA, sob carga controlada |
| Exclusividade | Categoria 16 da lista do enunciado (§8.4), validada para este projeto junto com a escolha |
| Validação do professor | Aprovada em aula pelo Prof. Matias; registrada no repositório em 07/12/2026 (commit `f97763d`) |

Esta categoria não repete a base nem os outros incrementos: o HTTPS do painel é consequência da CA, não o serviço em si; o serviço é o ciclo de vida dos certificados e a verificação de confiança.

## Arquitetura do módulo

- `PkiService` chama operações fixas do `n2-priv` (`pki-ca-info`, `pki-indice`, `pki-inicializar`, `pki-emitir`, `pki-revogar`, `pki-renovar`, `pki-raiz`, `pki-testar-tls`) via `SshService.priv`; os argumentos (CN `^[a-zA-Z0-9.-]{3,64}$`, IPv4, serial hexadecimal, validade 30–825) são validados no painel e de novo no `n2-priv`. Cada operação audita `PKI:<cn>` ou `PKI:SERIAL-<n>`.
- Estado da CA: `index.txt` (V/R/E), `serial`, `crlnumber`, `newcerts/<serial>.pem`. O painel lê esse registro; não há cópia no banco.
- A CRL tem validade de 30 dias (`default_crl_days`) e é regenerada em toda revogação/renovação. Ela e o certificado raiz são publicados pelo Apache em `/pki/`, onde clientes podem buscá-los.
- O certificado do próprio painel (`console.empresa.test`, serial 1003) foi emitido por esta CA no `instalar.sh`.

## Hipótese de desempenho

> No Debian (1 vCPU), o custo do TLS está concentrado no **handshake**. Com conexões reaproveitadas (keep-alive) a vazão do HTTPS fica no máximo 25 % abaixo do HTTP; com uma conexão nova por requisição a perda passa de 40 % a partir de concorrência 4, e o HTTPS atinge um teto de vazão que não cresce com mais clientes.

## Método

- **Cliente:** Windows (host), Python 3.14, [`infra/experimentos/tls_bench.py`](../infra/experimentos/tls_bench.py), via host-only `192.168.56.10`.
- **Servidor:** Apache 2.4.69 no Debian, mesma página (`/`, 2 773 bytes) em HTTP 80 e HTTPS 443 (`site.empresa.test`, RSA 2048, TLS 1.3, `TLS_AES_256_GCM_SHA384`). O cliente valida cadeia e nome antes de medir.
- **Fatores:** protocolo (HTTP, HTTPS) × conexão (nova por requisição, keep-alive) × concorrência (1, 4, 16).
- **Carga controlada:** 320 requisições por cenário após 3 de aquecimento por worker; 1 s de pausa entre cenários; 3 rodadas completas (36 execuções, 11 520 requisições). Apache com `MaxKeepAliveRequests 100` (o cliente reabre a conexão quando o servidor fecha).
- **Métricas:** requisições/s, latência p50/p95/máx, erros. CPU do Debian com `vmstat 1` durante os cenários de concorrência 16.
- O painel (JVM) continuou ativo na mesma VM, coletando métricas a cada 4 s: é ruído presente em todas as rodadas.

## Resultados

Mediana das 3 rodadas, 0 erros em todos os cenários (dados brutos em [`evidencias/pki/tls_bench.csv`](../evidencias/pki/tls_bench.csv)).

| Concorrência | Conexão | HTTP req/s | HTTPS req/s | Δ vazão | HTTP p50 / p95 (ms) | HTTPS p50 / p95 (ms) |
|---|---|---|---|---|---|---|
| 1 | nova | 81 | 59 | −27 % | 12,6 / 13,4 | 16,6 / 20,1 |
| 1 | keep-alive | 1229 | 1080 | −12 % | 0,6 / 0,9 | 0,7 / 1,0 |
| 4 | nova | 303 | 151 | −50 % | 12,6 / 16,4 | 25,1 / 35,2 |
| 4 | keep-alive | 1373 | 1157 | −16 % | 3,0 / 5,2 | 3,2 / 5,7 |
| 16 | nova | 365 | 123 | −66 % | 38,8 / 43,0 | 111,9 / 155,9 |
| 16 | keep-alive | 1175 | 880 | −25 % | 11,6 / 22,1 | 9,7 / 20,8 |

CPU ociosa do Debian durante a carga com concorrência 16 ([`cpu_durante_carga.txt`](../evidencias/pki/cpu_durante_carga.txt)): 0 % em todo o intervalo do HTTPS com conexões novas (148 req/s); 0 % também durante os ~3 s do HTTP com conexões novas (390 req/s) e os ~2 s do HTTPS keep-alive (1 137 req/s), voltando a 85–100 % ao terminar.

## Análise

1. **A hipótese se confirma.** Com keep-alive a perda ficou entre 12 % e 25 %; com conexões novas foi de 50 % (c=4) e 66 % (c=16).
2. **O gargalo é a única vCPU.** Nos três casos medidos a CPU satura enquanto dura a carga, então a vazão mede o custo de CPU por requisição: ≈ 6,8 ms no HTTPS com conexão nova (1/148), ≈ 2,6 ms no HTTP com conexão nova (1/390) e ≈ 0,9 ms no HTTPS reaproveitado (1/1137). O handshake TLS 1.3 com RSA 2048 custa portanto cerca de **4 ms de CPU** por conexão nesta VM; a cifragem simétrica de uma página de 2,7 KB é desprezível em comparação.
3. **Teto do HTTPS com conexões novas.** Passou de 151 req/s (c=4) para 123 req/s (c=16): mais clientes só aumentam a fila, e o p95 sobe de 35 ms para 156 ms. O HTTP ainda ganhou um pouco (303 → 365) porque cada conexão custa menos CPU.
4. **Latência com um cliente.** Os ~12 ms do HTTP com conexão nova são dominados pelo estabelecimento/fechamento TCP através da host-only do VirtualBox no Windows, não pelo Apache (com keep-alive a mesma página sai em 0,6 ms). O TLS acrescenta ~4 ms, coerente com o custo de CPU acima.
5. **Consequência prática:** para serviços do laboratório servidos por HTTPS, manter keep-alive habilitado (padrão do Apache) e, se houver muitos clientes de conexão curta, preferir chave ECDSA P-256 (assinatura mais barata que RSA 2048) ou mais vCPUs para o Debian.

### Limites observados

- Um só cliente físico gera a carga; o próprio Windows e a pilha da host-only influenciam a latência absoluta. Os valores servem para **comparar** os cenários, não para prever a capacidade de outro servidor.
- O handshake medido é TLS 1.3 sem retomada de sessão (cada conexão nova faz handshake completo); clientes reais com retomada teriam custo menor.
- Não foi comparado ECDSA × RSA (sugestão de continuação: emitir pelo painel um certificado ECDSA e repetir o cenário "nova, c=16").

## Falha controlada e recuperação

| Etapa | Ação | Resultado | Evidência |
| --- | --- | --- | --- |
| Nome errado | Teste TLS do painel em `site.empresa.test:8443` (porta do painel, certificado `console.empresa.test`) | `Verify return code: 62 (hostname mismatch)` | `evidencias/pki/falha-1-nome.txt`, `tls-nome-errado.png` |
| Certificado revogado | `openssl s_server` temporário em `127.0.0.1:9443` com o certificado 1001 (revogado) | Sem CRL o cliente aceita (`0 (ok)`); com a CRL publicada, `23 (certificate revoked)` | `evidencias/pki/falha-2-revogado.txt` |
| Reemissão | Painel emite novo certificado para `descartavel.empresa.test` (serial 1004) | Mesmo servidor de teste com o novo certificado: `0 (ok)` com CRL | `evidencias/pki/falha-3-reemissao.txt`, `pki-reemitido.png` |
| Renovação em produção | Painel renova o serial 1002 usado pelo Apache | Serial 1006 emitido, 1002 revogado (`superseded`), Apache recarregado; teste TLS mostra a nova validade | `evidencias/pki/renovacao.txt`, `pki-renovado.png` |

O passo "revogado" mostra por que o teste do painel usa `-crl_check`: sem consultar a CRL, um certificado revogado ainda é aceito. Clientes reais (navegadores) precisam da CRL publicada ou de OCSP para obter a mesma proteção; OCSP não foi implementado.

## Confiança do cliente

- Windows: o experimento valida a cadeia com `ca-root.crt` baixado de `http://192.168.56.10/pki/ca-root.crt`.
- Ubuntu: importar a CA no sistema (`update-ca-certificates`) e no Firefox; então `https://site.empresa.test` e `https://console.empresa.test:8443` abrem sem alerta. Passo manual executado em 07/12/2026 (T-PKI-07, `evidencias/pki/ubuntu-confianca.txt`).
