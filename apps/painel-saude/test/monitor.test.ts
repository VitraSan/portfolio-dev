import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { once } from 'node:events';
import type { AddressInfo } from 'node:net';
import { Monitor, classificar, checar, type Checagem } from '../src/monitor.ts';

const OK: Checagem = { ok: true, status: 200, ms: 50 };
const FALHA: Checagem = { ok: false, ms: 10, erro: 'conexão recusada' };

function monitorCom(respostas: Checagem[], opcoes = {}) {
  const executados: string[][] = [];
  const m = new Monitor(
    [{ id: 'api', nome: 'API', url: 'http://127.0.0.1:1/health', reiniciar: { comando: 'node', args: ['x.js'] } }],
    { checar: async () => respostas.shift() ?? OK, executar: (c, a) => executados.push([c, ...a]), ...opcoes },
  );
  return { m, executados };
}

test('classificar: no ar, lento e fora', () => {
  assert.equal(classificar({ ok: true, ms: 100 }), 'NO_AR');
  assert.equal(classificar({ ok: true, ms: 2000 }, 1500), 'LENTO');
  assert.equal(classificar({ ok: false, ms: 0 }), 'FORA');
});

test('uma falha isolada não dispara alarme; duas seguidas disparam', async () => {
  const { m } = monitorCom([OK, FALHA, OK, FALHA, FALHA]);
  await m.rodada(); assert.equal(m.situacao()[0].estado, 'NO_AR');
  await m.rodada(); assert.equal(m.alarme, false, 'falha isolada');
  await m.rodada(); assert.equal(m.situacao()[0].falhasSeguidas, 0);
  await m.rodada(); await m.rodada();
  assert.equal(m.situacao()[0].estado, 'FORA');
  assert.equal(m.alarme, true);
});

test('restart executa só o comando configurado e respeita a espera', () => {
  const { m, executados } = monitorCom([], { esperaReinicioMs: 30_000 });
  assert.equal(m.reiniciar('api', 1_000), null);
  assert.deepEqual(executados, [['node', 'x.js']]);
  assert.match(m.reiniciar('api', 5_000) ?? '', /aguarde 26 s/);
  assert.equal(m.reiniciar('api', 31_001), null);
  assert.equal(m.reiniciar('nao-existe'), 'serviço não existe');
});

test('serviço reiniciando continua REINICIANDO até voltar', async () => {
  const { m } = monitorCom([FALHA, FALHA, OK]);
  m.reiniciar('api');
  await m.rodada(); await m.rodada();
  assert.equal(m.situacao()[0].estado, 'REINICIANDO');
  assert.equal(m.alarme, false);
  await m.rodada();
  assert.equal(m.situacao()[0].estado, 'NO_AR');
});

test('configuração inválida é recusada', () => {
  assert.throws(() => new Monitor([{ id: 'A B', nome: 'x', url: 'http://a' }]), /id inválido/);
  assert.throws(() => new Monitor([{ id: 'a', nome: 'x', url: 'http://a' }, { id: 'a', nome: 'y', url: 'http://b' }]), /repetido/);
  assert.throws(() => new Monitor([{ id: 'a', nome: 'x', url: 'não é url' }]));
});

test('checar contra servidor real: 200, 500, timeout e porta fechada', async () => {
  const srv = createServer((req, res) => {
    if (req.url === '/500') { res.statusCode = 500; res.end(); return; }
    if (req.url === '/lento') { setTimeout(() => res.end(), 500); return; }
    res.end('ok');
  }).listen(0);
  await once(srv, 'listening');
  const base = `http://127.0.0.1:${(srv.address() as AddressInfo).port}`;
  try {
    assert.equal((await checar(`${base}/`)).ok, true);
    const r500 = await checar(`${base}/500`);
    assert.deepEqual([r500.ok, r500.erro], [false, 'HTTP 500']);
    assert.equal((await checar(`${base}/lento`, 100)).erro, 'sem resposta em 100 ms');
  } finally {
    srv.closeAllConnections();
    srv.close();
  }
  assert.equal((await checar('http://127.0.0.1:9/', 1000)).ok, false);
});
