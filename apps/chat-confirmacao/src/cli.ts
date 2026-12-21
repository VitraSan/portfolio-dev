// Uso: node apps/chat-confirmacao/src/cli.ts   (precisa de credencial da API: `ant auth login` ou ANTHROPIC_API_KEY)
import { createInterface } from 'node:readline/promises';
import { stdin, stdout } from 'node:process';
import { Agente, clienteAnthropic } from './agente.ts';

const rl = createInterface({ input: stdin, output: stdout });
const agente = new Agente(clienteAnthropic(), { usuario: process.env.USERNAME ?? 'demo' });
console.log('Assistente do almoxarifado (dados fictícios). Ctrl+C para sair.\n');

for (;;) {
  let saida = await agente.enviar(await rl.question('você> '));
  while (saida.tipo === 'confirmar') {
    if (saida.texto) console.log(`\nassistente> ${saida.texto}`);
    const decisoes: Record<string, boolean> = {};
    for (const a of saida.acoes) {
      const r = (await rl.question(`  ⚠ ${a.resumo}. Confirmar? [s/N] `)).trim().toLowerCase();
      decisoes[a.id] = r === 's' || r === 'sim';
    }
    saida = await agente.decidir(decisoes);
  }
  console.log(`\nassistente> ${saida.texto}\n`);
}
