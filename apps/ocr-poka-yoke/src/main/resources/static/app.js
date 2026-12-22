const canvas = /** @type {HTMLCanvasElement} */ (document.getElementById('imagem'));
const ctx = canvas.getContext('2d');
const esperado = document.getElementById('esperado');
const resultado = document.getElementById('resultado');
const botaoLer = document.getElementById('ler');

function desenharAmostra() {
  let texto = esperado.value.trim().toUpperCase();
  if (document.getElementById('erro-amostra').checked && texto.length) {
    const i = Math.floor(texto.length / 2);
    texto = texto.slice(0, i) + (texto[i] === 'X' ? 'Y' : 'X') + texto.slice(i + 1);
  }
  ctx.fillStyle = '#fff';
  ctx.fillRect(0, 0, canvas.width, canvas.height);
  ctx.fillStyle = '#000';
  ctx.font = 'bold 64px Consolas, "Courier New", monospace';
  ctx.textBaseline = 'middle';
  ctx.fillText(texto, 30, canvas.height / 2);
}

document.getElementById('amostra').addEventListener('click', desenharAmostra);
document.getElementById('foto').addEventListener('change', async (ev) => {
  const arquivo = ev.target.files?.[0];
  if (!arquivo) return;
  const img = await createImageBitmap(arquivo);
  const escala = Math.min(1, 1600 / img.width);
  canvas.width = img.width * escala;
  canvas.height = img.height * escala;
  ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
});

async function lerNoServidor() {
  const imagem = await new Promise((ok) => canvas.toBlob(ok, 'image/png'));
  const dados = new FormData();
  dados.set('imagem', imagem, 'etiqueta.png');
  dados.set('esperado', esperado.value);
  const resposta = await fetch('/api/conferir', { method: 'POST', body: dados });
  const corpo = await resposta.json();
  if (!resposta.ok) throw new Error(corpo.erro ?? `HTTP ${resposta.status}`);
  return corpo;
}

function mostrar({ conferencia: r, vinValido }) {
  const destaque = [...r.lido].map((c, i) => (r.diferencas.includes(i) ? `<mark>${c}</mark>` : c)).join('');
  const vin = vinValido !== null ? `<p>Dígito verificador do VIN esperado: ${vinValido ? 'válido' : 'inválido'}</p>` : '';
  resultado.dataset.estado = r.confere ? 'ok' : 'erro';
  resultado.innerHTML = `<strong id="veredito">${r.confere ? 'CONFERE' : 'NÃO CONFERE'}</strong>
    <p>Lido: <span class="codigo" id="lido">${destaque || '(nada)'}</span></p>
    <p>Esperado: <span class="codigo">${r.esperado}</span></p>${r.motivo ? `<p>${r.motivo}</p>` : ''}${vin}`;
}

document.getElementById('form').addEventListener('submit', async (ev) => {
  ev.preventDefault();
  botaoLer.disabled = true;
  resultado.dataset.estado = 'lendo';
  resultado.textContent = 'Lendo a imagem…';
  try {
    mostrar(await lerNoServidor());
  } catch (e) {
    resultado.dataset.estado = 'erro';
    resultado.textContent = `Falha no OCR: ${e?.message ?? e}`;
  } finally {
    botaoLer.disabled = false;
  }
});

desenharAmostra();
