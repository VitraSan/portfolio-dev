# sequencia

Detector de lacunas num fluxo numerado e gerador de etiquetas (ZPL e prévia SVG), sem dependências.

**O problema:** o sistema que envia a sequência de produção às vezes pula um número. Sem aviso, a peça daquela
sequência não é separada e só se descobre na linha.

```ts
const d = new DetectorDeLacunas({ min: 1, max: 9999, maxSalto: 50 });
d.receber(10);  // primeiro
d.receber(13);  // { tipo: 'lacuna', faltantes: [11, 12] }
d.receber(11);  // { tipo: 'atrasado' } → sai da lista
d.faltantes;    // [12]

zpl(etiquetaFaltante(12));  // etiqueta com faixa preta "FALTANTE 0012"
```

- Virada do contador (9999 → 1) não é lacuna; lacuna que atravessa a virada é detectada.
- Salto gigante é "fora de ordem", não 5.000 alertas.
- Code 128 implementado a partir da tabela da norma, com teste de soma de módulos e checksum.
- ZPL com `^FH`: `^`, `~` e acentos não quebram o comando.
- `prepararLote()` separa válidos e rejeitados (vazio, zerado, repetido) para a prévia antes de imprimir.
