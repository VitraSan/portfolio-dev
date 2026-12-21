# turno

Dia operacional, turno e competência para fábricas com turno que cruza a meia-noite.

**O problema:** o 3º turno vai das 23:00 às 06:00. Um apontamento às 00:30 de 02/03 é produção do dia 01/03.
Relatório filtrado por data civil perde a madrugada; tela que mostra o instante real confunde o supervisor.

**A regra:** o banco guarda o instante real; a tela e os relatórios usam o dia operacional.

```ts
import { apontar, janelaDoDia, competencia, normalizarOrdinal } from './src/index.ts';

const grade = [
  { nome: '1T', inicio: '06:00', fim: '15:48' },
  { nome: '2T', inicio: '15:48', fim: '23:00' },
  { nome: '3T', inicio: '23:00', fim: '06:00' },
];
apontar('2026-03-02T00:30', grade);   // { turno: '3T', diaOperacional: '2026-03-01', instante: '2026-03-02T00:30' }
janelaDoDia('2026-03-01', grade);     // { inicio: '2026-03-01T06:00', fim: '2026-03-02T06:00' } → use >= e <
competencia('2026-03-16');            // { rotulo: '2026-04', inicio: '2026-03-16', fim: '2026-04-15' }
normalizarOrdinal('1° TURNO');        // '1º TURNO'  (grau ≠ ordinal)
```

**Testes:** limites inclusivo/exclusivo, 00:00, virada de ano, 29/02, grade com sobreposição, entradas inválidas
e um teste que percorre 48 h de 7 em 7 minutos para garantir que `janelaDoDia` e `apontar` nunca discordam.
