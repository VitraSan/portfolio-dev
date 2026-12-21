/**
 * Caso: tela de passagens por catraca. Para um dia, listar cada pessoa com a primeira entrada,
 * a última saída e o total de passagens. A versão original levava ~35 s; a reescrita, ~0,25 s.
 * Aqui o caso é reproduzido com SQLite e dados sintéticos para mostrar o porquê.
 */
import { DatabaseSync } from 'node:sqlite';

export interface Linha { pessoa: string; secao: string; primeira: string; ultima: string; passagens: number }

export function criarBanco(caminho = ':memory:') {
  const db = new DatabaseSync(caminho);
  db.exec(`
    CREATE TABLE pessoas (id INTEGER PRIMARY KEY, nome TEXT NOT NULL, secao TEXT NOT NULL);
    CREATE TABLE passagens (
      id INTEGER PRIMARY KEY,
      pessoa_id INTEGER NOT NULL REFERENCES pessoas(id),
      instante TEXT NOT NULL,       -- 'YYYY-MM-DD HH:MM:SS'
      catraca TEXT NOT NULL
    );
  `);
  return db;
}

/** Gerador determinístico (mesma semente, mesmos dados) para o benchmark ser reprodutível. */
export function popular(db: DatabaseSync, { pessoas = 2000, dias = 30, porDia = 4, semente = 42 } = {}) {
  let s = semente;
  const rand = () => ((s = (s * 1103515245 + 12345) % 2 ** 31) / 2 ** 31);
  const secoes = ['MONTAGEM', 'PINTURA', 'SOLDA', 'LOGISTICA', 'QUALIDADE', 'ADM'];
  db.exec('BEGIN');
  const ip = db.prepare('INSERT INTO pessoas (id, nome, secao) VALUES (?, ?, ?)');
  for (let i = 1; i <= pessoas; i++) ip.run(i, `Pessoa ${String(i).padStart(5, '0')}`, secoes[i % secoes.length]);
  const ipa = db.prepare('INSERT INTO passagens (pessoa_id, instante, catraca) VALUES (?, ?, ?)');
  const pad = (n: number) => String(n).padStart(2, '0');
  for (let d = 0; d < dias; d++) {
    const dia = new Date(Date.UTC(2026, 0, 1 + d)).toISOString().slice(0, 10);
    for (let p = 1; p <= pessoas; p++) {
      if (rand() < 0.1) continue; // falta
      for (let k = 0; k < porDia; k++) {
        const min = 360 + Math.floor((k / porDia) * 600 + rand() * 120);
        ipa.run(p, `${dia} ${pad(Math.floor(min / 60))}:${pad(min % 60)}:${pad(Math.floor(rand() * 60))}`, `CAT-${1 + Math.floor(rand() * 8)}`);
      }
    }
  }
  db.exec('COMMIT');
}

/**
 * Versão lenta, com os três problemas da original:
 * 1. N+1: uma consulta por pessoa, disparada pela aplicação;
 * 2. função sobre a coluna (substr) no WHERE, que impede o uso de índice;
 * 3. subconsultas separadas para primeira, última e contagem.
 */
export function lenta(db: DatabaseSync, dia: string): Linha[] {
  const pessoas = db.prepare('SELECT id, nome, secao FROM pessoas ORDER BY nome').all() as { id: number; nome: string; secao: string }[];
  const q = db.prepare(`
    SELECT
      (SELECT MIN(instante) FROM passagens WHERE pessoa_id = ? AND substr(instante, 1, 10) = ?) AS primeira,
      (SELECT MAX(instante) FROM passagens WHERE pessoa_id = ? AND substr(instante, 1, 10) = ?) AS ultima,
      (SELECT COUNT(*)      FROM passagens WHERE pessoa_id = ? AND substr(instante, 1, 10) = ?) AS passagens
  `);
  const linhas: Linha[] = [];
  for (const p of pessoas) {
    const r = q.get(p.id, dia, p.id, dia, p.id, dia) as { primeira: string | null; ultima: string; passagens: number };
    if (r.primeira) linhas.push({ pessoa: p.nome, secao: p.secao, primeira: r.primeira, ultima: r.ultima, passagens: r.passagens });
  }
  return linhas;
}

/** Índice composto que serve à consulta: filtra pelo intervalo do dia e já traz pessoa_id. */
export function criarIndice(db: DatabaseSync) {
  db.exec('CREATE INDEX IF NOT EXISTS ix_passagens_instante_pessoa ON passagens (instante, pessoa_id)');
  db.exec('ANALYZE');
}

/** Versão rápida: uma consulta, intervalo [dia, dia+1) em vez de função na coluna, agregação única. */
export function rapida(db: DatabaseSync, dia: string): Linha[] {
  const proximo = new Date(Date.parse(`${dia}T00:00:00Z`) + 86_400_000).toISOString().slice(0, 10);
  return db.prepare(`
    SELECT p.nome AS pessoa, p.secao, a.primeira, a.ultima, a.passagens
    FROM (
      SELECT pessoa_id, MIN(instante) AS primeira, MAX(instante) AS ultima, COUNT(*) AS passagens
      FROM passagens
      WHERE instante >= ? AND instante < ?
      GROUP BY pessoa_id
    ) a
    JOIN pessoas p ON p.id = a.pessoa_id
    ORDER BY p.nome
  `).all(dia, proximo) as unknown as Linha[];
}

export function plano(db: DatabaseSync, sql: string, ...params: string[]) {
  return (db.prepare(`EXPLAIN QUERY PLAN ${sql}`).all(...params) as { detail: string }[]).map((r) => r.detail);
}
