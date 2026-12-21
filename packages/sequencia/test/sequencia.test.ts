import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  DetectorDeLacunas, analisar, PADROES, valoresCode128B, largurasCode128B,
  validar, prepararLote, zpl, svg, etiquetaFaltante, campoZPL,
} from '../src/index.ts';

test('fluxo contínuo não gera alerta', () => {
  assert.deepEqual(analisar([10, 11, 12]).faltantes, []);
});

test('salto gera lacuna com os números faltantes', () => {
  const r = analisar([10, 11, 14]);
  assert.deepEqual(r.eventos.at(-1), { tipo: 'lacuna', seq: 14, faltantes: [12, 13] });
  assert.deepEqual(r.faltantes, [12, 13]);
});

test('número atrasado chega e sai da lista de faltantes', () => {
  const r = analisar([10, 13, 11]);
  assert.equal(r.eventos[2].tipo, 'atrasado');
  assert.deepEqual(r.faltantes, [12]);
});

test('virada 9999 → 1 não é lacuna', () => {
  assert.deepEqual(analisar([9998, 9999, 1, 2]).faltantes, []);
});

test('lacuna atravessando a virada', () => {
  const r = analisar([9998, 2]);
  assert.deepEqual(r.faltantes, [9999, 1]);
});

test('duplicado imediato e reenvio antigo são marcados como duplicados', () => {
  const r = analisar([5, 5, 6, 7, 5]);
  assert.equal(r.eventos[1].tipo, 'duplicado');
  assert.equal(r.eventos[4].tipo, 'duplicado');
  assert.deepEqual(r.faltantes, []);
});

test('salto gigante é tratado como fora de ordem, não como 5000 faltantes', () => {
  const r = analisar([100, 5100], { maxSalto: 50 });
  assert.equal(r.eventos[1].tipo, 'fora-de-ordem');
  assert.deepEqual(r.faltantes, []);
});

test('entrada fora da faixa é recusada', () => {
  const d = new DetectorDeLacunas({ min: 1, max: 99 });
  assert.throws(() => d.receber(0), /fora da faixa/);
  assert.throws(() => d.receber(1.5), /fora da faixa/);
});

test('tabela Code 128: todo padrão soma 11 módulos (stop soma 13)', () => {
  assert.equal(PADROES.length, 107);
  PADROES.forEach((p, i) => {
    const soma = [...p].reduce((a, c) => a + Number(c), 0);
    assert.equal(soma, i === 106 ? 13 : 11, `padrão ${i}`);
  });
  assert.equal(new Set(PADROES).size, 107, 'padrões repetidos');
});

test('Code 128 B: start, dados, checksum e stop', () => {
  // Exemplo clássico "PJJ123C": soma ponderada 879, 879 % 103 = 55
  assert.deepEqual(valoresCode128B('PJJ123C'), [104, 48, 42, 42, 17, 18, 19, 35, 55, 106]);
  const larguras = largurasCode128B('ABC');
  assert.equal(larguras.reduce((a, b) => a + b, 0), 11 * 5 + 13);
  assert.throws(() => valoresCode128B('ção'), /não suportado/);
});

test('validação barra barcode vazio, zerado e repetido', () => {
  assert.equal(validar({ titulo: 'X', barcode: '' }), 'barcode vazio');
  assert.equal(validar({ titulo: 'X', barcode: '   ' }), 'barcode vazio');
  assert.equal(validar({ titulo: 'X', barcode: '0' }), 'barcode zerado');
  assert.equal(validar({ titulo: 'X', barcode: '0000' }), 'barcode zerado');
  assert.equal(validar({ titulo: 'X', barcode: '1000' }), null);
  const lote = prepararLote([
    { titulo: 'A', barcode: '123' }, { titulo: 'B', barcode: '0' }, { titulo: 'C', barcode: ' 123 ' },
  ]);
  assert.equal(lote.validos.length, 1);
  assert.deepEqual(lote.rejeitados.map((r) => r.motivo), ['barcode zerado', 'barcode repetido no lote']);
});

test('ZPL escapa ^, ~ e acentos para não injetar comandos', () => {
  assert.equal(campoZPL('A^XZ~B'), '^FH^FDA_5EXZ_7EB^FS');
  assert.equal(campoZPL('Sequência'), '^FH^FDSequ_C3_AAncia^FS');
  const z = zpl({ titulo: 'Peça^XZ', barcode: 'ABC123' });
  assert.equal(z.match(/\^XZ/g)?.length, 1, 'só pode haver um fim de etiqueta');
  assert.ok(z.startsWith('^XA'));
});

test('etiqueta FALTANTE sai em destaque e com barcode próprio', () => {
  const e = etiquetaFaltante(42);
  assert.equal(e.titulo, 'FALTANTE 0042');
  const z = zpl(e);
  assert.match(z, /\^GB812,90,90/);
  assert.match(z, /\^FR\^FH\^FDFALTANTE 0042/);
  assert.match(z, /\^BCN,110,Y,N,N\^FH\^FDF0042/);
});

test('prévia SVG tem uma barra por elemento preto do código', () => {
  const s = svg({ titulo: 'Teste <1>', barcode: 'AB' });
  const barrasEsperadas = largurasCode128B('AB').filter((_, i) => i % 2 === 0).length;
  const barrasSvg = (s.match(/<rect x="\d+" y="240"/g) ?? []).length;
  assert.equal(barrasSvg, barrasEsperadas);
  assert.match(s, /Teste &lt;1&gt;/);
  assert.throws(() => svg({ titulo: 'X', barcode: '0' }), /zerado/);
});
