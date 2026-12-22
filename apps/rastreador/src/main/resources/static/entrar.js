import { $, api } from './sessao.js';

const form = $('form');
form.addEventListener('submit', async (e) => {
  e.preventDefault();
  const aviso = $('.resultado', form);
  const botao = $('button', form);
  aviso.textContent = '';
  aviso.dataset.tipo = 'erro';
  botao.disabled = true;
  try {
    const { ok, status } = await api('entrar', { metodo: 'POST', corpo: new URLSearchParams(new FormData(form)) });
    if (ok) {
      location.replace('./');
      return;
    }
    // a mesma mensagem para qualquer motivo: não revela se o login existe nem se está bloqueado
    aviso.textContent = status === 401
      ? 'Login ou senha incorretos. Depois de 5 erros seguidos é preciso esperar 1 minuto.'
      : 'Não foi possível entrar. Recarregue a página e tente de novo.';
    form.password.value = '';
    form.password.focus();
  } catch {
    aviso.textContent = 'Sem conexão com o servidor.';
  } finally {
    botao.disabled = false;
  }
});
