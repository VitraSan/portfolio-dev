import { $, api, criar, enviar, ESTACOES, opcoes, PERFIS } from './sessao.js';

const ACOES = {
  ENTROU: 'Entrou', SAIU: 'Saiu', SENHA_ERRADA: 'Errou a senha', BLOQUEADO: 'Bloqueado por erros', SENHA_TROCADA: 'Trocou a senha',
  USUARIO_CRIADO: 'Criou conta', USUARIO_ALTERADO: 'Alterou conta', EVENTO_ENVIADO: 'Enviou evento',
};
const eu = await (await api('eu')).json();

function celula(conteudo) {
  const td = criar('td');
  td.append(conteudo);
  return td;
}

/** Só o operador tem estação. */
function ligar(perfil, estacao) {
  const ajustar = () => {
    estacao.disabled = perfil.value !== 'OPERADOR';
    if (estacao.disabled) estacao.selectedIndex = -1;
    else if (estacao.selectedIndex < 0) estacao.selectedIndex = 0;
  };
  perfil.addEventListener('change', ajustar);
  ajustar();
}

function linha(u) {
  const tr = criar('tr');
  tr.dataset.login = u.login;
  const perfil = criar('select');
  perfil.append(...opcoes(PERFIS));
  perfil.value = u.perfil;
  perfil.setAttribute('aria-label', `Perfil de ${u.login}`);
  const estacao = criar('select');
  estacao.append(...opcoes(ESTACOES));
  if (u.estacao) estacao.value = u.estacao;
  estacao.setAttribute('aria-label', `Estação de ${u.login}`);
  ligar(perfil, estacao);

  const salvar = criar('button', '', 'Salvar');
  const alternar = criar('button', '', u.ativo ? 'Desativar' : 'Reativar');
  const gravar = async (ativo) => {
    const resposta = await api(`usuarios/${u.login}`, {
      metodo: 'PUT', corpo: { perfil: perfil.value, estacao: estacao.disabled ? null : estacao.value, ativo },
    });
    const aviso = $('#resultado');
    aviso.dataset.tipo = resposta.ok ? 'ok' : 'erro';
    aviso.textContent = resposta.ok ? `Acesso de ${u.login} atualizado; as sessões abertas foram encerradas.`
      : (await resposta.json().catch(() => ({}))).detail ?? 'Não foi possível alterar.';
    await carregar();
  };
  salvar.addEventListener('click', () => gravar(u.ativo));
  alternar.addEventListener('click', () => gravar(!u.ativo));

  const acoes = criar('div', 'acoes');
  if (u.login === eu.login) {
    perfil.disabled = true;
    acoes.append('é você');
  } else {
    acoes.append(salvar, alternar);
  }
  tr.append(celula(u.login), celula(u.nome), celula(perfil), celula(estacao), celula(u.ativo ? 'Ativo' : 'Desativado'), celula(acoes));
  return tr;
}

async function carregar() {
  const [usuarios, auditoria] = await Promise.all(['usuarios', 'auditoria'].map(async (c) => (await api(c)).json()));
  $('#contas tbody').replaceChildren(...usuarios.map(linha));
  $('#auditoria tbody').replaceChildren(...auditoria.map((r) => {
    const tr = criar('tr');
    tr.append(...[new Date(r.quando).toLocaleString('pt-BR'), r.quem, ACOES[r.acao], r.detalhe].map(celula));
    return tr;
  }));
}

const nova = $('#nova');
nova.perfil.append(...opcoes(PERFIS));
nova.estacao.append(...opcoes(ESTACOES));
ligar(nova.perfil, nova.estacao);
nova.addEventListener('submit', async (e) => {
  e.preventDefault();
  const { estacao = null, ...dados } = Object.fromEntries(new FormData(nova));
  if (await enviar(nova, 'usuarios', 'POST', { ...dados, estacao }, `Conta ${dados.login} criada.`)) {
    nova.reset();
    nova.perfil.dispatchEvent(new Event('change'));
    await carregar();
  }
});

await carregar();
