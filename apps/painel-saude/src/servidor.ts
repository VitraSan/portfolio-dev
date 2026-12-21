import { createServer, type IncomingMessage, type ServerResponse } from 'node:http';
import { readFile } from 'node:fs/promises';
import { extname, join, normalize } from 'node:path';
import { fileURLToPath } from 'node:url';
import { Monitor, type Servico, type OpcoesMonitor } from './monitor.ts';

const PUBLICO = fileURLToPath(new URL('../public/', import.meta.url));
const TIPOS: Record<string, string> = {
  '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8', '.svg': 'image/svg+xml',
};

function json(res: ServerResponse, status: number, corpo: unknown) {
  res.writeHead(status, { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' });
  res.end(JSON.stringify(corpo));
}

async function estatico(req: IncomingMessage, res: ServerResponse) {
  const caminho = new URL(req.url ?? '/', 'http://x').pathname;
  const relativo = normalize(caminho === '/' ? 'index.html' : caminho.slice(1));
  if (relativo.startsWith('..')) return json(res, 400, { erro: 'caminho inválido' });
  try {
    const dados = await readFile(join(PUBLICO, relativo));
    res.writeHead(200, { 'content-type': TIPOS[extname(relativo)] ?? 'application/octet-stream' });
    res.end(dados);
  } catch {
    json(res, 404, { erro: 'não encontrado' });
  }
}

export function iniciarPainel(
  servicos: Servico[],
  { porta = 4100, intervaloMs = 5000, esperaReinicioMs = 30_000, executar }: { porta?: number; intervaloMs?: number; esperaReinicioMs?: number; executar?: OpcoesMonitor['executar'] } = {},
) {
  const monitor = new Monitor(servicos, { esperaReinicioMs, executar });
  const servidor = createServer(async (req, res) => {
    const url = new URL(req.url ?? '/', 'http://x');
    if (req.method === 'GET' && url.pathname === '/api/status') {
      return json(res, 200, { alarme: monitor.alarme, intervaloMs, servicos: monitor.situacao() });
    }
    const m = /^\/api\/servicos\/([a-z0-9-]+)\/reiniciar$/.exec(url.pathname);
    if (m && req.method === 'POST') {
      // Exige cabeçalho próprio: um formulário de outro site não consegue enviá-lo sem CORS.
      if (req.headers['x-confirmar'] !== 'sim') return json(res, 428, { erro: 'confirmação obrigatória' });
      const recusa = monitor.reiniciar(m[1]);
      return recusa ? json(res, 409, { erro: recusa }) : json(res, 202, { ok: true });
    }
    if (req.method === 'GET') return estatico(req, res);
    json(res, 405, { erro: 'método não permitido' });
  });
  let parado = false;
  const ciclo = async () => {
    if (parado) return;
    await monitor.rodada().catch(() => {});
    setTimeout(ciclo, intervaloMs).unref();
  };
  ciclo();
  servidor.listen(porta);
  return { servidor, monitor, parar: () => { parado = true; servidor.close(); } };
}
