// Testes do harness usando o test runner do Node como juiz independente.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Suite, igual, verdadeiro, lanca, TesteFalhou, exatamenteIgual, relatorio } from '../src/index.ts';

test('igual passa para valores exatamente iguais', () => {
  igual({ a: [1, 'x', { b: null }] }, { a: [1, 'x', { b: null }] });
  igual(new Date('2026-01-01'), new Date('2026-01-01'));
});

test('igual FALHA em todos os casos que um == frouxo deixaria passar', () => {
  const casos: [unknown, unknown][] = [
    [1, '1'], [0, false], ['', 0], [null, undefined], [0, -0], [[1], ['1']], [{ a: 1 }, { a: 1, b: undefined }],
    ['ABC ', 'ABC'], ['1º', '1°'],
  ];
  for (const [a, b] of casos) {
    assert.throws(() => igual(a, b), TesteFalhou, `${JSON.stringify(a)} vs ${JSON.stringify(b)}`);
  }
});

test('mensagem de falha aponta o caminho do valor diferente', () => {
  assert.equal(exatamenteIgual({ x: [1, { y: 2 }] }, { x: [1, { y: 3 }] }), '$.x[1].y: 2 ≠ 3');
});

test('verdadeiro só aceita true, não valor "truthy"', () => {
  verdadeiro(true);
  assert.throws(() => verdadeiro(1), TesteFalhou);
  assert.throws(() => verdadeiro('sim'), TesteFalhou);
});

test('lanca falha quando a função não lança, ou lança erro diferente', async () => {
  await lanca(() => { throw new Error('ORA-00911: caractere inválido'); }, /ORA-00911/);
  await assert.rejects(lanca(() => 42), TesteFalhou);
  await assert.rejects(lanca(() => { throw new Error('outro'); }, /ORA-/), TesteFalhou);
});

test('suite continua depois de uma falha e conta certo', async () => {
  const s = new Suite();
  s.teste('passa', () => igual(2 + 2, 4));
  s.teste('falha', () => igual(2 + 2, 5));
  s.teste('quebra', () => { throw new TypeError('x is undefined'); });
  s.teste('async passa', async () => igual(await Promise.resolve('ok'), 'ok'));
  const r = await s.rodar();
  assert.equal(r.passou, 2);
  assert.equal(r.falhou, 2);
  assert.match(r.resultados[2].erro!, /^erro inesperado \(TypeError\)/);
  assert.match(relatorio(r), /2 passaram, 2 falharam/);
});

test('suite recusa nome de teste repetido', () => {
  const s = new Suite();
  s.teste('a', () => {});
  assert.throws(() => s.teste('a', () => {}), /repetido/);
});

test('suite sem nenhum assert que falhe mas com teste vazio ainda passa (documentado)', async () => {
  // Limite conhecido: o harness não detecta teste sem asserção. Fica registrado para não haver surpresa.
  const s = new Suite();
  s.teste('vazio', () => {});
  assert.equal((await s.rodar()).passou, 1);
});
