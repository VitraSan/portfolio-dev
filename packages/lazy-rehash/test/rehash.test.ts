import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { entrar, trocarSenha, gerarHash, formatoDe, repositorioEmMemoria, type Repositorio } from '../src/index.ts';

const md5 = (s: string) => createHash('md5').update(s).digest('hex');

test('detecta o formato armazenado', async () => {
  assert.equal(formatoDe('minhasenha'), 'texto');
  assert.equal(formatoDe(md5('x')), 'md5');
  assert.equal(formatoDe(await gerarHash('senha-forte-1')), 'scrypt');
});

test('senha em texto puro entra e é migrada no mesmo login', async () => {
  const repo = repositorioEmMemoria([{ login: 'ana', senha: 'senha-antiga-1' }]);
  assert.deepEqual(await entrar(repo, 'ana', 'senha-antiga-1'), { ok: true, migrado: true });
  const [u] = repo.dump();
  assert.equal(formatoDe(u.senha), 'scrypt');
  assert.ok(!u.senha.includes('senha-antiga-1'));
  assert.deepEqual(await entrar(repo, 'ana', 'senha-antiga-1'), { ok: true, migrado: false }, 'segundo login já usa o hash');
});

test('senha em MD5 entra e é migrada', async () => {
  const repo = repositorioEmMemoria([{ login: 'bia', senha: md5('outra-senha-2') }]);
  assert.equal((await entrar(repo, 'bia', 'outra-senha-2')).ok, true);
  assert.equal(formatoDe(repo.dump()[0].senha), 'scrypt');
});

test('senha errada não entra e não migra', async () => {
  const repo = repositorioEmMemoria([{ login: 'caio', senha: 'texto-puro-3' }]);
  assert.deepEqual(await entrar(repo, 'caio', 'errada'), { ok: false, motivo: 'credenciais inválidas' });
  assert.equal(repo.dump()[0].senha, 'texto-puro-3');
});

test('usuário inexistente recebe a mesma resposta de senha errada', async () => {
  const repo = repositorioEmMemoria([]);
  assert.deepEqual(await entrar(repo, 'ninguem', 'x'), { ok: false, motivo: 'credenciais inválidas' });
});

test('login aceita maiúscula e espaço em volta', async () => {
  const repo = repositorioEmMemoria([{ login: 'davi', senha: 'texto-puro-4' }]);
  assert.equal((await entrar(repo, '  DAVI ', 'texto-puro-4')).ok, true);
});

test('falha ao gravar o hash novo NÃO impede o login', async () => {
  const base = repositorioEmMemoria([{ login: 'eva', senha: 'texto-puro-5' }]);
  const quebrado: Repositorio = { buscar: base.buscar, gravarSenha: async () => { throw new Error('tabela bloqueada'); } };
  assert.deepEqual(await entrar(quebrado, 'eva', 'texto-puro-5'), { ok: true, migrado: false, avisoMigracao: 'tabela bloqueada' });
});

test('hash com parâmetros antigos é regravado com os atuais', async () => {
  const fraco = await gerarHash('senha-forte-6', { N: 2 ** 10, r: 8, p: 1, tamanho: 32 });
  const repo = repositorioEmMemoria([{ login: 'fabi', senha: fraco }]);
  assert.deepEqual(await entrar(repo, 'fabi', 'senha-forte-6'), { ok: true, migrado: true });
  assert.match(repo.dump()[0].senha, /N=16384/);
});

test('troca de senha grava hash, nunca texto puro', async () => {
  const repo = repositorioEmMemoria([{ login: 'gil', senha: 'texto-puro-7' }]);
  await trocarSenha(repo, 'gil', 'texto-puro-7', 'nova-senha-forte');
  assert.equal(formatoDe(repo.dump()[0].senha), 'scrypt');
  assert.equal((await entrar(repo, 'gil', 'nova-senha-forte')).ok, true);
  await assert.rejects(trocarSenha(repo, 'gil', 'nova-senha-forte', 'curta'), /8 caracteres/);
});

test('dois hashes da mesma senha são diferentes (sal aleatório)', async () => {
  assert.notEqual(await gerarHash('mesma-senha-8'), await gerarHash('mesma-senha-8'));
});
