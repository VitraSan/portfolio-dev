# perf-consulta

Reprodução, com SQLite e dados sintéticos, de uma tela de passagens de catraca que levava ~35 s.

```bash
node estudos/perf-consulta/bench.ts 2000 30
```

Resultado nesta máquina (2.000 pessoas × 30 dias = 215.200 passagens):

| Versão | Tempo |
|---|---:|
| 1. Original: N+1, `substr()` na coluna, sem índice | 54.125 ms |
| 2. Só a reescrita, sem índice | 13,8 ms |
| 3. Original com índice | 42.304 ms |
| 4. Reescrita com índice | **7,9 ms** |

**O que a tabela ensina**
- O ganho veio de reescrever, não do índice: a versão 3 mostra que índice em consulta mal escrita quase não ajuda.
- `substr(instante, 1, 10) = ?` impede o uso do índice. `instante >= dia AND instante < dia+1` usa.
- Uma consulta com `GROUP BY` no lugar de uma consulta por pessoa.

**Testes:** as duas versões devolvem exatamente o mesmo resultado; 23:59:59 entra e 00:00:00 do dia seguinte não;
o plano de execução usa o índice; a versão rápida é pelo menos 10× mais rápida.
