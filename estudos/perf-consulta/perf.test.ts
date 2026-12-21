import { test } from 'node:test';
import assert from 'node:assert/strict';
import { criarBanco, popular, lenta, rapida, criarIndice, plano } from './consultas.ts';

test('reescrita devolve exatamente o mesmo resultado da versão lenta', () => {
  const db = criarBanco();
  popular(db, { pessoas: 120, dias: 3 });
  for (const dia of ['2026-01-01', '2026-01-02', '2026-01-03', '2026-01-04']) {
    assert.deepEqual(rapida(db, dia).map((l) => ({ ...l })), lenta(db, dia), dia);
  }
  criarIndice(db);
  assert.deepEqual(rapida(db, '2026-01-02').map((l) => ({ ...l })), lenta(db, '2026-01-02'));
});

test('dia sem passagens devolve lista vazia nas duas versões', () => {
  const db = criarBanco();
  popular(db, { pessoas: 10, dias: 1 });
  assert.deepEqual(lenta(db, '2030-01-01'), []);
  assert.deepEqual(rapida(db, '2030-01-01'), []);
});

test('passagem às 23:59:59 entra no dia e 00:00:00 do dia seguinte não entra', () => {
  const db = criarBanco();
  db.exec(`INSERT INTO pessoas VALUES (1, 'Teste', 'X');
    INSERT INTO passagens (pessoa_id, instante, catraca) VALUES (1, '2026-01-01 23:59:59', 'A'), (1, '2026-01-02 00:00:00', 'A');`);
  const [l] = rapida(db, '2026-01-01');
  assert.equal(l.passagens, 1);
  assert.equal(l.ultima, '2026-01-01 23:59:59');
});

test('com índice, o plano usa busca por intervalo e não varredura da tabela', () => {
  const db = criarBanco();
  popular(db, { pessoas: 50, dias: 2 });
  criarIndice(db);
  const p = plano(db, 'SELECT pessoa_id, MIN(instante) FROM passagens WHERE instante >= ? AND instante < ? GROUP BY pessoa_id', '2026-01-01', '2026-01-02');
  assert.ok(p.some((d) => /USING (COVERING )?INDEX ix_passagens_instante_pessoa/.test(d)), p.join(' | '));
  const comFuncao = plano(db, 'SELECT COUNT(*) FROM passagens WHERE pessoa_id = 1 AND substr(instante,1,10) = ?', '2026-01-01');
  assert.ok(!comFuncao.some((d) => /SEARCH .*instante/.test(d)), 'substr na coluna não pode usar o índice por instante');
});

test('versão rápida é ao menos 10× mais rápida num volume médio', () => {
  const db = criarBanco();
  popular(db, { pessoas: 800, dias: 10 });
  const t0 = performance.now(); lenta(db, '2026-01-05'); const tl = performance.now() - t0;
  criarIndice(db);
  const t1 = performance.now(); rapida(db, '2026-01-05'); const tr = performance.now() - t1;
  assert.ok(tl / tr >= 10, `lenta ${tl.toFixed(0)} ms, rápida ${tr.toFixed(1)} ms`);
});
