/**
 * Migração de senha sem "dia D": o usuário com senha antiga (texto puro ou MD5) entra normalmente
 * e, nesse mesmo login, a senha é regravada com scrypt. Ninguém precisa resetar a senha.
 *
 * Regras que vieram de bug real:
 * - a migração nunca pode impedir o login: se gravar o hash novo falhar, o login segue;
 * - todo ponto que grava senha (troca, cadastro, reset) tem de gravar hash; senão a base volta a ter texto puro.
 */
import { scrypt as scryptCb, randomBytes, timingSafeEqual, createHash } from 'node:crypto';
import { promisify } from 'node:util';

const scrypt = promisify(scryptCb) as (senha: string, sal: Buffer, tamanho: number, opcoes: object) => Promise<Buffer>;

export const PARAMETROS = { N: 2 ** 14, r: 8, p: 1, tamanho: 32 } as const;

export type Formato = 'scrypt' | 'md5' | 'texto';

export function formatoDe(armazenado: string): Formato {
  if (armazenado.startsWith('$scrypt$')) return 'scrypt';
  if (/^[a-f0-9]{32}$/i.test(armazenado)) return 'md5';
  return 'texto';
}

export async function gerarHash(senha: string, p = PARAMETROS): Promise<string> {
  if (senha.length < 8) throw new RangeError('senha precisa ter ao menos 8 caracteres');
  const sal = randomBytes(16);
  const chave = await scrypt(senha.normalize('NFC'), sal, p.tamanho, { N: p.N, r: p.r, p: p.p, maxmem: 64 * 1024 * 1024 });
  return `$scrypt$N=${p.N},r=${p.r},p=${p.p}$${sal.toString('base64')}$${chave.toString('base64')}`;
}

function iguais(a: Buffer, b: Buffer) {
  return a.length === b.length && timingSafeEqual(a, b);
}

async function conferirScrypt(senha: string, armazenado: string) {
  const m = /^\$scrypt\$N=(\d+),r=(\d+),p=(\d+)\$([^$]+)\$([^$]+)$/.exec(armazenado);
  if (!m) return { ok: false, desatualizado: false };
  const [N, r, p] = [Number(m[1]), Number(m[2]), Number(m[3])];
  const esperado = Buffer.from(m[5], 'base64');
  const chave = await scrypt(senha.normalize('NFC'), Buffer.from(m[4], 'base64'), esperado.length, { N, r, p, maxmem: 64 * 1024 * 1024 });
  const desatualizado = N < PARAMETROS.N || r !== PARAMETROS.r || p !== PARAMETROS.p;
  return { ok: iguais(chave, esperado), desatualizado };
}

export interface Usuario { login: string; senha: string }

export interface Repositorio {
  buscar(login: string): Promise<Usuario | undefined>;
  gravarSenha(login: string, armazenado: string): Promise<void>;
}

export type Resultado =
  | { ok: true; migrado: boolean; avisoMigracao?: string }
  | { ok: false; motivo: 'credenciais inválidas' };

const FALHA = { ok: false, motivo: 'credenciais inválidas' } as const;
let hashFicticio: Promise<string> | undefined;

export async function entrar(repo: Repositorio, login: string, senha: string): Promise<Resultado> {
  const u = await repo.buscar(login.trim().toLowerCase());
  if (!u) {
    // gasta o mesmo tempo de um usuário existente, para não revelar quem existe
    hashFicticio ??= gerarHash('senha-ficticia-para-tempo');
    await conferirScrypt(senha, await hashFicticio);
    return FALHA;
  }
  const formato = formatoDe(u.senha);
  let ok: boolean;
  let precisaMigrar = formato !== 'scrypt';
  if (formato === 'scrypt') {
    const r = await conferirScrypt(senha, u.senha);
    ok = r.ok;
    precisaMigrar = r.desatualizado;
  } else if (formato === 'md5') {
    ok = iguais(createHash('md5').update(senha).digest(), Buffer.from(u.senha, 'hex'));
  } else {
    ok = iguais(Buffer.from(senha), Buffer.from(u.senha));
  }
  if (!ok) return FALHA;
  if (!precisaMigrar) return { ok: true, migrado: false };
  try {
    await repo.gravarSenha(u.login, await gerarHash(senha));
    return { ok: true, migrado: true };
  } catch (e) {
    return { ok: true, migrado: false, avisoMigracao: (e as Error).message };
  }
}

export async function trocarSenha(repo: Repositorio, login: string, atual: string, nova: string) {
  const r = await entrar(repo, login, atual);
  if (!r.ok) return r;
  await repo.gravarSenha(login.trim().toLowerCase(), await gerarHash(nova));
  return { ok: true as const };
}

/** Repositório em memória para testes e demo. */
export function repositorioEmMemoria(inicial: Usuario[]): Repositorio & { dump(): Usuario[] } {
  const dados = new Map(inicial.map((u) => [u.login, { ...u }]));
  return {
    async buscar(login) { const u = dados.get(login); return u && { ...u }; },
    async gravarSenha(login, armazenado) { dados.get(login)!.senha = armazenado; },
    dump: () => [...dados.values()].map((u) => ({ ...u })),
  };
}
