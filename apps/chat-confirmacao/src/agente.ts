/**
 * Assistente com ferramentas em que NENHUMA escrita roda sem o usuário confirmar.
 *
 * Loop manual da Messages API (não o tool runner) justamente para ter o ponto de parada:
 * - ferramenta de leitura roda na hora;
 * - ferramenta de escrita vira "ação pendente" e o loop para até o usuário confirmar ou recusar;
 * - recusa volta para o modelo como resultado da ferramenta, para ele explicar e seguir.
 */
import Anthropic from '@anthropic-ai/sdk';
import { FERRAMENTAS, type Ferramenta, Almoxarifado } from './ferramentas.ts';

type Mensagem = Anthropic.Beta.BetaMessageParam;
type Resposta = Pick<Anthropic.Beta.BetaMessage, 'content' | 'stop_reason'>;
type Pedido = Anthropic.Beta.MessageCreateParamsNonStreaming;
export type ChamarModelo = (p: Pedido) => Promise<Resposta>;

export const MODELO = 'claude-opus-5-5';
const SISTEMA = `Você é o assistente do almoxarifado. Responda em português, de forma curta.
Use as ferramentas para consultar dados reais; nunca invente saldo ou pedido.
Ferramentas que alteram dados (registrar_baixa, cancelar_pedido) só rodam depois que o usuário confirma na tela;
chame a ferramenta normalmente e o sistema cuida da confirmação. Se o usuário recusar, não tente de novo sem ele pedir.`;

export function clienteAnthropic(client = new Anthropic()): ChamarModelo {
  return (p) => client.beta.messages.create(p);
}

export interface AcaoPendente { id: string; ferramenta: string; resumo: string; entrada: Record<string, unknown> }

export type Saida =
  | { tipo: 'resposta'; texto: string }
  | { tipo: 'confirmar'; acoes: AcaoPendente[]; texto: string }
  | { tipo: 'recusado'; texto: string };

export class Agente {
  readonly historico: Mensagem[] = [];
  #pendente: { acoes: AcaoPendente[]; resultados: Anthropic.Beta.BetaToolResultBlockParam[] } | null = null;
  #ferramentas = new Map<string, Ferramenta>(FERRAMENTAS.map((f) => [f.definicao.name, f]));
  readonly db: Almoxarifado;
  readonly usuario: string;
  readonly #chamar: ChamarModelo;
  readonly maxVoltas: number;

  constructor(chamar: ChamarModelo, { db = new Almoxarifado(), usuario = 'demo', maxVoltas = 8 } = {}) {
    this.#chamar = chamar;
    this.db = db;
    this.usuario = usuario;
    this.maxVoltas = maxVoltas;
  }

  get pendentes() { return this.#pendente?.acoes ?? []; }

  async enviar(texto: string): Promise<Saida> {
    if (this.#pendente) throw new Error('há ação aguardando confirmação: confirme ou recuse antes de continuar');
    this.historico.push({ role: 'user', content: texto });
    return this.#loop();
  }

  /** decisoes: id da ação → true (confirma) ou false (recusa). Ação sem decisão conta como recusa. */
  async decidir(decisoes: Record<string, boolean>): Promise<Saida> {
    const p = this.#pendente;
    if (!p) throw new Error('nenhuma ação pendente');
    this.#pendente = null;
    for (const a of p.acoes) {
      const ok = decisoes[a.id] === true;
      p.resultados.push(ok
        ? this.#rodar(a.id, a.ferramenta, a.entrada)
        : { type: 'tool_result', tool_use_id: a.id, content: 'O usuário RECUSOU esta ação. Nada foi alterado.', is_error: true });
    }
    // todos os resultados do mesmo turno vão numa única mensagem
    this.historico.push({ role: 'user', content: p.resultados });
    return this.#loop();
  }

  #rodar(id: string, nome: string, entrada: Record<string, unknown>): Anthropic.Beta.BetaToolResultBlockParam {
    const f = this.#ferramentas.get(nome);
    if (!f) return { type: 'tool_result', tool_use_id: id, content: `ferramenta desconhecida: ${nome}`, is_error: true };
    try {
      const r = f.executar(entrada, { db: this.db, usuario: this.usuario });
      const erro = typeof r === 'object' && r !== null && 'erro' in r;
      return { type: 'tool_result', tool_use_id: id, content: JSON.stringify(r), is_error: erro || undefined };
    } catch (e) {
      return { type: 'tool_result', tool_use_id: id, content: `falha: ${(e as Error).message}`, is_error: true };
    }
  }

  async #loop(): Promise<Saida> {
    for (let volta = 0; volta < this.maxVoltas; volta++) {
      const r = await this.#chamar({
        model: MODELO,
        max_tokens: 16000,
        system: SISTEMA,
        tools: FERRAMENTAS.map((f) => f.definicao),
        messages: this.historico,
        output_config: { effort: 'medium' },
        // se o classificador recusar, a própria API tenta o modelo reserva adequado
        betas: ['server-side-fallback-2026-07-01'],
        fallbacks: 'default',
      });
      const texto = r.content.flatMap((b) => (b.type === 'text' ? [b.text] : [])).join('\n').trim();
      if (r.stop_reason === 'refusal') {
        // resposta recusada não entra no histórico; o usuário reformula
        this.historico.pop();
        return { tipo: 'recusado', texto: 'Não consigo ajudar com esse pedido. Tente reformular.' };
      }
      // o conteúdo volta inteiro (inclusive blocos de raciocínio), nunca só o texto
      this.historico.push({ role: 'assistant', content: r.content });
      if (r.stop_reason === 'pause_turn') continue;
      if (r.stop_reason === 'max_tokens') return { tipo: 'resposta', texto: `${texto}\n[resposta cortada pelo limite de tamanho]` };
      const chamadas = r.content.filter((b): b is Anthropic.Beta.BetaToolUseBlock => b.type === 'tool_use');
      if (r.stop_reason !== 'tool_use' || chamadas.length === 0) return { tipo: 'resposta', texto };

      const resultados: Anthropic.Beta.BetaToolResultBlockParam[] = [];
      const acoes: AcaoPendente[] = [];
      for (const c of chamadas) {
        const f = this.#ferramentas.get(c.name);
        const entrada = (c.input ?? {}) as Record<string, unknown>;
        if (f?.efeito === 'escrita') {
          acoes.push({ id: c.id, ferramenta: c.name, entrada, resumo: f.resumir?.(entrada) ?? c.name });
        } else {
          resultados.push(this.#rodar(c.id, c.name, entrada));
        }
      }
      if (acoes.length) {
        this.#pendente = { acoes, resultados };
        return { tipo: 'confirmar', acoes, texto };
      }
      this.historico.push({ role: 'user', content: resultados });
    }
    return { tipo: 'resposta', texto: 'Parei: muitas voltas seguidas de ferramenta sem resposta final.' };
  }
}
