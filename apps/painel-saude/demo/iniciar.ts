// Sobe dois serviços fake e o painel apontando para eles.
import { spawn, type ChildProcess } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { iniciarPainel } from '../src/servidor.ts';

// Filhos rastreados para morrerem junto com a demo.
const filhos = new Set<ChildProcess>();
function executar(_comando: string, args: string[]) {
  const p = spawn(process.execPath, args, { stdio: 'ignore', windowsHide: true });
  filhos.add(p);
  p.on('exit', () => filhos.delete(p));
}
for (const sinal of ['SIGINT', 'SIGTERM'] as const) process.on(sinal, () => process.exit(0));
process.on('exit', () => { for (const p of filhos) p.kill(); });

const fake = fileURLToPath(new URL('./servico-fake.ts', import.meta.url));
const servicos = [
  { id: 'api-pedidos', nome: 'API de pedidos', porta: 4101 },
  { id: 'api-etiquetas', nome: 'API de etiquetas', porta: 4102 },
].map(({ id, nome, porta }) => {
  executar('node', [fake, String(porta)]);
  return {
    id, nome, url: `http://127.0.0.1:${porta}/health`, timeoutMs: 1500, lentoMs: 800,
    reiniciar: { comando: 'node', args: [fake, String(porta)] },
  };
});

const porta = Number(process.env.PORTA ?? 4100);
iniciarPainel(servicos, { porta, intervaloMs: 1000, esperaReinicioMs: 3000, executar });
console.log(`painel em http://localhost:${porta}`);
