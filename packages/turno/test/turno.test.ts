import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  apontar, janelaDoDia, competencia, normalizarOrdinal, validarTurnos, somarDias, type Turno,
} from '../src/index.ts';

const GRADE: Turno[] = [
  { nome: '1T', inicio: '06:00', fim: '15:48' },
  { nome: '2T', inicio: '15:48', fim: '23:00' },
  { nome: '3T', inicio: '23:00', fim: '06:00' },
];

test('apontamento no meio do 1º turno fica no próprio dia', () => {
  assert.deepEqual(apontar('2026-03-01T10:00', GRADE), {
    turno: '1T', diaOperacional: '2026-03-01', instante: '2026-03-01T10:00',
  });
});

test('00:00 exato pertence ao 3º turno do dia anterior', () => {
  const r = apontar('2026-03-02T00:00', GRADE);
  assert.equal(r?.turno, '3T');
  assert.equal(r?.diaOperacional, '2026-03-01');
  assert.equal(r?.instante, '2026-03-02T00:00', 'o instante real não pode ser alterado');
});

test('limites: início é inclusivo, fim é exclusivo', () => {
  assert.equal(apontar('2026-03-01T15:48', GRADE)?.turno, '2T');
  assert.equal(apontar('2026-03-01T15:47', GRADE)?.turno, '1T');
  assert.equal(apontar('2026-03-02T05:59', GRADE)?.diaOperacional, '2026-03-01');
  assert.deepEqual(apontar('2026-03-02T06:00', GRADE)?.diaOperacional, '2026-03-02');
});

test('madrugada da virada de ano volta para 31/12', () => {
  assert.equal(apontar('2027-01-01T02:00', GRADE)?.diaOperacional, '2026-12-31');
});

test('madrugada de 01/03 em ano bissexto volta para 29/02', () => {
  assert.equal(apontar('2028-03-01T01:00', GRADE)?.diaOperacional, '2028-02-29');
  assert.equal(apontar('2026-03-01T01:00', GRADE)?.diaOperacional, '2026-02-28');
});

test('instante em lacuna da grade retorna null', () => {
  const comIntervalo: Turno[] = [{ nome: 'A', inicio: '07:00', fim: '12:00' }, { nome: 'B', inicio: '13:00', fim: '17:00' }];
  assert.equal(apontar('2026-03-01T12:30', comIntervalo), null);
});

test('entradas inválidas são rejeitadas em vez de virar data errada', () => {
  assert.throws(() => apontar('2026-02-30T10:00', GRADE), /inexistente/);
  assert.throws(() => apontar('01/03/2026 10:00', GRADE), /inválida/);
  assert.throws(() => apontar('2026-03-01T24:00', GRADE), /inválida/);
});

test('grade com sobreposição é recusada', () => {
  assert.throws(
    () => validarTurnos([{ nome: 'A', inicio: '06:00', fim: '16:00' }, { nome: 'B', inicio: '15:00', fim: '23:00' }]),
    /se sobrepõem/,
  );
  assert.doesNotThrow(() => validarTurnos(GRADE));
});

test('janela do dia operacional inclui a madrugada seguinte', () => {
  assert.deepEqual(janelaDoDia('2026-03-01', GRADE), { inicio: '2026-03-01T06:00', fim: '2026-03-02T06:00' });
});

test('janela + apontar concordam para todos os minutos de um dia', () => {
  const { inicio, fim } = janelaDoDia('2026-03-01', GRADE);
  for (let m = 0; m < 48 * 60; m += 7) {
    const dia = somarDias('2026-02-28', Math.floor(m / 1440));
    const min = m % 1440;
    const ts = `${dia}T${String(Math.floor(min / 60)).padStart(2, '0')}:${String(min % 60).padStart(2, '0')}`;
    const dentro = ts >= inicio && ts < fim;
    assert.equal(apontar(ts, GRADE)?.diaOperacional === '2026-03-01', dentro, ts);
  }
});

test('competência 16 a 15', () => {
  assert.deepEqual(competencia('2026-03-15'), { rotulo: '2026-03', inicio: '2026-02-16', fim: '2026-03-15' });
  assert.deepEqual(competencia('2026-03-16'), { rotulo: '2026-04', inicio: '2026-03-16', fim: '2026-04-15' });
  assert.deepEqual(competencia('2026-12-20'), { rotulo: '2027-01', inicio: '2026-12-16', fim: '2027-01-15' });
  assert.deepEqual(competencia('2026-01-05'), { rotulo: '2026-01', inicio: '2025-12-16', fim: '2026-01-15' });
});

test('competência com corte no dia 1 é o mês civil', () => {
  assert.deepEqual(competencia('2028-02-10', 1), { rotulo: '2028-02', inicio: '2028-02-01', fim: '2028-02-29' });
  assert.deepEqual(competencia('2026-12-31', 1), { rotulo: '2026-12', inicio: '2026-12-01', fim: '2026-12-31' });
});

test('competência recusa corte inválido', () => {
  assert.throws(() => competencia('2026-03-01', 31), /diaCorte/);
});

test('normaliza ° (grau) e º (ordinal) para o mesmo texto', () => {
  assert.equal(normalizarOrdinal('1° TURNO'), '1º TURNO');
  assert.equal(normalizarOrdinal('1 º TURNO'), '1º TURNO');
  assert.equal(normalizarOrdinal('2o turno'), '2º turno');
  assert.equal(normalizarOrdinal('3ª semana'), '3ª semana');
  assert.equal(normalizarOrdinal('temperatura 30 graus'), 'temperatura 30 graus');
  assert.equal(normalizarOrdinal('1° TURNO'), normalizarOrdinal('1º TURNO'));
});
