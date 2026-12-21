# Catálogo de casos de borda

Bugs que encontrei em sistemas de produção industrial (refeitos aqui com dados fictícios).
Cada linha diz o sintoma visto pelo usuário, a causa e o teste que impede a volta do bug.

| # | Sintoma | Causa | Teste que pega |
|---|---|---|---|
| 1 | Produção da madrugada some do relatório do dia | Consulta filtrava por data civil; o 3º turno começa às 23:00 e vai até as 06:00 do dia seguinte | `packages/turno` → "janela + apontar concordam para todos os minutos de um dia" |
| 2 | Apontamento das 00:00 aparecia no dia errado | 00:00 tratado como início do dia, não como meio do 3º turno | `packages/turno` → "00:00 exato pertence ao 3º turno do dia anterior" |
| 3 | Filtro "1º TURNO" não achava registros | Parte gravada com `°` (grau, U+00B0), parte com `º` (ordinal, U+00BA) | `packages/turno` → "normaliza ° (grau) e º (ordinal)" |
| 4 | Fechamento do mês pegava dias errados | Competência de RH vai de 16 a 15, não de 1 a 30 | `packages/turno` → "competência 16 a 15" |
| 5 | Peça faltou na linha sem ninguém saber | Sistema de origem pulou um número de sequência | `packages/sequencia` → "salto gera lacuna com os números faltantes" |
| 6 | Alerta falso de 9.998 faltantes | Contador dá a volta de 9999 para 1 | `packages/sequencia` → "virada 9999 → 1 não é lacuna" |
| 7 | Etiqueta impressa com código "0" | Gerador não validava barcode vazio ou zerado | `packages/sequencia` → "validação barra barcode vazio, zerado e repetido" |
| 8 | Impressora cortou a etiqueta no meio | Texto com `^` terminava o comando ZPL | `packages/sequencia` → "ZPL escapa ^, ~ e acentos" |
| 9 | Alarme disparando por um pacote perdido | Uma falha isolada já virava "FORA" | `apps/painel-saude` → "uma falha isolada não dispara alarme" |
| 10 | Botão de restart clicado 5 vezes reiniciou 5 vezes | Sem intervalo mínimo entre restarts | `apps/painel-saude` → "restart executa só o comando configurado e respeita a espera" |
| 11 | OCR perdeu 1 caractere e acusou 6 erros | Comparação posição a posição desloca tudo | `apps/ocr-poka-yoke` → "caractere perdido pelo OCR conta como 1 diferença" |
| 12 | O lido como 0 reprovava etiqueta boa | OCR confunde letras e dígitos parecidos | `apps/ocr-poka-yoke` → "O lido no lugar de 0 é corrigido" |
| 13 | Migração de senha travou o login de todo mundo | Erro ao gravar hash novo derrubava a autenticação | `packages/lazy-rehash` → "falha ao gravar o hash novo NÃO impede o login" |
| 14 | Senha voltou a ser gravada em texto puro | A tela de troca de senha não passava pela rotina de hash | `packages/lazy-rehash` → "troca de senha grava hash, nunca texto puro" |
| 15 | Tela de passagens levava 35 s | N+1, função na coluna do WHERE e falta de índice | `estudos/perf-consulta` → "versão rápida é ao menos 10× mais rápida" |
| 16 | Último registro do dia (23:59:59) sumia ou duplicava | Fim do intervalo inclusivo vs. exclusivo | `estudos/perf-consulta` → "passagem às 23:59:59 entra no dia" |
| 17 | Assistente executou ação sem o usuário pedir | Ferramenta de escrita rodava direto | `apps/chat-confirmacao` → "escrita para e só executa depois de confirmar" |
| 18 | Teste "verde" que não testava nada | `==` frouxo: `1 == "1"`, `0 == false` | `packages/mini-teste` → "igual FALHA em todos os casos que um == frouxo deixaria passar" |

## Heurísticas que uso para achar esses casos

- **Limites de tempo:** 00:00, 23:59:59, virada de mês e de ano, 29/02, mudança de turno, dia de corte.
- **Contadores:** primeiro valor, valor máximo, volta para o mínimo, repetição, chegada fora de ordem.
- **Texto:** vazio, só espaço, "0", acento, caractere parecido (° º, O 0, I 1), caractere de controle do protocolo.
- **Concorrência humana:** clique duplo, duas abas, ação repetida antes de terminar a primeira.
- **Falha parcial:** a ação principal deu certo e a secundária (log, migração, e-mail) falhou.
