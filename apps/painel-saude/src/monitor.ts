import { spawn } from 'node:child_process';

export interface Servico {
  id: string;
  nome: string;
  /** Endpoint de saúde. 2xx e 3xx contam como no ar. */
  url: string;
  timeoutMs?: number;
  /** Acima disso o serviço está no ar, mas lento. */
  lentoMs?: number;
  /** Comando fixo de restart. Sem isto, o botão de reiniciar não aparece. */
  reiniciar?: { comando: string; args?: string[] };
}

export type Estado = 'NO_AR' | 'LENTO' | 'FORA' | 'REINICIANDO' | 'DESCONHECIDO';

export interface Checagem {
  ok: boolean;
  status?: number;
  ms: number;
  erro?: string;
}

export interface Situacao {
  id: string;
  nome: string;
  estado: Estado;
  ultima?: Checagem;
  historico: number[];
  falhasSeguidas: number;
  podeReiniciar: boolean;
  desde: string;
}

/** Regra pura, fácil de testar: o que a checagem diz sobre o serviço. */
export function classificar(c: Checagem, lentoMs = 1500): Estado {
  if (!c.ok) return 'FORA';
  return c.ms > lentoMs ? 'LENTO' : 'NO_AR';
}

export async function checar(url: string, timeoutMs = 3000, agora = () => performance.now()): Promise<Checagem> {
  const t0 = agora();
  try {
    const r = await fetch(url, { signal: AbortSignal.timeout(timeoutMs), redirect: 'manual', cache: 'no-store' });
    await r.body?.cancel();
    const ms = Math.round(agora() - t0);
    return { ok: r.status < 400, status: r.status, ms, erro: r.status >= 400 ? `HTTP ${r.status}` : undefined };
  } catch (e) {
    const ms = Math.round(agora() - t0);
    const nome = (e as Error).name;
    return { ok: false, ms, erro: nome === 'TimeoutError' ? `sem resposta em ${timeoutMs} ms` : 'conexão recusada' };
  }
}

export interface OpcoesMonitor {
  /** Falhas seguidas antes de declarar FORA (evita alarme por um pacote perdido). */
  falhasParaAlarme?: number;
  /** Tempo mínimo entre dois restarts do mesmo serviço. */
  esperaReinicioMs?: number;
  checar?: typeof checar;
  executar?: (comando: string, args: string[]) => void;
}

export function executarDesanexado(comando: string, args: string[]) {
  const cmd = comando === 'node' ? process.execPath : comando;
  const p = spawn(cmd, args, { detached: true, stdio: 'ignore', shell: false, windowsHide: true });
  p.on('error', () => {});
  p.unref();
}

export class Monitor {
  readonly servicos: Servico[];
  #situacao = new Map<string, Situacao>();
  #ultimoReinicio = new Map<string, number>();
  #opcoes: Required<OpcoesMonitor>;

  constructor(servicos: Servico[], opcoes: OpcoesMonitor = {}) {
    const ids = new Set<string>();
    for (const s of servicos) {
      if (!/^[a-z0-9-]+$/.test(s.id)) throw new Error(`id inválido: ${s.id}`);
      if (ids.has(s.id)) throw new Error(`id repetido: ${s.id}`);
      ids.add(s.id);
      new URL(s.url);
    }
    this.servicos = servicos;
    this.#opcoes = {
      falhasParaAlarme: opcoes.falhasParaAlarme ?? 2,
      esperaReinicioMs: opcoes.esperaReinicioMs ?? 30_000,
      checar: opcoes.checar ?? checar,
      executar: opcoes.executar ?? executarDesanexado,
    };
    const agora = new Date().toISOString();
    for (const s of servicos) {
      this.#situacao.set(s.id, {
        id: s.id, nome: s.nome, estado: 'DESCONHECIDO', historico: [], falhasSeguidas: 0,
        podeReiniciar: !!s.reiniciar, desde: agora,
      });
    }
  }

  situacao(): Situacao[] {
    return this.servicos.map((s) => structuredClone(this.#situacao.get(s.id)!));
  }

  get alarme(): boolean {
    return [...this.#situacao.values()].some((s) => s.estado === 'FORA');
  }

  async rodada(): Promise<void> {
    await Promise.all(this.servicos.map(async (s) => {
      const c = await this.#opcoes.checar(s.url, s.timeoutMs);
      const sit = this.#situacao.get(s.id)!;
      sit.ultima = c;
      sit.historico = [...sit.historico, c.ok ? c.ms : -1].slice(-30);
      sit.falhasSeguidas = c.ok ? 0 : sit.falhasSeguidas + 1;
      let novo = classificar(c, s.lentoMs);
      if (novo === 'FORA' && sit.falhasSeguidas < this.#opcoes.falhasParaAlarme) {
        novo = sit.estado === 'DESCONHECIDO' ? 'DESCONHECIDO' : sit.estado; // ainda não confirmou
      }
      if (sit.estado === 'REINICIANDO' && !c.ok) novo = 'REINICIANDO';
      if (novo !== sit.estado) {
        sit.estado = novo;
        sit.desde = new Date().toISOString();
      }
    }));
  }

  /**
   * Restart só de comando configurado, nunca vindo da requisição.
   * Retorna o motivo da recusa, ou null se disparou.
   */
  reiniciar(id: string, agora = Date.now()): string | null {
    const s = this.servicos.find((x) => x.id === id);
    if (!s) return 'serviço não existe';
    if (!s.reiniciar) return 'serviço sem comando de restart configurado';
    const ultimo = this.#ultimoReinicio.get(id);
    if (ultimo !== undefined && agora - ultimo < this.#opcoes.esperaReinicioMs) {
      return `aguarde ${Math.ceil((this.#opcoes.esperaReinicioMs - (agora - ultimo)) / 1000)} s para reiniciar de novo`;
    }
    this.#ultimoReinicio.set(id, agora);
    const sit = this.#situacao.get(id)!;
    sit.estado = 'REINICIANDO';
    sit.desde = new Date(agora).toISOString();
    this.#opcoes.executar(s.reiniciar.comando, s.reiniciar.args ?? []);
    return null;
  }
}
