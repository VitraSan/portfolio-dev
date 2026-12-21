import { test } from 'node:test';
import assert from 'node:assert/strict';
import { conferir, corrigirPeloFormato, limpar, digitoVerificadorVin, vinValido } from '../public/conferencia.js';

const VIN = '1M8GDM9AXKP042788';

test('limpar tira espaço, hífen, acento e deixa maiúsculo', () => {
  assert.equal(limpar(' ab-12 ç '), 'AB12C');
});

test('O lido no lugar de 0 é corrigido quando o esperado tem dígito ali', () => {
  assert.equal(corrigirPeloFormato('AB1O3', 'AB103'), 'AB103');
  assert.equal(corrigirPeloFormato('0B103', 'OB103'), 'OB103');
  assert.equal(conferir('1M8GDM9AXKPO42788', VIN).confere, true);
});

test('confere mesmo com lixo em volta da leitura', () => {
  assert.equal(conferir(`LOTE: ${VIN} |\n`, VIN).confere, true);
});

test('caractere realmente diferente não confere e mostra a posição', () => {
  const r = conferir('1M8GDM9AXKPX42788', VIN);
  assert.equal(r.confere, false);
  assert.deepEqual(r.diferencas, [11]);
  assert.equal(r.lido, '1M8GDM9AXKPX42788');
});

test('caractere perdido pelo OCR conta como 1 diferença, sem deslocar o resto', () => {
  const r = conferir('1M8GDMAXKP042788', VIN); // sumiu o 9
  assert.deepEqual(r.diferencas, [6]);
  assert.equal(r.lido, '1M8GDM_AXKP042788');
});

test('caractere a mais no meio também é 1 diferença', () => {
  assert.equal(conferir('1M8GDM9AXXKP042788', VIN).diferencas.length, 1);
});

test('correção de O/0 não pode mascarar troca de letra por letra', () => {
  assert.equal(conferir('ABCX', 'ABCD').confere, false);
});

test('leitura vazia ou esperado vazio não conferem', () => {
  assert.equal(conferir('', 'ABCD').motivo, 'nada foi lido');
  assert.equal(conferir('ABC', '  ').motivo, 'valor esperado vazio');
  assert.equal(conferir('ABC', 'ABCD').confere, false);
});

test('dígito verificador do VIN', () => {
  // exemplo clássico da norma: 1M8GDM9AXKP042788 (dígito X)
  assert.equal(digitoVerificadorVin(VIN), 'X');
  assert.equal(vinValido(VIN), true);
  assert.equal(vinValido('1M8GDM9A1KP042788'), false);
  assert.equal(digitoVerificadorVin('1M8GDM9AXKP04278'), null, '16 caracteres');
  assert.equal(digitoVerificadorVin('1M8GDM9AXKP04278O'), null, 'letra O não existe em VIN');
});
