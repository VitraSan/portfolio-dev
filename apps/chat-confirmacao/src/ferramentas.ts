/** Domínio fictício de almoxarifado para a demo. Tudo em memória. */
import type Anthropic from '@anthropic-ai/sdk';

export interface Item { codigo: string; descricao: string; saldo: number }
export interface Pedido { id: number; codigo: string; quantidade: number; status: 'ABERTO' | 'CANCELADO' }
export interface Baixa { codigo: string; quantidade: number; motivo: string; por: string }

export class Almoxarifado {
  itens = new Map<string, Item>([
    ['PAR-0001', { codigo: 'PAR-0001', descricao: 'Parafuso M8 x 20', saldo: 1200 }],
    ['ARR-0002', { codigo: 'ARR-0002', descricao: 'Arruela lisa 8 mm', saldo: 300 }],
    ['LUV-0003', { codigo: 'LUV-0003', descricao: 'Luva de vaqueta', saldo: 12 }],
  ]);
  pedidos: Pedido[] = [
    { id: 101, codigo: 'LUV-0003', quantidade: 50, status: 'ABERTO' },
    { id: 102, codigo: 'ARR-0002', quantidade: 500, status: 'ABERTO' },
  ];
  baixas: Baixa[] = [];
}

export type Efeito = 'leitura' | 'escrita';

export interface Ferramenta {
  definicao: Anthropic.Beta.BetaTool;
  efeito: Efeito;
  /** Texto curto para a tela de confirmação. */
  resumir?: (entrada: Record<string, unknown>) => string;
  executar: (entrada: Record<string, unknown>, ctx: { db: Almoxarifado; usuario: string }) => unknown;
}

const obj = (properties: Record<string, unknown>, required: string[]) => ({
  type: 'object' as const, properties, required, additionalProperties: false,
});

export const FERRAMENTAS: Ferramenta[] = [
  {
    efeito: 'leitura',
    definicao: {
      name: 'consultar_estoque',
      description: 'Consulta saldo de itens do almoxarifado. Sem código, lista todos os itens.',
      strict: true,
      input_schema: obj({ codigo: { type: ['string', 'null'], description: 'Código do item, ex.: PAR-0001, ou null para todos' } }, ['codigo']),
    },
    executar: ({ codigo }, { db }) => {
      if (!codigo) return [...db.itens.values()];
      const item = db.itens.get(String(codigo).toUpperCase());
      return item ?? { erro: `item ${codigo} não existe` };
    },
  },
  {
    efeito: 'leitura',
    definicao: {
      name: 'listar_pedidos',
      description: 'Lista pedidos de compra abertos.',
      strict: true,
      input_schema: obj({}, []),
    },
    executar: (_e, { db }) => db.pedidos.filter((p) => p.status === 'ABERTO'),
  },
  {
    efeito: 'escrita',
    definicao: {
      name: 'registrar_baixa',
      description: 'Dá baixa (retira) uma quantidade de um item do estoque. Altera dados: exige confirmação do usuário.',
      strict: true,
      input_schema: obj({
        codigo: { type: 'string' },
        quantidade: { type: 'integer', description: 'Quantidade positiva' },
        motivo: { type: 'string' },
      }, ['codigo', 'quantidade', 'motivo']),
    },
    resumir: (e) => `Baixar ${e.quantidade} de ${e.codigo} (motivo: ${e.motivo})`,
    executar: ({ codigo, quantidade, motivo }, { db, usuario }) => {
      const item = db.itens.get(String(codigo).toUpperCase());
      const q = Number(quantidade);
      if (!item) return { erro: `item ${codigo} não existe` };
      if (!Number.isInteger(q) || q <= 0) return { erro: 'quantidade deve ser inteira e positiva' };
      if (q > item.saldo) return { erro: `saldo insuficiente: há ${item.saldo}` };
      item.saldo -= q;
      db.baixas.push({ codigo: item.codigo, quantidade: q, motivo: String(motivo), por: usuario });
      return { ok: true, saldoAtual: item.saldo };
    },
  },
  {
    efeito: 'escrita',
    definicao: {
      name: 'cancelar_pedido',
      description: 'Cancela um pedido de compra aberto. Altera dados: exige confirmação do usuário.',
      strict: true,
      input_schema: obj({ id: { type: 'integer' } }, ['id']),
    },
    resumir: (e) => `Cancelar o pedido ${e.id}`,
    executar: ({ id }, { db }) => {
      const p = db.pedidos.find((x) => x.id === Number(id));
      if (!p) return { erro: `pedido ${id} não existe` };
      if (p.status !== 'ABERTO') return { erro: `pedido ${id} já está ${p.status}` };
      p.status = 'CANCELADO';
      return { ok: true };
    },
  },
];
