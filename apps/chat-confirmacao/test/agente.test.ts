import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Agente, type ChamarModelo } from '../src/agente.ts';

type Bloco = { type: 'text'; text: string } | { type: 'tool_use'; id: string; name: string; input: unknown };
const texto = (t: string) => ({ stop_reason: 'end_turn', content: [{ type: 'text', text: t }] });
const ferramenta = (...chamadas: [string, string, unknown][]) => ({
  stop_reason: 'tool_use',
  content: chamadas.map(([id, name, input]): Bloco => ({ type: 'tool_use', id, name, input })),
});

/** Modelo roteirizado: devolve as respostas em ordem e guarda o que recebeu. */
function roteiro(...respostas: object[]) {
  const recebidos: Parameters<ChamarModelo>[0][] = [];
  const chamar: ChamarModelo = async (p) => {
    recebidos.push(structuredClone(p));
    const r = respostas.shift();
    if (!r) throw new Error('roteiro acabou');
    return r as Awaited<ReturnType<ChamarModelo>>;
  };
  return { chamar, recebidos };
}

test('leitura roda sem pedir confirmação', async () => {
  const { chamar, recebidos } = roteiro(ferramenta(['t1', 'consultar_estoque', { codigo: 'PAR-0001' }]), texto('Há 1200.'));
  const a = new Agente(chamar);
  assert.deepEqual(await a.enviar('saldo do parafuso?'), { tipo: 'resposta', texto: 'Há 1200.' });
  const ultima = recebidos[1].messages.at(-1)!;
  assert.match(JSON.stringify(ultima.content), /"saldo\\":1200/);
});

test('escrita para e só executa depois de confirmar', async () => {
  const { chamar } = roteiro(
    ferramenta(['t1', 'registrar_baixa', { codigo: 'PAR-0001', quantidade: 200, motivo: 'linha 2' }]),
    texto('Baixa feita.'),
  );
  const a = new Agente(chamar);
  const s = await a.enviar('baixa 200 parafusos para a linha 2');
  assert.equal(s.tipo, 'confirmar');
  assert.equal(a.db.itens.get('PAR-0001')!.saldo, 1200, 'nada pode mudar antes da confirmação');
  assert.equal(s.tipo === 'confirmar' && s.acoes[0].resumo, 'Baixar 200 de PAR-0001 (motivo: linha 2)');
  await assert.rejects(a.enviar('outra coisa'), /aguardando confirmação/);
  assert.deepEqual(await a.decidir({ t1: true }), { tipo: 'resposta', texto: 'Baixa feita.' });
  assert.equal(a.db.itens.get('PAR-0001')!.saldo, 1000);
  assert.equal(a.db.baixas[0].por, 'demo');
});

test('recusa não altera nada e avisa o modelo', async () => {
  const { chamar, recebidos } = roteiro(ferramenta(['t1', 'cancelar_pedido', { id: 101 }]), texto('Ok, não cancelei.'));
  const a = new Agente(chamar);
  await a.enviar('cancela o pedido 101');
  await a.decidir({ t1: false });
  assert.equal(a.db.pedidos[0].status, 'ABERTO');
  const resultado = (recebidos[1].messages.at(-1)!.content as { content: string; is_error: boolean }[])[0];
  assert.equal(resultado.is_error, true);
  assert.match(resultado.content, /RECUSOU/);
});

test('ação sem decisão explícita conta como recusa', async () => {
  const { chamar } = roteiro(ferramenta(['t1', 'cancelar_pedido', { id: 101 }]), texto('.'));
  const a = new Agente(chamar);
  await a.enviar('cancela');
  await a.decidir({});
  assert.equal(a.db.pedidos[0].status, 'ABERTO');
});

test('leitura e escrita no mesmo turno: resultados voltam numa única mensagem', async () => {
  const { chamar, recebidos } = roteiro(
    ferramenta(['t1', 'listar_pedidos', {}], ['t2', 'cancelar_pedido', { id: 102 }], ['t3', 'cancelar_pedido', { id: 101 }]),
    texto('Cancelei o 102.'),
  );
  const a = new Agente(chamar);
  const s = await a.enviar('cancela os pedidos');
  assert.equal(s.tipo === 'confirmar' && s.acoes.length, 2);
  await a.decidir({ t2: true, t3: false });
  const blocos = recebidos[1].messages.at(-1)!.content as { tool_use_id: string }[];
  assert.deepEqual(blocos.map((b) => b.tool_use_id).sort(), ['t1', 't2', 't3']);
  assert.deepEqual(a.db.pedidos.map((p) => p.status), ['ABERTO', 'CANCELADO']);
});

test('erro de negócio volta como is_error, sem quebrar o loop', async () => {
  const { chamar, recebidos } = roteiro(
    ferramenta(['t1', 'registrar_baixa', { codigo: 'LUV-0003', quantidade: 999, motivo: 'x' }]),
    texto('Saldo insuficiente.'),
  );
  const a = new Agente(chamar);
  await a.enviar('baixa 999 luvas');
  await a.decidir({ t1: true });
  const r = (recebidos[1].messages.at(-1)!.content as { content: string; is_error?: boolean }[])[0];
  assert.equal(r.is_error, true);
  assert.match(r.content, /saldo insuficiente/);
  assert.equal(a.db.itens.get('LUV-0003')!.saldo, 12);
});

test('recusa do modelo não fica no histórico', async () => {
  const { chamar } = roteiro({ stop_reason: 'refusal', content: [] });
  const a = new Agente(chamar);
  assert.equal((await a.enviar('pedido estranho')).tipo, 'recusado');
  assert.equal(a.historico.length, 0);
});

test('pedido ao modelo usa o modelo padrão, fallback e conteúdo completo do assistente', async () => {
  const { chamar, recebidos } = roteiro(ferramenta(['t1', 'listar_pedidos', {}]), texto('Dois pedidos.'));
  await new Agente(chamar).enviar('pedidos?');
  const p = recebidos[1];
  assert.equal(p.model, 'claude-opus-5-5');
  assert.equal(p.fallbacks, 'default');
  assert.equal(p.messages[1].role, 'assistant');
  assert.equal((p.messages[1].content as Bloco[])[0].type, 'tool_use');
  assert.ok(p.tools!.every((t) => 'strict' in t && t.strict === true));
});

test('loop infinito de ferramentas é interrompido', async () => {
  const muitas = Array.from({ length: 10 }, (_, i) => ferramenta([`t${i}`, 'listar_pedidos', {}]));
  const a = new Agente(roteiro(...muitas).chamar, { maxVoltas: 3 });
  assert.match((await a.enviar('?')).texto, /muitas voltas/);
});
