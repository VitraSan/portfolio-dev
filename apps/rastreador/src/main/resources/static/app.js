const $ = (seletor, dentro = document) => dentro.querySelector(seletor);
const SEM_NOTICIAS = 5_000;

const postos = new Map(); // estação -> elementos
const carros = new Map(); // número -> botão
let ultimaMensagem = 0;

function criar(tag, classe, texto) {
  const el = document.createElement(tag);
  if (classe) el.className = classe;
  if (texto !== undefined) el.textContent = texto;
  return el;
}

function tempo(segundos) {
  const h = Math.floor(segundos / 3600);
  const m = Math.floor((segundos % 3600) / 60);
  const s = segundos % 60;
  if (h) return `${h}h${String(m).padStart(2, '0')}`;
  return m ? `${m}min${String(s).padStart(2, '0')}` : `${s}s`;
}

function posto({ estacao, nome }) {
  if (!postos.has(estacao)) {
    const li = criar('li', 'posto');
    li.dataset.estacao = estacao;
    const resumo = criar('p', 'resumo');
    const selo = criar('p', 'selo', 'Gargalo');
    const lista = criar('ul');
    li.append(criar('h2', '', nome), resumo, selo, lista);
    $('#linha').append(li);
    postos.set(estacao, { li, resumo, selo, lista });
  }
  return postos.get(estacao);
}

function carro(numero) {
  if (!carros.has(numero)) {
    const li = criar('li');
    const botao = criar('button', 'carro');
    botao.type = 'button';
    botao.dataset.carro = numero;
    botao.append(criar('strong', '', numero), criar('span'));
    botao.addEventListener('click', () => abrirTrajeto(numero));
    li.append(botao);
    carros.set(numero, li);
  }
  return carros.get(numero);
}

function desenhar(linha) {
  const naLinha = new Set();
  const atrasados = [];
  for (const p of linha.postos) {
    const el = posto(p);
    const gargalo = p.estacao === linha.gargalo;
    el.li.dataset.gargalo = gargalo ? 'sim' : 'nao';
    el.selo.hidden = !gargalo;
    const media = p.mediaSegundos === null ? 'sem média' : `média ${tempo(p.mediaSegundos)}`;
    el.resumo.textContent = `${p.carros.length} ${p.carros.length === 1 ? 'carro' : 'carros'} · ${media}`;
    p.carros.forEach((c, i) => {
      naLinha.add(c.numero);
      if (c.atrasado) atrasados.push({ ...c, nome: p.nome });
      const li = carro(c.numero);
      // só mexe no que mudou de lugar, para não tirar o foco de quem navega pelo teclado
      if (el.lista.children[i] !== li) el.lista.insertBefore(li, el.lista.children[i] ?? null);
      const botao = $('button', li);
      botao.dataset.atrasado = c.atrasado ? 'sim' : 'nao';
      $('span', botao).textContent = tempo(c.segundos) + (c.atrasado ? ' · atrasado' : '');
    });
  }
  for (const [numero, li] of carros) {
    if (!naLinha.has(numero)) {
      li.remove();
      carros.delete(numero);
    }
  }
  $('#na-linha').textContent = naLinha.size;
  $('#atrasados').textContent = atrasados.length;
  $('#concluidos').textContent = linha.concluidos;
  const pior = atrasados.sort((a, b) => b.segundos - a.segundos)[0];
  $('#aviso').textContent = pior
    ? `Carro ${pior.numero} há ${tempo(pior.segundos)} em ${pior.nome} (limite: ${tempo(linha.limiteSegundos)})`
    : `Nenhum carro acima do limite de ${tempo(linha.limiteSegundos)} por estação`;
}

function conexao(estado, texto) {
  if (document.body.dataset.conexao === estado) return;
  document.body.dataset.conexao = estado;
  $('#conexao').textContent = texto;
}

function conectar() {
  const fonte = new EventSource('api/linha/ao-vivo');
  fonte.onmessage = (e) => {
    ultimaMensagem = Date.now();
    conexao('ao-vivo', 'Ao vivo');
    desenhar(JSON.parse(e.data));
  };
  fonte.onerror = () => {
    conexao('fora', 'Sem conexão: os dados abaixo podem estar desatualizados');
    // o navegador reconecta sozinho quando a rede cai, mas desiste se o servidor responder com erro
    if (fonte.readyState === EventSource.CLOSED) setTimeout(conectar, 2_000);
  };
}

// a conexão pode continuar aberta sem chegar nada, por exemplo com o banco fora do ar
setInterval(() => {
  if (ultimaMensagem && Date.now() - ultimaMensagem > SEM_NOTICIAS) {
    conexao('fora', 'Sem conexão: os dados abaixo podem estar desatualizados');
  }
}, 1_000);

async function abrirTrajeto(numero) {
  const resposta = await fetch(`api/carros/${encodeURIComponent(numero)}`);
  if (!resposta.ok) return;
  const { passagens } = await resposta.json();
  const hora = (iso) => (iso ? new Date(iso).toLocaleTimeString('pt-BR') : 'não registrada');
  $('#trajeto-titulo').textContent = `Carro ${numero}`;
  $('#trajeto tbody').replaceChildren(...passagens.map((p) => {
    const tr = criar('tr');
    const saida = p.saida ? hora(p.saida) + (p.saidaPresumida ? ' (presumida)' : '') : 'na estação';
    const duracao = p.entrada && p.saida ? tempo(Math.round((new Date(p.saida) - new Date(p.entrada)) / 1000)) : '–';
    tr.append(criar('td', '', $('h2', postos.get(p.estacao).li).textContent),
      criar('td', '', hora(p.entrada)), criar('td', '', saida), criar('td', '', duracao));
    return tr;
  }));
  $('#trajeto').showModal();
}

conectar();
