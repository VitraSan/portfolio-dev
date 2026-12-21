// Serviço de mentira para a demo e o E2E. /health responde 200; POST /quebrar derruba o processo;
// POST /lento?ms=2000 deixa a saúde lenta.
import { createServer } from 'node:http';

const porta = Number(process.argv[2] ?? 4101);
let atraso = 0;
createServer((req, res) => {
  const url = new URL(req.url ?? '/', 'http://x');
  if (req.method === 'POST' && url.pathname === '/quebrar') {
    res.end('saindo');
    setTimeout(() => process.exit(1), 50);
    return;
  }
  if (req.method === 'POST' && url.pathname === '/lento') {
    atraso = Number(url.searchParams.get('ms') ?? 0);
    res.end('ok');
    return;
  }
  if (url.pathname === '/health') {
    setTimeout(() => res.end(JSON.stringify({ ok: true, porta })), atraso);
    return;
  }
  res.statusCode = 404;
  res.end();
}).listen(porta, () => console.log(`serviço fake na porta ${porta}`));
