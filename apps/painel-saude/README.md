# painel-saude

Painel que checa os serviços por HTTP, dispara alarme visual e sonoro quando um cai e permite reiniciar pelo painel.
Spring Boot 4, `HttpClient` do JDK e threads virtuais.

```bash
mvn -pl apps/painel-saude spring-boot:test-run@demo   # sobe 2 serviços fake e o painel em http://localhost:4100
curl -X POST http://127.0.0.1:4101/quebrar         # derruba um serviço
curl -X POST "http://127.0.0.1:4102/lento?1000"    # deixa outro lento
```

Para usar com serviços de verdade, preencha `painel.servicos` no [`application.yml`](src/main/resources/application.yml).

**Decisões de segurança e confiabilidade**
- O restart executa só o comando da configuração, sem shell; a rota recebe apenas o id do serviço.
- A rota exige o cabeçalho `x-confirmar: sim`, que um formulário de outro site não consegue enviar.
- Intervalo mínimo entre restarts do mesmo serviço.
- Duas falhas seguidas para declarar FORA; uma falha isolada não acorda ninguém.
- Cada checagem roda na sua thread virtual: um serviço lento não atrasa os outros.
- O som só toca depois que alguém clica em "Ativar som" (regra dos navegadores) e pode ser silenciado por 5 min.

**Testes:** unitários do monitor (com relógio, checagem e execução injetados), do verificador contra um servidor HTTP
real e E2E com Playwright: derrubar, ver o alarme, cancelar o restart, confirmar o restart, ver voltar; lentidão sem
alarme; API sem confirmação; path traversal.
Plano de teste em [portfolio-qa](https://github.com/VitraSan/portfolio-qa/blob/main/docs/qa/plano-de-teste-painel.md).

```bash
mvn -pl apps/painel-saude verify -Pe2e
```
