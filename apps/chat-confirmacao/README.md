# chat-confirmacao

Assistente de almoxarifado (dados fictícios) que consulta à vontade, mas **não altera nada sem o usuário confirmar**.
Usa a API do Claude (`claude-opus-5-6`) com o SDK oficial para Java.

```bash
ant auth login      # ou defina ANTHROPIC_API_KEY
mvn -q -pl apps/chat-confirmacao compile exec:java
```

```
você> dá baixa de 200 parafusos M8 para a linha 2
  ⚠ Baixar 200 de PAR-0001 (motivo: linha 2). Confirmar? [s/N] s
assistente> Baixa registrada. Saldo atual: 1000.
```

**Como funciona:** loop manual da Messages API. Ferramenta de leitura roda na hora; ferramenta de escrita vira
ação pendente e o loop para. Confirmar executa; recusar devolve ao modelo um resultado de erro "o usuário recusou".
Todos os resultados de um turno voltam numa única mensagem, e o conteúdo completo da resposta volta ao histórico.
Ferramentas com `strict: true`; fallback automático da API em caso de recusa do classificador.

**Testes:** 8 testes rodam offline com um modelo roteirizado (sem custo e sem rede): nada muda antes da
confirmação, recusa não altera dados, ação sem decisão conta como recusa, erro de negócio volta como `is_error`,
loop de ferramentas tem limite. A integração com a API real não foi exercitada neste repositório.
