export const $ = (seletor, dentro = document) => dentro.querySelector(seletor);

export function criar(tag, classe, texto) {
  const el = document.createElement(tag);
  if (classe) el.className = classe;
  if (texto !== undefined) el.textContent = texto;
  return el;
}

export const PERFIS = { OPERADOR: 'Operador', LIDER: 'Líder', ADMIN: 'Administrador' };
export const ESTACOES = {
  SOLDA: 'Solda', PINTURA: 'Pintura', MONTAGEM_1: 'Montagem 1', MONTAGEM_2: 'Montagem 2', TESTE: 'Teste', INSPECAO: 'Inspeção',
};

export const opcoes = (textos) => Object.entries(textos).map(([valor, texto]) => new Option(texto, valor));

const irParaLogin = () => location.replace('entrar.html');

/** O valor do cookie volta no cabeçalho: outro site não consegue lê-lo, então não consegue forjar o pedido. */
const tokenCsrf = () => decodeURIComponent(document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1] ?? '');

export async function api(caminho, { metodo = 'GET', corpo } = {}) {
  const resposta = await fetch(`api/${caminho}`, {
    method: metodo,
    headers: { 'X-XSRF-TOKEN': tokenCsrf(), ...(corpo instanceof URLSearchParams ? {} : { 'content-type': 'application/json' }) },
    body: corpo instanceof URLSearchParams ? corpo : corpo && JSON.stringify(corpo),
  });
  if (resposta.status === 401 && caminho !== 'entrar') irParaLogin();
  return resposta;
}

/** Envia o formulário e mostra o resultado nele mesmo. */
export async function enviar(form, caminho, metodo, corpo, sucesso) {
  const aviso = $('.resultado', form);
  const botao = $('[type=submit]', form);
  aviso.textContent = '';
  botao.disabled = true;
  try {
    const resposta = await api(caminho, { metodo, corpo });
    const erro = resposta.ok ? '' : (await resposta.json().catch(() => ({}))).detail ?? 'Não foi possível concluir. Tente de novo.';
    aviso.dataset.tipo = erro ? 'erro' : 'ok';
    aviso.textContent = erro || sucesso;
    return resposta.ok;
  } catch {
    aviso.dataset.tipo = 'erro';
    aviso.textContent = 'Sem conexão com o servidor.';
    return false;
  } finally {
    botao.disabled = false;
  }
}

export async function sair() {
  await api('sair', { metodo: 'POST' });
  irParaLogin();
}
