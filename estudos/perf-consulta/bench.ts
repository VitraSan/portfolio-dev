// node estudos/perf-consulta/bench.ts [pessoas] [dias]
import { criarBanco, popular, lenta, rapida, criarIndice } from './consultas.ts';

const pessoas = Number(process.argv[2] ?? 2000);
const dias = Number(process.argv[3] ?? 30);
const db = criarBanco();
console.log(`gerando ${pessoas} pessoas × ${dias} dias…`);
popular(db, { pessoas, dias });
const total = (db.prepare('SELECT COUNT(*) AS n FROM passagens').get() as { n: number }).n;
console.log(`${total.toLocaleString('pt-BR')} passagens\n`);

function medir(nome: string, fn: () => unknown[], vezes = 3) {
  let melhor = Infinity, linhas = 0;
  for (let i = 0; i < vezes; i++) {
    const t0 = performance.now();
    linhas = fn().length;
    melhor = Math.min(melhor, performance.now() - t0);
  }
  console.log(`${nome.padEnd(44)} ${melhor.toFixed(1).padStart(9)} ms  (${linhas} linhas)`);
  return melhor;
}

const dia = '2026-01-15';
const a = medir('1. lenta (N+1, substr, sem índice)', () => lenta(db, dia), 1);
const b = medir('2. rápida sem índice (só reescrita)', () => rapida(db, dia));
criarIndice(db);
const c = medir('3. lenta com índice (índice sozinho não salva)', () => lenta(db, dia), 1);
const d = medir('4. rápida com índice', () => rapida(db, dia));
console.log(`\nganho total: ${(a / d).toFixed(0)}× (${a.toFixed(0)} ms → ${d.toFixed(1)} ms)`);
void b; void c;
