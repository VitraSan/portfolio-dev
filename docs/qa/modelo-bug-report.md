# Modelo de relato de defeito

**Título:** [Módulo] O que acontece de errado, em uma frase
_Ex.: [Etiquetas] Lote com barcode "0" imprime etiqueta em vez de ser rejeitado_

| Campo | Valor |
|---|---|
| Ambiente | homologação / produção, versão ou commit |
| Severidade | bloqueante · alta · média · baixa |
| Frequência | sempre · intermitente (n de m tentativas) |
| Encontrado por | teste exploratório · regressão · usuário |

## Passos para reproduzir
1. ...
2. ...
3. ...

## Resultado esperado
...

## Resultado obtido
... (anexar print, log, requisição/resposta)

## Dados usados
Os dados mínimos que reproduzem o problema. Nunca dados pessoais reais.

## Análise (quando já se sabe)
- Causa provável:
- Onde no código:
- Desde quando (commit, deploy):

## Critério de aceite da correção
- [ ] o cenário acima passa
- [ ] teste automatizado cobrindo o cenário
- [ ] casos vizinhos verificados (listar)

---

## Exemplo preenchido

**[Etiquetas] Lote com barcode "0" imprime etiqueta em vez de ser rejeitado**

Severidade **alta**, frequência **sempre**.

1. Importar um lote em que uma linha tem o código `0`.
2. Abrir a prévia e mandar imprimir.

**Esperado:** a linha aparece como rejeitada na prévia, com o motivo "barcode zerado", e não é impressa.
**Obtido:** a etiqueta sai com o código de barras `0` e é colada na peça.
**Causa:** a validação só checava string vazia.
**Aceite:** `validar()` rejeita `""`, `"   "`, `"0"` e `"0000"`, e aceita `"1000"` (teste em `packages/sequencia`).
