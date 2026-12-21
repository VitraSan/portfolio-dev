// Servidor estático mínimo. Publica a página e os arquivos do Tesseract a partir de node_modules,
// para o OCR funcionar numa rede de fábrica sem acesso à internet.
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { extname, join, normalize } from 'node:path';
import { fileURLToPath } from 'node:url';

const raiz = (p: string) => fileURLToPath(new URL(p, import.meta.url));
const ROTAS: [string, string][] = [
  ['/vendor/tesseract/', raiz('../../node_modules/tesseract.js/dist/')],
  ['/vendor/tesseract-core/', raiz('../../node_modules/tesseract.js-core/')],
  ['/vendor/lang/', raiz('../../node_modules/@tesseract.js-data/eng/4.0.0/')],
  ['/', raiz('./public/')],
];
const TIPOS: Record<string, string> = {
  '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8',
  '.wasm': 'application/wasm', '.gz': 'application/gzip',
};

const porta = Number(process.env.PORTA ?? 4200);
createServer(async (req, res) => {
  const caminho = decodeURIComponent(new URL(req.url ?? '/', 'http://x').pathname);
  const [prefixo, pasta] = ROTAS.find(([p]) => caminho.startsWith(p))!;
  const relativo = normalize(caminho.slice(prefixo.length) || 'index.html');
  if (relativo.startsWith('..') || relativo.includes('\0')) { res.writeHead(400).end(); return; }
  try {
    const dados = await readFile(join(pasta, relativo));
    res.writeHead(200, { 'content-type': TIPOS[extname(relativo)] ?? 'application/octet-stream', 'cache-control': 'max-age=3600' });
    res.end(dados);
  } catch {
    res.writeHead(404).end();
  }
}).listen(porta, () => console.log(`OCR em http://localhost:${porta}`));
