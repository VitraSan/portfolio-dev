# Portfólio de dev e QA

Problemas reais que resolvi em sistemas de chão de fábrica, refeitos do zero, com dados fictícios e testes.
Cada pasta é independente e conta o problema, a solução e como ela é testada.

[![CI](../../actions/workflows/ci.yml/badge.svg)](../../actions/workflows/ci.yml)

| Projeto | Problema real | O que mostra |
|---|---|---|
| [`packages/turno`](packages/turno) | O 3º turno cruza a meia-noite; a produção da madrugada caía no dia errado | Regras de data sem depender de fuso; teste que varre o dia inteiro |
| [`packages/sequencia`](packages/sequencia) | O sistema de origem pulava uma sequência e faltava peça na linha | Detector de lacuna com virada do contador; Code 128 e ZPL do zero; prévia em SVG |
| [`apps/painel-saude`](apps/painel-saude) | Serviço caía e só se descobria quando a linha parava | Painel com alarme, restart seguro e E2E com Playwright |
| [`apps/ocr-poka-yoke`](apps/ocr-poka-yoke) | Etiqueta trocada na peça | OCR no navegador e offline; comparação por distância de edição; dígito verificador de VIN |
| [`packages/lazy-rehash`](packages/lazy-rehash) | Senhas antigas em texto puro | Migração para scrypt no próximo login, sem resetar ninguém |
| [`estudos/perf-consulta`](estudos/perf-consulta) | Tela de passagens levava ~35 s | Benchmark reproduzível: de 54 s para 8 ms |
| [`apps/chat-confirmacao`](apps/chat-confirmacao) | Assistente com acesso a dados não pode alterar nada sozinho | Loop de ferramentas com confirmação humana (API do Claude) |
| [`packages/mini-teste`](packages/mini-teste) | Ambiente legado sem framework de testes | Harness mínimo com testes que provam que ele falha quando deve |
| [`docs/qa`](docs/qa) | — | Catálogo de casos de borda, modelo de bug report, plano de teste |

## Rodar

Requer Node 22.18 ou mais novo (roda TypeScript direto, sem build).

```bash
npm ci
npm run check                        # typecheck + 75 testes unitários
npx playwright install chromium
npm run e2e                          # E2E do painel e do OCR
node apps/painel-saude/demo/iniciar.ts   # painel em http://localhost:4100
node apps/ocr-poka-yoke/servidor.ts      # OCR em http://localhost:4200
node estudos/perf-consulta/bench.ts      # benchmark da consulta
```

## Decisões

- **Sem framework onde não precisa.** Os servidores usam `node:http`, os testes usam `node:test`, o banco do estudo usa `node:sqlite`. Menos dependência, mais fácil de ler.
- **Todo teste de regra de negócio nasceu de um defeito.** O [catálogo de casos de borda](docs/qa/casos-de-borda.md) liga cada bug ao teste que impede a volta dele.
- **Dados fictícios.** Nenhum código, nome, tabela ou dado de empresa: só os problemas e as soluções.

## Licença

MIT
