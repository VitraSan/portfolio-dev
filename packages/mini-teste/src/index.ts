/**
 * Harness de testes mínimo, escrito do zero, para ambientes sem framework (como era o caso no CFML).
 * A ideia central: um harness só merece confiança se houver teste provando que ele FALHA quando deve.
 */

export class TesteFalhou extends Error {
  readonly esperado: unknown;
  readonly obtido: unknown;
  constructor(mensagem: string, esperado?: unknown, obtido?: unknown) {
    super(mensagem);
    this.name = 'TesteFalhou';
    this.esperado = esperado;
    this.obtido = obtido;
  }
}

function tipo(v: unknown) {
  if (v === null) return 'null';
  if (Array.isArray(v)) return 'array';
  if (v instanceof Date) return 'date';
  if (v instanceof Map) return 'map';
  if (v instanceof Set) return 'set';
  return typeof v;
}

/** Igualdade exata e profunda: 1 não é igual a "1", e -0 não é igual a 0. */
export function exatamenteIgual(a: unknown, b: unknown, caminho = '$'): string | null {
  if (Object.is(a, b)) return null;
  const ta = tipo(a), tb = tipo(b);
  if (ta !== tb) return `${caminho}: tipo ${ta} ≠ ${tb}`;
  if (ta === 'date') return (a as Date).getTime() === (b as Date).getTime() ? null : `${caminho}: datas diferentes`;
  if (ta === 'array') {
    const x = a as unknown[], y = b as unknown[];
    if (x.length !== y.length) return `${caminho}: tamanho ${x.length} ≠ ${y.length}`;
    for (let i = 0; i < x.length; i++) { const d = exatamenteIgual(x[i], y[i], `${caminho}[${i}]`); if (d) return d; }
    return null;
  }
  if (ta === 'map' || ta === 'set') {
    return exatamenteIgual([...(a as Map<unknown, unknown>)], [...(b as Map<unknown, unknown>)], caminho);
  }
  if (ta === 'object') {
    const x = a as Record<string, unknown>, y = b as Record<string, unknown>;
    const kx = Object.keys(x).sort(), ky = Object.keys(y).sort();
    const d = exatamenteIgual(kx, ky, `${caminho}.<chaves>`);
    if (d) return d;
    for (const k of kx) { const dd = exatamenteIgual(x[k], y[k], `${caminho}.${k}`); if (dd) return dd; }
    return null;
  }
  return `${caminho}: ${JSON.stringify(a)} ≠ ${JSON.stringify(b)}`;
}

export function igual(obtido: unknown, esperado: unknown, mensagem = '') {
  const d = exatamenteIgual(obtido, esperado);
  if (d) throw new TesteFalhou(`${mensagem ? mensagem + ' — ' : ''}${d}`, esperado, obtido);
}

export function verdadeiro(valor: unknown, mensagem = 'esperava verdadeiro') {
  if (valor !== true) throw new TesteFalhou(mensagem, true, valor);
}

export async function lanca(fn: () => unknown, padrao?: RegExp) {
  try {
    await fn();
  } catch (e) {
    if (e instanceof TesteFalhou) throw e;
    const msg = (e as Error)?.message ?? String(e);
    if (padrao && !padrao.test(msg)) throw new TesteFalhou(`erro "${msg}" não casa com ${padrao}`);
    return;
  }
  throw new TesteFalhou('esperava erro, mas a função terminou normalmente');
}

export interface ResultadoTeste { nome: string; ok: boolean; erro?: string; ms: number }

export class Suite {
  #testes: { nome: string; fn: () => unknown }[] = [];
  teste(nome: string, fn: () => unknown) {
    if (this.#testes.some((t) => t.nome === nome)) throw new Error(`teste repetido: ${nome}`);
    this.#testes.push({ nome, fn });
  }
  /** Roda todos, mesmo que algum falhe. Teste que lança erro qualquer conta como falha, com o erro. */
  async rodar(): Promise<{ resultados: ResultadoTeste[]; passou: number; falhou: number }> {
    const resultados: ResultadoTeste[] = [];
    for (const t of this.#testes) {
      const t0 = performance.now();
      try {
        await t.fn();
        resultados.push({ nome: t.nome, ok: true, ms: performance.now() - t0 });
      } catch (e) {
        const prefixo = e instanceof TesteFalhou ? '' : `erro inesperado (${(e as Error)?.name ?? 'desconhecido'}): `;
        resultados.push({ nome: t.nome, ok: false, erro: prefixo + ((e as Error)?.message ?? String(e)), ms: performance.now() - t0 });
      }
    }
    const passou = resultados.filter((r) => r.ok).length;
    return { resultados, passou, falhou: resultados.length - passou };
  }
}

export function relatorio({ resultados, passou, falhou }: Awaited<ReturnType<Suite['rodar']>>) {
  const linhas = resultados.map((r) => `${r.ok ? 'ok  ' : 'FALHOU'} ${r.nome}${r.erro ? `\n       ${r.erro}` : ''}`);
  return `${linhas.join('\n')}\n\n${passou} passaram, ${falhou} falharam`;
}
