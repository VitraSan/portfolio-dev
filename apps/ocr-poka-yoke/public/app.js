import { conferir, vinValido } from '/conferencia.js';

const canvas = /** @type {HTMLCanvasElement} */ (document.getElementById('imagem'));
const ctx = canvas.getContext('2d');
const esperado = document.getElementById('esperado');
const resultado = document.getElementById('resultado');
const botaoLer = document.getElementById('ler');
let worker = null;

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

async function obterWorker() {
  if (worker) return worker;
  const mod = await import('/vendor/tesseract/tesseract.esm.min.js');
  const createWorker = mod.createWorker ?? mod.default.createWorker;
  worker = await createWorker('eng', 1, {
    workerPath: '/vendor/tesseract/worker.min.js',
    corePath: '/vendor/tesseract-core/',
    langPath: '/vendor/lang',
    gzip: true,
  });
  await worker.setParameters({ tessedit_char_whitelist: 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-' });
  return worker;
}

function mostrar(r) {
  const destaque = [...r.lido].map((c, i) => (r.diferencas.includes(i) ? `<mark>${c}</mark>` : c)).join('');
  const vin = r.esperado.length === 17 ? `<p>Dígito verificador do VIN esperado: ${vinValido(r.esperado) ? 'válido' : 'inválido'}</p>` : '';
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
    const w = await obterWorker();
    const { data } = await w.recognize(canvas);
    mostrar(conferir(data.text, esperado.value));
  } catch (e) {
    resultado.dataset.estado = 'erro';
    resultado.textContent = `Falha no OCR: ${e?.message ?? e}`;
  } finally {
    botaoLer.disabled = false;
  }
});

desenharAmostra();
