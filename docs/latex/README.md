# Documento LaTeX do Console N2

Documento único com toda a documentação de engenharia que está em Markdown em [`docs/`](../README.md), formatado no modelo **IFCETeX2** (abnTeX2, normas do IFCE): capa institucional, sumário, listas de figuras e tabelas, e os capítulos de requisitos, casos de uso, infraestrutura e redes, arquitetura, interfaces, segurança, laboratório virtual, serviço exclusivo (PKI), ADRs, implantação, operação, testes e rastreabilidade, guia dos serviços, **apresentação do projeto (slides e cronograma)** e **licença e direitos autorais**.

`documento.pdf` é a versão já compilada (83 páginas).

## Arquivos

| Arquivo | Conteúdo |
| --- | --- |
| `documento.tex` | Arquivo principal: dados da capa, pacotes complementares e ordem dos capítulos |
| `preambulo.tex` | Classe `abntex2` e pacotes do modelo IFCE |
| `ifcetex2.sty` | Estilo do IFCE (capa, legendas, sumário) |
| `elementos-textuais/fundamentacao-teorica.tex` | Todo o conteúdo do documento |
| `figuras/` | Logotipos da capa e as imagens dos 4 slides (`figuras/slides/`) |
| `Makefile` | Compilação com `make` (pdflatex em três passadas) |

As capturas de tela vêm de [`../../evidencias`](../../evidencias), por caminho relativo. Se uma imagem não for encontrada, o documento compila mesmo assim e mostra um quadro no lugar dela.

## Compilar no Overleaf

1. Envie o repositório inteiro (Menu › New Project › Import from GitHub, ou um .zip). As pastas `docs/latex` e `evidencias` precisam estar juntas, na mesma posição relativa.
2. Em Menu › Main document, escolha `docs/latex/documento.tex`.
3. Compilador: **pdfLaTeX** (recomendado) ou XeLaTeX.
4. Recompile uma segunda vez para atualizar o sumário e as referências cruzadas.

## Compilar localmente

Com TeX Live ou MiKTeX, dentro desta pasta:

```bash
make            # ou: pdflatex documento.tex (duas vezes)
```

Com [Tectonic](https://tectonic-typesetting.github.io/), que baixa os pacotes sozinho:

```bash
tectonic documento.tex
```

## Manutenção

O Markdown em `docs/` é a fonte de verdade. Ao mudar um documento lá, atualize o capítulo correspondente em `elementos-textuais/fundamentacao-teorica.tex` e recompile o PDF. Se os slides mudarem, exporte de novo as imagens de `figuras/slides/` (tema claro, 1920 × 1080). Nenhum valor sensível aparece no documento: senhas e tokens são indicados como `<senha>` ou pelo arquivo onde ficam.

O modelo IFCETeX2 é distribuído sob a LaTeX Project Public License; o conteúdo do documento segue a licença MIT do repositório ([`LICENSE`](../../LICENSE)).
