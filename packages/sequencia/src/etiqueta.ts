import { largurasCode128B } from './code128.ts';

export interface Etiqueta {
  titulo: string;
  barcode: string;
  linhas?: string[];
  /** Imprime a faixa preta com o título em branco (usado em FALTANTE). */
  destaque?: boolean;
}

export type Rejeicao = { item: Etiqueta; motivo: string };

/**
 * Regras que nasceram de bugs reais: barcode vazio ou "0" saía impresso como uma etiqueta válida
 * e alguém colava na peça.
 */
export function validar(e: Etiqueta): string | null {
  const b = (e.barcode ?? '').trim();
  if (b === '') return 'barcode vazio';
  if (/^0+$/.test(b)) return 'barcode zerado';
  if (!/^[\x20-\x7e]+$/.test(b)) return 'barcode com caractere fora do ASCII imprimível';
  if (b.length > 40) return 'barcode maior que 40 caracteres';
  if (!e.titulo?.trim()) return 'título vazio';
  return null;
}

/** Separa o lote antes de imprimir, para a prévia mostrar o que vai e o que não vai. */
export function prepararLote(itens: Etiqueta[]) {
  const validos: Etiqueta[] = [];
  const rejeitados: Rejeicao[] = [];
  const vistos = new Set<string>();
  for (const item of itens) {
    const motivo = validar(item) ?? (vistos.has(item.barcode.trim()) ? 'barcode repetido no lote' : null);
    if (motivo) rejeitados.push({ item, motivo });
    else {
      vistos.add(item.barcode.trim());
      validos.push({ ...item, barcode: item.barcode.trim() });
    }
  }
  return { validos, rejeitados };
}

/** Campo ZPL com ^FH: ^ e ~ e caracteres não ASCII viram _XX para não quebrarem o comando. */
export function campoZPL(texto: string): string {
  const bytes = new TextEncoder().encode(texto);
  let out = '';
  for (const b of bytes) {
    const c = String.fromCharCode(b);
    out += b < 0x20 || b > 0x7e || c === '^' || c === '~' || c === '_' ? `_${b.toString(16).toUpperCase().padStart(2, '0')}` : c;
  }
  return `^FH^FD${out}^FS`;
}

/** ZPL para etiqueta de 4" x 2" a 203 dpi (812 x 406 pontos). */
export function zpl(e: Etiqueta): string {
  const erro = validar(e);
  if (erro) throw new RangeError(erro);
  const partes = ['^XA', '^CI28', '^PW812', '^LL406'];
  if (e.destaque) {
    partes.push('^FO0,0^GB812,90,90^FS', `^FO30,20^A0N,60,60^FR${campoZPL(e.titulo)}`);
  } else {
    partes.push(`^FO30,25^A0N,50,50${campoZPL(e.titulo)}`);
  }
  (e.linhas ?? []).slice(0, 3).forEach((l, i) => partes.push(`^FO30,${110 + i * 40}^A0N,32,32${campoZPL(l)}`));
  partes.push(`^FO30,240^BY2^BCN,110,Y,N,N${campoZPL(e.barcode.trim())}`, '^XZ');
  return partes.join('\n');
}

export function etiquetaFaltante(seq: number, digitos = 4): Etiqueta {
  const s = String(seq).padStart(digitos, '0');
  return {
    titulo: `FALTANTE ${s}`,
    barcode: `F${s}`,
    destaque: true,
    linhas: ['Sequência não recebida do sistema de origem', 'Conferir antes de abastecer a linha'],
  };
}

const esc = (s: string) => s.replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]!);

/** Prévia em SVG que segue o mesmo layout do ZPL, para conferir sem impressora. */
export function svg(e: Etiqueta): string {
  const erro = validar(e);
  if (erro) throw new RangeError(erro);
  const larguras = largurasCode128B(e.barcode.trim());
  let x = 30;
  const barras: string[] = [];
  larguras.forEach((w, i) => {
    if (i % 2 === 0) barras.push(`<rect x="${x}" y="240" width="${w * 2}" height="110"/>`);
    x += w * 2;
  });
  const titulo = e.destaque
    ? `<rect width="812" height="90"/><text x="30" y="70" font-size="60" fill="#fff">${esc(e.titulo)}</text>`
    : `<text x="30" y="70" font-size="50">${esc(e.titulo)}</text>`;
  const linhas = (e.linhas ?? []).slice(0, 3)
    .map((l, i) => `<text x="30" y="${138 + i * 40}" font-size="32">${esc(l)}</text>`).join('');
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 812 406" width="406" height="203" font-family="Arial, sans-serif" font-weight="bold">`
    + `<rect width="812" height="406" fill="#fff" stroke="#999"/>${titulo}${linhas}<g>${barras.join('')}</g>`
    + `<text x="30" y="385" font-size="26">${esc(e.barcode.trim())}</text></svg>`;
}
