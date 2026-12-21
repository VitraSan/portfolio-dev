import { test, expect } from '@playwright/test';

const PAINEL = 'http://localhost:4100';
const cartao = (page: import('@playwright/test').Page, id: string) => page.locator(`.servico[data-id="${id}"]`);

test('serviço cai, painel dispara alarme, restart pelo painel traz de volta', async ({ page, request }) => {
  await page.goto(PAINEL);
  await expect(cartao(page, 'api-pedidos')).toHaveAttribute('data-estado', 'NO_AR');
  await expect(page.locator('body')).toHaveAttribute('data-alarme', 'nao');

  // derruba o serviço fake
  await request.post('http://127.0.0.1:4101/quebrar').catch(() => {});

  await expect(cartao(page, 'api-pedidos')).toHaveAttribute('data-estado', 'FORA', { timeout: 10_000 });
  await expect(page.locator('body')).toHaveAttribute('data-alarme', 'sim');
  await expect(page.locator('#resumo')).toContainText('API de pedidos fora do ar');
  await expect(page.locator('#silenciar')).toBeVisible();
  await expect(cartao(page, 'api-etiquetas')).toHaveAttribute('data-estado', 'NO_AR');

  // cancelar não reinicia
  await cartao(page, 'api-pedidos').getByRole('button', { name: 'Reiniciar' }).click();
  await page.getByRole('button', { name: 'Cancelar' }).click();
  await expect(cartao(page, 'api-pedidos')).toHaveAttribute('data-estado', 'FORA');

  // confirmar reinicia
  await cartao(page, 'api-pedidos').getByRole('button', { name: 'Reiniciar' }).click();
  await page.locator('#confirmar-sim').click();
  await expect(cartao(page, 'api-pedidos')).toHaveAttribute('data-estado', /REINICIANDO|NO_AR/);
  await expect(cartao(page, 'api-pedidos')).toHaveAttribute('data-estado', 'NO_AR', { timeout: 10_000 });
  await expect(page.locator('body')).toHaveAttribute('data-alarme', 'nao');
});

test('serviço lento aparece como LENTO sem disparar alarme', async ({ page, request }) => {
  await page.goto(PAINEL);
  await request.post('http://127.0.0.1:4102/lento?ms=1000');
  try {
    await expect(cartao(page, 'api-etiquetas')).toHaveAttribute('data-estado', 'LENTO', { timeout: 10_000 });
    await expect(page.locator('body')).toHaveAttribute('data-alarme', 'nao');
  } finally {
    await request.post('http://127.0.0.1:4102/lento?ms=0');
  }
});

test('API recusa restart sem o cabeçalho de confirmação', async ({ request }) => {
  const r = await request.post(`${PAINEL}/api/servicos/api-pedidos/reiniciar`);
  expect(r.status()).toBe(428);
});

test('API não serve arquivos fora da pasta pública', async ({ request }) => {
  const r = await request.get(`${PAINEL}/..%2F..%2Fpackage.json`);
  expect([400, 404]).toContain(r.status());
});
