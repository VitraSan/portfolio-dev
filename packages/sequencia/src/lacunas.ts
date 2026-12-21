/**
 * Detector de lacunas num fluxo numerado que dá a volta (ex.: 0001..9999 → 0001).
 *
 * Problema real: o sistema que manda as sequências de produção às vezes pula um número.
 * Ninguém percebe até faltar uma peça na linha. O detector avisa no momento em que o salto
 * acontece e retira o aviso se o número atrasado chegar depois.
 */

export interface OpcoesFluxo {
  min?: number;
  max?: number;
  /** Saltos maiores que isso são tratados como chegada fora de ordem, não como lacuna. */
  maxSalto?: number;
}

export type Evento =
  | { tipo: 'ok'; seq: number }
  | { tipo: 'primeiro'; seq: number }
  | { tipo: 'lacuna'; seq: number; faltantes: number[] }
  | { tipo: 'atrasado'; seq: number }
  | { tipo: 'duplicado'; seq: number }
  | { tipo: 'fora-de-ordem'; seq: number };

export class DetectorDeLacunas {
  readonly min: number;
  readonly max: number;
  readonly maxSalto: number;
  #ultimo: number | null = null;
  #pendentes = new Set<number>();
  #vistos = new Set<number>();

  constructor({ min = 1, max = 9999, maxSalto = 50 }: OpcoesFluxo = {}) {
    if (!(Number.isInteger(min) && Number.isInteger(max) && max > min)) throw new RangeError('faixa inválida');
    if (!(Number.isInteger(maxSalto) && maxSalto >= 1)) throw new RangeError('maxSalto inválido');
    this.min = min;
    this.max = max;
    this.maxSalto = maxSalto;
  }

  get faltantes(): number[] {
    return [...this.#pendentes];
  }

  #tamanho() {
    return this.max - this.min + 1;
  }

  #proximo(n: number) {
    return n === this.max ? this.min : n + 1;
  }

  receber(seq: number): Evento {
    if (!Number.isInteger(seq) || seq < this.min || seq > this.max) {
      throw new RangeError(`sequência fora da faixa ${this.min}..${this.max}: ${seq}`);
    }
    if (this.#pendentes.has(seq)) {
      this.#pendentes.delete(seq);
      this.#vistos.add(seq);
      return { tipo: 'atrasado', seq };
    }
    if (this.#ultimo === null) {
      this.#ultimo = seq;
      this.#vistos.add(seq);
      return { tipo: 'primeiro', seq };
    }
    const salto = (seq - this.#ultimo + this.#tamanho()) % this.#tamanho();
    if (salto === 0 || (this.#vistos.has(seq) && salto > this.maxSalto)) {
      return { tipo: 'duplicado', seq };
    }
    if (salto > this.maxSalto) {
      return { tipo: 'fora-de-ordem', seq };
    }
    // Uma volta completa esquece o que foi visto há muito tempo.
    if (this.#vistos.size > this.#tamanho() / 2) this.#vistos.clear();
    const faltantes: number[] = [];
    for (let n = this.#proximo(this.#ultimo); n !== seq; n = this.#proximo(n)) {
      faltantes.push(n);
      this.#pendentes.add(n);
      this.#vistos.delete(n);
    }
    this.#ultimo = seq;
    this.#vistos.add(seq);
    return faltantes.length ? { tipo: 'lacuna', seq, faltantes } : { tipo: 'ok', seq };
  }
}

/** Atalho para analisar um lote já recebido. */
export function analisar(recebidos: number[], opcoes?: OpcoesFluxo) {
  const d = new DetectorDeLacunas(opcoes);
  const eventos = recebidos.map((s) => d.receber(s));
  return { eventos, faltantes: d.faltantes };
}
