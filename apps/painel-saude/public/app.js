const ROTULO = { NO_AR: 'NO AR', LENTO: 'LENTO', FORA: 'FORA', REINICIANDO: 'REINICIANDO', DESCONHECIDO: '…' };
const lista = document.getElementById('lista');
const resumo = document.getElementById('resumo');
const botaoSom = document.getElementById('som');
const botaoSilenciar = document.getElementById('silenciar');
const dialogo = document.getElementById('confirmar');

let audio = null;
let silenciadoAte = 0;
let tom = null;

// O navegador só deixa tocar som depois de um clique, por isso o botão.
botaoSom.addEventListener('click', async () => {
  if (audio) { await audio.close(); audio = null; } else { audio = new AudioContext(); }
  botaoSom.setAttribute('aria-pressed', String(!!audio));
  botaoSom.textContent = audio ? 'Som do alarme ativo' : 'Ativar som do alarme';
});
botaoSilenciar.addEventListener('click', () => { silenciadoAte = Date.now() + 5 * 60_000; tocar(false); });

function tocar(ligado) {
  document.body.dataset.som = ligado ? 'tocando' : 'parado';
  if (!audio) return;
  if (ligado && !tom) {
    const osc = audio.createOscillator();
    const ganho = audio.createGain();
    osc.type = 'square';
    osc.frequency.value = 880;
    ganho.gain.value = 0.05;
    // bip-bip: liga e desliga o volume a cada 0,4 s
    const t = audio.currentTime;
    for (let i = 0; i < 600; i++) ganho.gain.setValueAtTime(i % 2 ? 0 : 0.05, t + i * 0.4);
    osc.connect(ganho).connect(audio.destination);
    osc.start();
    tom = osc;
  } else if (!ligado && tom) {
    tom.stop();
    tom = null;
  }
}

function spark(historico) {
  const w = 280, h = 36, max = Math.max(200, ...historico);
  const passo = w / Math.max(1, 29);
  const pontos = [];
  const falhas = [];
  historico.forEach((ms, i) => {
    const x = (i * passo).toFixed(1);
    if (ms < 0) falhas.push(`<line x1="${x}" x2="${x}" y1="0" y2="${h}"/>`);
    else pontos.push(`${x},${(h - 2 - (ms / max) * (h - 4)).toFixed(1)}`);
  });
  return `<svg class="spark" viewBox="0 0 ${w} ${h}" preserveAspectRatio="none" aria-hidden="true"><polyline points="${pontos.join(' ')}"/>${falhas.join('')}</svg>`;
}

function cartao(s) {
  const el = document.createElement('article');
  el.className = 'servico';
  el.dataset.id = s.id;
  el.dataset.estado = s.estado;
  const ultima = s.ultima
    ? (s.ultima.ok ? `${s.ultima.ms} ms · HTTP ${s.ultima.status}` : `${s.ultima.erro}`)
    : 'aguardando primeira checagem';
  const desde = new Date(s.desde).toLocaleTimeString('pt-BR');
  el.innerHTML = `
    <h2><span class="nome"></span><span class="estado">${ROTULO[s.estado]}</span></h2>
    <p class="detalhe">${ultima}</p>
    <p class="detalhe">neste estado desde ${desde}${s.falhasSeguidas ? ` · ${s.falhasSeguidas} falha(s) seguida(s)` : ''}</p>
    ${spark(s.historico)}`;
  el.querySelector('.nome').textContent = s.nome;
  if (s.podeReiniciar) {
    const b = document.createElement('button');
    b.type = 'button';
    b.textContent = 'Reiniciar';
    b.disabled = s.estado === 'REINICIANDO';
    b.addEventListener('click', () => pedirReinicio(s));
    el.append(b);
  }
  return el;
}

function pedirReinicio(s) {
  document.getElementById('confirmar-nome').textContent = s.nome;
  dialogo.returnValue = '';
  dialogo.showModal();
  dialogo.addEventListener('close', async () => {
    if (dialogo.returnValue !== 'sim') return;
    const r = await fetch(`/api/servicos/${s.id}/reiniciar`, { method: 'POST', headers: { 'x-confirmar': 'sim' } });
    if (!r.ok) alert((await r.json()).erro);
    atualizar();
  }, { once: true });
}

async function atualizar() {
  try {
    const r = await fetch('/api/status', { cache: 'no-store' });
    const dados = await r.json();
    lista.replaceChildren(...dados.servicos.map(cartao));
    const fora = dados.servicos.filter((s) => s.estado === 'FORA');
    resumo.textContent = fora.length
      ? `ALARME: ${fora.map((s) => s.nome).join(', ')} fora do ar`
      : `${dados.servicos.length} serviços monitorados · atualizado às ${new Date().toLocaleTimeString('pt-BR')}`;
    document.body.dataset.alarme = dados.alarme ? 'sim' : 'nao';
    botaoSilenciar.hidden = !dados.alarme;
    tocar(dados.alarme && Date.now() > silenciadoAte);
    document.title = dados.alarme ? '🔴 ALARME · Saúde dos serviços' : 'Saúde dos serviços';
  } catch {
    resumo.textContent = 'Painel sem conexão com o servidor de monitoramento';
    document.body.dataset.alarme = 'sim';
  }
}

atualizar();
setInterval(atualizar, 1000);
