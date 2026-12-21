/**
 * Dia operacional, turno e competência.
 *
 * Problema real: o 3º turno começa às 23:00 e termina às 06:00 do dia seguinte.
 * Um apontamento feito às 00:30 de 02/03 pertence ao turno que começou em 01/03.
 * O banco deve guardar o instante real (02/03 00:30); as telas mostram o dia do turno (01/03).
 *
 * Tudo aqui trabalha com "hora de parede" (YYYY-MM-DDTHH:mm), sem fuso,
 * para que o resultado não dependa do fuso da máquina que roda o código.
 */

export interface Turno {
  nome: string;
  /** HH:mm, inclusivo */
  inicio: string;
  /** HH:mm, exclusivo. Se for menor ou igual ao início, o turno cruza a meia-noite. */
  fim: string;
}

export interface Apontamento {
  turno: string;
  /** YYYY-MM-DD do dia em que o turno começou */
  diaOperacional: string;
  /** o instante real, sem alteração */
  instante: string;
}

const RE_DATA_HORA = /^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/;
const RE_HORA = /^([01]\d|2[0-3]):([0-5]\d)$/;

export function minutos(hora: string): number {
  const m = RE_HORA.exec(hora);
  if (!m) throw new RangeError(`hora inválida: "${hora}" (use HH:mm)`);
  return Number(m[1]) * 60 + Number(m[2]);
}

function partes(dataHora: string) {
  const m = RE_DATA_HORA.exec(dataHora);
  if (!m) throw new RangeError(`data/hora inválida: "${dataHora}" (use YYYY-MM-DDTHH:mm)`);
  const [, a, me, d, h, mi] = m;
  const data = `${a}-${me}-${d}`;
  if (!dataValida(data)) throw new RangeError(`data inexistente: "${data}"`);
  const hora = `${h}:${mi}`;
  return { data, min: minutos(hora) };
}

export function dataValida(data: string): boolean {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(data);
  if (!m) return false;
  const [a, me, d] = [Number(m[1]), Number(m[2]), Number(m[3])];
  const dt = new Date(Date.UTC(a, me - 1, d));
  return dt.getUTCFullYear() === a && dt.getUTCMonth() === me - 1 && dt.getUTCDate() === d;
}

/** Soma dias a uma data YYYY-MM-DD (aceita negativos). Usa UTC só como calendário. */
export function somarDias(data: string, dias: number): string {
  const [a, m, d] = data.split('-').map(Number);
  const dt = new Date(Date.UTC(a, m - 1, d + dias));
  return dt.toISOString().slice(0, 10);
}

function cruzaMeiaNoite(t: Turno) {
  return minutos(t.fim) <= minutos(t.inicio);
}

/** Verifica se a grade de turnos não tem sobreposição. Lacunas são permitidas. */
export function validarTurnos(turnos: Turno[]): void {
  if (turnos.length === 0) throw new RangeError('nenhum turno informado');
  const ocupado = new Map<number, string>();
  for (const t of turnos) {
    const ini = minutos(t.inicio);
    const fim = minutos(t.fim);
    const dur = cruzaMeiaNoite(t) ? 1440 - ini + fim : fim - ini;
    for (let i = 0; i < dur; i++) {
      const min = (ini + i) % 1440;
      const outro = ocupado.get(min);
      if (outro) throw new RangeError(`turnos "${outro}" e "${t.nome}" se sobrepõem`);
      ocupado.set(min, t.nome);
    }
  }
}

/**
 * Descobre o turno e o dia operacional de um instante.
 * Retorna null se o instante cair numa lacuna da grade (ex.: intervalo entre turnos).
 */
export function apontar(dataHora: string, turnos: Turno[]): Apontamento | null {
  const { data, min } = partes(dataHora);
  for (const t of turnos) {
    const ini = minutos(t.inicio);
    const fim = minutos(t.fim);
    if (!cruzaMeiaNoite(t)) {
      if (min >= ini && min < fim) return { turno: t.nome, diaOperacional: data, instante: dataHora };
    } else if (min >= ini) {
      return { turno: t.nome, diaOperacional: data, instante: dataHora };
    } else if (min < fim) {
      // parte depois da meia-noite: o turno começou ontem
      return { turno: t.nome, diaOperacional: somarDias(data, -1), instante: dataHora };
    }
  }
  return null;
}

/**
 * Intervalo real [inicio, fim) de um dia operacional, para usar em consultas.
 * Ex.: dia 01/03 com turnos 06:00–15:48 e 23:00–06:00 → 2026-03-01T06:00 até 2026-03-02T06:00.
 * Consultar por `instante >= inicio AND instante < fim` evita perder a madrugada.
 */
export function janelaDoDia(diaOperacional: string, turnos: Turno[]): { inicio: string; fim: string } {
  if (!dataValida(diaOperacional)) throw new RangeError(`data inexistente: "${diaOperacional}"`);
  validarTurnos(turnos);
  const primeiro = Math.min(...turnos.map((t) => minutos(t.inicio)));
  const hh = (n: number) => `${String(Math.floor(n / 60)).padStart(2, '0')}:${String(n % 60).padStart(2, '0')}`;
  return {
    inicio: `${diaOperacional}T${hh(primeiro)}`,
    fim: `${somarDias(diaOperacional, 1)}T${hh(primeiro)}`,
  };
}

export interface Competencia {
  /** YYYY-MM do mês em que a competência fecha */
  rotulo: string;
  inicio: string;
  fim: string;
}

/**
 * Competência com dia de corte (padrão 16 a 15): de 16/02 a 15/03 é a competência 2026-03.
 * diaCorte = 1 equivale ao mês civil.
 */
export function competencia(data: string, diaCorte = 16): Competencia {
  if (!dataValida(data)) throw new RangeError(`data inexistente: "${data}"`);
  if (!Number.isInteger(diaCorte) || diaCorte < 1 || diaCorte > 28) {
    throw new RangeError('diaCorte deve ser inteiro entre 1 e 28');
  }
  const [a, m, d] = data.split('-').map(Number);
  let ano = a;
  let mes = m; // mês de fechamento
  if (diaCorte > 1 && d >= diaCorte) {
    mes += 1;
    if (mes === 13) { mes = 1; ano += 1; }
  }
  const pad = (n: number) => String(n).padStart(2, '0');
  const rotulo = `${ano}-${pad(mes)}`;
  if (diaCorte === 1) {
    const proximo = mes === 12 ? `${ano + 1}-01-01` : `${ano}-${pad(mes + 1)}-01`;
    return { rotulo, inicio: `${rotulo}-01`, fim: somarDias(proximo, -1) };
  }
  const [anoAnt, mesAnt] = mes === 1 ? [ano - 1, 12] : [ano, mes - 1];
  return {
    rotulo,
    inicio: `${anoAnt}-${pad(mesAnt)}-${pad(diaCorte)}`,
    fim: `${rotulo}-${pad(diaCorte - 1)}`,
  };
}

/**
 * Normaliza indicadores ordinais: "1°", "1º", "1o" e "1 º" viram "1º".
 * O sinal de grau (°, U+00B0) e o ordinal masculino (º, U+00BA) parecem iguais na tela,
 * mas não são — e um filtro por "1º TURNO" não acha o registro gravado como "1° TURNO".
 */
export function normalizarOrdinal(texto: string): string {
  return texto
    .normalize('NFC')
    .replace(/(\d)\s*[°º˚]/g, '$1º')
    .replace(/(\d)\s*[ªᵃ]/g, '$1ª')
    .replace(/(\d)o\b/g, '$1º')
    .replace(/(\d)a\b/g, '$1ª');
}
