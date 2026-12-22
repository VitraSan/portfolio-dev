# Portfólio de dev

Problemas reais que resolvi em sistemas de chão de fábrica, refeitos do zero, com dados fictícios e testes.
Cada pasta é independente e conta o problema, a solução e como ela é testada.
Os projetos de teste e a documentação de QA ficam no [portfolio-qa](https://github.com/VitraSan/portfolio-qa).

[![CI](../../actions/workflows/ci.yml/badge.svg)](../../actions/workflows/ci.yml)

| Projeto | Problema real | O que mostra |
|---|---|---|
| [`packages/turno`](packages/turno) | O 3º turno cruza a meia-noite; a produção da madrugada caía no dia errado | Regras de data com `java.time`; teste que varre 48 horas minuto a minuto |
| [`packages/sequencia`](packages/sequencia) | O sistema de origem pulava uma sequência e faltava peça na linha | Detector de lacuna com virada do contador; Code 128 e ZPL do zero; prévia em SVG |
| [`apps/rastreador`](apps/rastreador) | Ninguém sabia onde estava cada carro nem qual estação segurava a linha | Kafka, PostgreSQL e JPA; evento repetido, fora de ordem ou inválido; painel ao vivo; login com perfis e auditoria; Docker Compose |
| [`apps/painel-saude`](apps/painel-saude) | Serviço caía e só se descobria quando a linha parava | Painel com alarme, restart seguro e E2E com Playwright |
| [`apps/ocr-poka-yoke`](apps/ocr-poka-yoke) | Etiqueta trocada na peça | OCR no servidor e offline; comparação por distância de edição; dígito verificador de VIN |
| [`packages/lazy-rehash`](packages/lazy-rehash) | Senhas antigas em texto puro | Migração para scrypt no próximo login, sem resetar ninguém |
| [`estudos/perf-consulta`](estudos/perf-consulta) | Tela de passagens levava ~35 s | Benchmark reproduzível: de 21 s para 4 ms |
| [`apps/chat-confirmacao`](apps/chat-confirmacao) | Assistente com acesso a dados não pode alterar nada sozinho | Loop de ferramentas com confirmação humana (API do Claude) |

## Rodar

Requer Java 21 e Maven 3.9; o rastreador e a suíte completa usam Docker. No Linux, o OCR também precisa de `sudo apt-get install tesseract-ocr`.

```bash
mvn verify                                              # 137 testes unitários e de integração, sem Docker
mvn verify -Pe2e                                        # mais 44 com navegador, Kafka e PostgreSQL (precisa do Docker)
docker compose -f apps/rastreador/compose.yaml up --build  # rastreador em http://localhost:4300 (login lider, senha demonstracao)
mvn -pl apps/painel-saude spring-boot:test-run@demo     # painel em http://localhost:4100
mvn -pl apps/ocr-poka-yoke spring-boot:run              # OCR em http://localhost:4200
mvn -pl estudos/perf-consulta compile exec:java         # benchmark da consulta (cerca de 1 minuto)
```

## Decisões

- **Framework só onde ajuda.** Os três aplicativos web usam Spring Boot; os pacotes de regra são Java puro (o `lazy-rehash` usa Bouncy Castle para o scrypt).
- **Todo teste de regra de negócio nasceu de um defeito.** O [catálogo de casos de borda](https://github.com/VitraSan/portfolio-qa/blob/main/docs/qa/casos-de-borda.md) liga cada bug ao teste que impede a volta dele.
- **Java 21 na prática.** Records e interfaces seladas no domínio, threads virtuais no painel.
- **A versão anterior continua disponível.** A primeira implementação, em TypeScript, está na tag [`versao-node`](https://github.com/VitraSan/portfolio-dev/tree/versao-node).
- **Dados fictícios.** Nenhum código, nome, tabela ou dado de empresa: só os problemas e as soluções.

## Licença

MIT
