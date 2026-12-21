// @ts-check
/**
 * Regras de conferência da leitura OCR contra o valor esperado.
 * Arquivo JS puro para rodar no navegador sem build e ser testado no Node.
 */

/** Trocas típicas do OCR em etiqueta: dígito lido como letra e vice-versa. */
const PARA_DIGITO = /** @type {Record<string,string>} */ ({ O: '0', Q: '0', D: '0', I: '1', L: '1', T: '1', Z: '2', S: '5', B: '8', G: '6' });
const PARA_LETRA = /** @type {Record<string,string>} */ ({ 0: 'O', 1: 'I', 2: 'Z', 5: 'S', 8: 'B', 6: 'G' });

/** @param {string} s */
export function limpar(s) {
  return s.normalize('NFKD').replace(/[\u0300-\u036f]/g, '').toUpperCase().replace(/[^A-Z0-9]/g, '');
}

/**
 * Corrige a leitura usando o formato do esperado: onde o esperado tem dígito, letra parecida vira dígito.
 * @param {string} lido
 * @param {string} esperado
 */
export function corrigirPeloFormato(lido, esperado) {
  const l = limpar(lido);
  const e = limpar(esperado);
  if (l.length !== e.length) return l;
  return [...l].map((c, i) => {
    const alvoDigito = /\d/.test(e[i]);
    if (alvoDigito && /[A-Z]/.test(c)) return PARA_DIGITO[c] ?? c;
    if (!alvoDigito && /\d/.test(c)) return PARA_LETRA[c] ?? c;
    return c;
  }).join('');
}

/**
 * Um caractere lido "bate" com o esperado se for igual depois da correção pelo formato.
 * @param {string} lido
 * @param {string} esperado
 */
function bate(lido, esperado) {
  if (lido === esperado) return true;
  const corrigido = /\d/.test(esperado) ? PARA_DIGITO[lido] : PARA_LETRA[lido];
  return corrigido === esperado;
}

/**
 * Alinha a leitura com o esperado (distância de edição com início e fim livres na leitura).
 * Assim, lixo em volta é ignorado e um caractere que o OCR perdeu conta como 1 diferença,
 * em vez de deslocar todo o resto.
 * @param {string} lido texto devolvido pelo OCR
 * @param {string} esperado valor que deveria estar na etiqueta
 * @returns {{ confere: boolean, lido: string, esperado: string, diferencas: number[], motivo?: string }}
 */
export function conferir(lido, esperado) {
  const e = limpar(esperado);
  const l = limpar(lido);
  if (!e) return { confere: false, lido: l, esperado: e, diferencas: [], motivo: 'valor esperado vazio' };
  if (!l) return { confere: false, lido: '', esperado: e, diferencas: [...e].map((_, i) => i), motivo: 'nada foi lido' };
  const n = e.length, m = l.length;
  // d[i][j]: custo de alinhar e[0..i) terminando em l[..j)
  const d = Array.from({ length: n + 1 }, (_, i) => Array.from({ length: m + 1 }, (_, j) => (i === 0 ? 0 : i)));
  for (let i = 1; i <= n; i++) {
    for (let j = 1; j <= m; j++) {
      d[i][j] = Math.min(
        d[i - 1][j - 1] + (bate(l[j - 1], e[i - 1]) ? 0 : 1), // igual ou trocado
        d[i - 1][j] + 1, // OCR perdeu e[i-1]
        d[i][j - 1] + 1, // OCR inventou l[j-1]
      );
    }
  }
  let j = 0;
  for (let k = 1; k <= m; k++) if (d[n][k] < d[n][j]) j = k;
  const alinhado = /** @type {string[]} */ (new Array(n));
  const diferencas = /** @type {number[]} */ ([]);
  let i = n;
  while (i > 0) {
    if (j > 0 && d[i][j] === d[i - 1][j - 1] + (bate(l[j - 1], e[i - 1]) ? 0 : 1)) {
      const ok = bate(l[j - 1], e[i - 1]);
      alinhado[i - 1] = ok ? e[i - 1] : l[j - 1];
      if (!ok) diferencas.push(i - 1);
      i--; j--;
    } else if (d[i][j] === d[i - 1][j] + 1) {
      alinhado[i - 1] = '_';
      diferencas.push(i - 1);
      i--;
    } else {
      diferencas.push(i - 1); // caractere a mais: marca a posição seguinte
      j--;
    }
  }
  const unicas = [...new Set(diferencas)].sort((a, b) => a - b);
  return {
    confere: unicas.length === 0,
    lido: alinhado.join(''),
    esperado: e,
    diferencas: unicas,
    motivo: unicas.length ? `${unicas.length} caractere(s) diferente(s)` : undefined,
  };
}

const TRANSLITERACAO = /** @type {Record<string,number>} */ ({
  A: 1, B: 2, C: 3, D: 4, E: 5, F: 6, G: 7, H: 8, J: 1, K: 2, L: 3, M: 4, N: 5, P: 7, R: 9,
  S: 2, T: 3, U: 4, V: 5, W: 6, X: 7, Y: 8, Z: 9,
});
const PESOS = [8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2];

/**
 * Dígito verificador do VIN (posição 9, norma norte-americana; muitas montadoras usam em todo lugar).
 * @param {string} vin
 */
export function digitoVerificadorVin(vin) {
  const v = limpar(vin);
  if (!/^[A-HJ-NPR-Z0-9]{17}$/.test(v)) return null;
  const soma = [...v].reduce((acc, c, i) => acc + (/\d/.test(c) ? Number(c) : TRANSLITERACAO[c]) * PESOS[i], 0);
  const resto = soma % 11;
  return resto === 10 ? 'X' : String(resto);
}

/** @param {string} vin */
export function vinValido(vin) {
  const v = limpar(vin);
  return digitoVerificadorVin(v) === v[8];
}
