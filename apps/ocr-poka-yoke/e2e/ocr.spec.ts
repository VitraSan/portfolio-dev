import { test, expect } from '@playwright/test';

test.describe.configure({ timeout: 90_000 });

test('amostra correta confere usando só arquivos locais', async ({ page }) => {
  const externos: string[] = [];
  page.on('request', (r) => {
    const u = r.url();
    if (!u.startsWith('http://localhost:4200') && !u.startsWith('blob:') && !u.startsWith('data:')) externos.push(u);
  });
  await page.goto('http://localhost:4200/');
  await page.getByRole('button', { name: 'Gerar amostra' }).click();
  await page.getByRole('button', { name: 'Ler e conferir' }).click();
  await expect(page.locator('#veredito')).toHaveText('CONFERE', { timeout: 60_000 });
  await expect(page.locator('#resultado')).toContainText('VIN esperado: válido');
  expect(externos, 'nenhuma requisição pode sair para a internet').toEqual([]);
});

test('amostra com um caractere trocado não confere', async ({ page }) => {
  await page.goto('http://localhost:4200/');
  await page.getByLabel('amostra com um caractere errado').check();
  await page.getByRole('button', { name: 'Gerar amostra' }).click();
  await page.getByRole('button', { name: 'Ler e conferir' }).click();
  await expect(page.locator('#veredito')).toHaveText('NÃO CONFERE', { timeout: 60_000 });
  // o caractere trocado tem de aparecer marcado; o OCR pode errar algum outro, então não fixamos o total
  await expect(page.locator('#lido mark', { hasText: 'Y' })).toHaveCount(1);
});
