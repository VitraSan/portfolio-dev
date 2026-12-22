# ocr-poka-yoke

Confere se a etiqueta colada na peça é a esperada, lendo por OCR. Spring Boot 4 + Tesseract (Tess4J).

```bash
mvn -pl apps/ocr-poka-yoke spring-boot:run   # http://localhost:4200
```

No Windows a biblioteca nativa já vem no jar do Tess4J. No Linux, instale antes: `sudo apt-get install tesseract-ocr`.

- **Offline:** o OCR roda no próprio servidor e os dados do idioma vêm no jar (rede de fábrica sem internet).
  O E2E falha se a página fizer qualquer requisição para fora.
- **Comparação tolerante ao OCR, rígida com o erro real:** alinhamento por distância de edição. Um caractere perdido
  conta como 1 diferença, em vez de deslocar o resto; `O`/`0`, `I`/`1`, `S`/`5` são corrigidos só onde o formato esperado pede dígito ou letra.
- **VIN:** cálculo do dígito verificador (posição 9).
- **Upload:** a dimensão é conferida antes de decodificar; um PNG pequeno que se expande para gigabytes é recusado.

O botão "Gerar amostra" desenha o texto num canvas para testar sem câmera; a opção "com um caractere errado" prova que a troca é pega.

```bash
mvn -pl apps/ocr-poka-yoke verify -Pe2e
```
