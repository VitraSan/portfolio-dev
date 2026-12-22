# turno

Dia operacional, turno e competência para fábricas com turno que cruza a meia-noite. Java puro, com `java.time`.

**O problema:** o 3º turno vai das 23:00 às 06:00. Um apontamento às 00:30 de 02/03 é produção do dia 01/03.
Relatório filtrado por data civil perde a madrugada; tela que mostra o instante real confunde o supervisor.

**A regra:** o banco guarda o instante real; a tela e os relatórios usam o dia operacional.

```java
var grade = GradeDeTurnos.de(
        Turno.de("1T", "06:00", "15:48"),
        Turno.de("2T", "15:48", "23:00"),
        Turno.de("3T", "23:00", "06:00"));

grade.apontar(LocalDateTime.parse("2026-03-02T00:30")); // Optional[Apontamento[turno=3T, diaOperacional=2026-03-01, …]]
grade.janelaDoDia(LocalDate.parse("2026-03-01"));       // [2026-03-01T06:00, 2026-03-02T06:00) → use >= e <
Competencia.de(LocalDate.parse("2026-03-16"));          // Competencia[mes=2026-04, inicio=2026-03-16, fim=2026-04-15]
Ordinais.normalizar("1° TURNO");                        // "1º TURNO"  (grau ≠ ordinal)
```

- Grade com turnos sobrepostos não chega a ser criada: o construtor recusa.
- Instante numa lacuna da grade devolve `Optional.empty()`, não `null`.

**Testes:** limites inclusivo/exclusivo com segundos, 00:00, virada de ano, 29/02, grade com sobreposição
e um teste que percorre 48 h minuto a minuto para garantir que `janelaDoDia` e `apontar` nunca discordam.

```bash
mvn -pl packages/turno test
```
