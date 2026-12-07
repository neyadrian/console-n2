# ADR 0004 – Serviço exclusivo: autoridade certificadora com OpenSSL

**Situação:** aceita

## Contexto

O quarto incremento deve ser um serviço de rede exclusivo na turma, com operação pelo painel, configuração persistente, segurança e um experimento de desempenho. O servidor tem 1 vCPU e 2 GiB, e o painel precisava de HTTPS.

## Alternativas consideradas

1. **Arquivos em rede (Samba)**, já instalado no Debian. Exigiria gestão de compartilhamentos, permissões e cotas e um experimento de leitura/escrita concorrente; o Samba estava pronto, mas sem integração.
2. **Autoridade certificadora** com `openssl ca` (categoria 16).
3. **Autoridade certificadora com step-ca ou EJBCA.** Recursos prontos (ACME, OCSP), mas EJBCA é pesado para 2 GiB e ambos deslocariam a autoria para o produto.

## Decisão

Alternativa 2.

## Justificativa

- Resolve um problema real do próprio projeto: HTTPS do painel e do Apache com certificados confiáveis e revogáveis.
- `openssl ca` é leve e transparente (`index.txt`, `serial`, CRL), de modo que a integração própria (validação, renovação, publicação, teste de confiança, auditoria) é a parte construída no projeto.
- O experimento HTTP × HTTPS mede um efeito concreto e relevante para quem usa a CA: o custo do handshake num servidor pequeno.

## Consequências

- Sem OCSP nem ACME; revogação depende da CRL publicada (30 dias de validade, renovada a cada revogação).
- A chave da CA fica no mesmo servidor, protegida por permissão de arquivo; não há HSM nem CA intermediária.
- A categoria foi validada pelo professor (aprovado em aula), registro em [servico-exclusivo-pki.md](../servico-exclusivo-pki.md).
