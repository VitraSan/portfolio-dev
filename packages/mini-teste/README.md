# mini-teste

Harness de testes mínimo para ambientes sem framework (nasceu num sistema legado em CFML).

A ideia central: **um harness só merece confiança se houver teste provando que ele falha quando deve.**
Por isso os testes deste pacote usam o `node:test` como juiz independente e verificam que `igual()` reprova
`1` vs `"1"`, `0` vs `false`, `null` vs `undefined`, `0` vs `-0`, `"ABC "` vs `"ABC"` e `"1º"` vs `"1°"`.

```ts
const s = new Suite();
s.teste('soma', () => igual(2 + 2, 4));
console.log(relatorio(await s.rodar()));
```

Limite conhecido e documentado em teste: um teste sem nenhuma asserção passa.
