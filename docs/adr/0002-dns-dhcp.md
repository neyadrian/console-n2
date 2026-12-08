# ADR 0002 – DNS e DHCP: BIND 9 e Kea, alterados por script validado

**Situação:** aceita

## Contexto

O laboratório precisava de nomes internos (substituindo `/etc/hosts`) e de DHCP com reservas, sem interferir na NAT nem na rede do host. O painel deve criar/alterar/remover registros e reservas com validação, versão anterior e restauração.

## Alternativas

1. **dnsmasq** para DNS e DHCP juntos. Configuração curta, mas zona reversa, serial e MX menos explícitos; DHCP e DNS acoplados no mesmo processo.
2. **BIND 9 + ISC DHCP.** ISC DHCP está em fim de vida.
3. **BIND 9 + Kea DHCPv4**, editando arquivos e recarregando.
4. **BIND com atualização dinâmica (nsupdate/TSIG) + Kea com API de controle.** Mais elegante, porém mais peças (chaves TSIG, socket de controle) e o arquivo de zona deixa de ser a fonte legível.

## Decisão

Alternativa 3. Toda escrita passa por `alterar_rede.py` (instalado em `/usr/local/lib/console-n2/` e chamado por `sudo -n n2-priv rede ...`): gera um arquivo temporário, valida (`named-checkzone`, `kea-dhcp4 -t` como o usuário da unidade do Kea), guarda a versão anterior, publica, recarrega e confere (serial respondido pelo BIND, `systemctl is-active` do Kea).

## Justificativa

- Os dois são os sugeridos no enunciado, mantidos e documentados; arquivos de zona e JSON do Kea são legíveis e versionáveis.
- Validar antes de publicar garante que uma alteração inválida nunca substitui a configuração válida.
- Kea escuta só em `enp0s3`, longe da NAT e da host-only; BIND sem recursão fora da rede do laboratório.

## Consequências

- Remover uma reserva não revoga a concessão ativa (comportamento do DHCP, documentado no painel).
- Edição manual concorrente dos arquivos no servidor não é detectada; o painel assume ser o único editor.
- A restauração guarda uma versão anterior por arquivo, não um histórico completo.
