# Documento LaTeX do Console N2

`console-n2.tex` reúne em um único documento toda a documentação de engenharia que está em Markdown em [`docs/`](../README.md): requisitos, casos de uso, infraestrutura e redes, arquitetura, interfaces, segurança, laboratório virtual, serviço exclusivo (PKI), ADRs, implantação, operação, testes, rastreabilidade, guia dos serviços e limitações. `console-n2.pdf` é a versão já compilada (cerca de 60 páginas).

As figuras são as capturas de [`../../evidencias/telas`](../../evidencias/telas), referenciadas por caminho relativo. Se uma imagem não for encontrada, o documento compila mesmo assim e mostra um quadro no lugar dela.

## Compilar no Overleaf

1. Envie o repositório inteiro (Menu › New Project › Import from GitHub, ou um .zip). As pastas `docs/latex` e `evidencias` precisam estar juntas, na mesma posição relativa.
2. Em Menu › Main document, escolha `docs/latex/console-n2.tex`.
3. Compilador: **pdfLaTeX** ou **XeLaTeX** (o preâmbulo detecta qual está em uso).
4. Recompile uma segunda vez para atualizar o sumário e as referências cruzadas.

## Compilar localmente

Com TeX Live ou MiKTeX, dentro desta pasta:

```bash
pdflatex console-n2.tex
pdflatex console-n2.tex   # segunda passada: sumário e referências
```

Também funciona com [Tectonic](https://tectonic-typesetting.github.io/), que baixa os pacotes sozinho e faz as passadas necessárias:

```bash
tectonic console-n2.tex
```

Pacotes usados: `babel` (brazil), `geometry`, `longtable`, `booktabs`, `array`, `listings`, `xstring`, `tikz`, `graphicx`, `float`, `xcolor`, `hyperref`, `iftex` (e `fontspec` + `newunicodechar` no XeLaTeX). Todos fazem parte das distribuições completas.

## Manutenção

O Markdown em `docs/` é a fonte de verdade. Ao mudar um documento lá, atualize o capítulo correspondente aqui e recompile o PDF. Como no resto do repositório, nenhum valor sensível aparece no documento: senhas e tokens são indicados como `<senha>` ou pelo arquivo onde ficam.
