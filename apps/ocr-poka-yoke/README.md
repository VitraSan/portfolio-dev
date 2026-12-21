# ocr-poka-yoke

Confere se a etiqueta colada na peça é a esperada, lendo por OCR no próprio navegador.

```bash
node apps/ocr-poka-yoke/servidor.ts   # http://localhost:4200
```

- **Offline:** o Tesseract.js, o WASM e os dados do idioma são servidos pelo próprio servidor (rede de fábrica sem internet).
  O E2E falha se qualquer requisição sair para fora.
- **Comparação tolerante ao OCR, rígida com o erro real:** alinhamento por distância de edição. Um caractere perdido
  conta como 1 diferença, em vez de deslocar o resto; `O`/`0`, `I`/`1`, `S`/`5` são corrigidos só onde o formato esperado pede dígito ou letra.
- **VIN:** cálculo do dígito verificador (posição 9).

O botão "Gerar amostra" desenha o texto num canvas para testar sem câmera; a opção "com um caractere errado" prova que a troca é pega.
