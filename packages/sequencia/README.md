# sequencia

Detector de lacunas num fluxo numerado e gerador de etiquetas (ZPL e prévia SVG). Java puro, sem dependências.

**O problema:** o sistema que envia a sequência de produção às vezes pula um número. Sem aviso, a peça daquela
sequência não é separada e só se descobre na linha.

```java
var d = new DetectorDeLacunas(1, 9999, 50);
d.receber(10);   // Primeiro[seq=10]
d.receber(13);   // Lacuna[seq=13, faltantes=[11, 12]]
d.receber(11);   // Atrasado[seq=11] → sai da lista
d.faltantes();   // [12]

Zpl.gerar(Etiqueta.faltante(12));   // etiqueta com faixa preta "FALTANTE 0012"
```

- `Evento` é uma interface selada: quem trata os eventos com `switch` é avisado pelo compilador se esquecer um caso.
- Virada do contador (9999 → 1) não é lacuna; lacuna que atravessa a virada é detectada.
- Salto gigante é "fora de ordem", não 5.000 alertas.
- Code 128 implementado a partir da tabela da norma, com teste de soma de módulos e checksum.
- ZPL com `^FH`: `^`, `~` e acentos não quebram o comando.
- `Lote.preparar()` separa válidas e rejeitadas (vazio, zerado, repetido) para a prévia antes de imprimir.

```bash
mvn -pl packages/sequencia test
```
