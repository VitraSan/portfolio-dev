# rastreador

Rastreador de produção ao vivo: cada carro que entra ou sai de uma estação gera um evento, e o painel mostra onde está cada um, quem passou do limite e qual estação segura a linha.
Spring Boot 4, Spring Security, Kafka, PostgreSQL, JPA e Docker. Os carros são fictícios, gerados por um simulador.

![Painel com seis estações, carros atrasados em vermelho e a Montagem 1 marcada como gargalo](docs/painel.gif)

## Rodar

Só precisa do Docker. Nesta pasta:

```bash
docker compose up --build    # painel em http://localhost:4300
docker compose down -v       # encerra e apaga os dados
```

Entre com um destes logins. A senha dos três é `demonstracao`, pública de propósito: só existe na demonstração.

| Login | Perfil | O que pode |
|---|---|---|
| `operador` | Operador da Solda | Ver o painel e registrar eventos **só na própria estação** |
| `lider` | Líder | Registrar em qualquer estação e ver as mensagens inválidas |
| `admin` | Administrador | Cuidar das contas, ver a auditoria e as mensagens inválidas. **Não registra produção** |

Para desenvolver, com Java 21, Maven e o Docker aberto, na raiz do repositório:

```bash
mvn -pl apps/rastreador spring-boot:test-run@demo    # sobe Kafka e PostgreSQL sozinho
mvn -pl apps/rastreador test                         # 40 testes de regra, sem Docker
mvn -pl apps/rastreador verify -Pe2e                 # mais 38 com Kafka, PostgreSQL e navegador
```

## Como funciona

```mermaid
flowchart LR
  S[Simulador] --> T
  A["API: POST /api/eventos"] --> T[["Kafka: linha.eventos"]]
  T --> C[Consumidor]
  C -->|inválido| D[["linha.eventos.invalidos"]]
  C -->|evento e trajeto, na mesma transação| B[(PostgreSQL)]
  D --> B
  B -->|estado completo a cada segundo| P[Painel]
```

## Problemas que ele resolve

| Problema | Solução |
|---|---|
| **Evento repetido.** O Kafka pode entregar a mesma mensagem mais de uma vez | O id do evento é a chave primária; `insert ... on conflict do nothing` decide em uma instrução se ele é novo |
| **Evento fora de ordem.** A saída da solda chega depois da entrada na pintura | [`Trajeto`](src/main/java/io/github/vitrasan/rastreador/dominio/Trajeto.java) é calculado do conjunto de eventos, pela hora do fato. A ordem de chegada não entra na conta |
| **Leitura perdida.** Ninguém registrou a saída | A saída é presumida pela entrada seguinte, identificada na tela e deixada fora da média |
| **Mensagem inválida.** JSON cortado, estação que não existe | Vai para outro tópico com o motivo (`GET /api/invalidos`), sem travar as seguintes |
| **Banco fora do ar** | O evento fica no Kafka e é repetido até passar. Só a mensagem inválida é separada |
| **Estação parada.** Ninguém sai dela, então a média antiga continua boa | Os carros atrasados entram na média mesmo sem ter saído |
| **Painel fechado ou sem rede** | Cada envio traz o estado inteiro; ao reconectar não falta nada. Sem notícias por 5 s, o painel avisa |

## Login e permissões

![Tela de usuários, com as contas, o formulário de nova conta e a auditoria](docs/usuarios.png)

| Risco | Proteção |
|---|---|
| **Rota nova sem controle** | O que não está na lista de [`SegurancaConfig`](src/main/java/io/github/vitrasan/rastreador/acesso/SegurancaConfig.java) é negado. Um teste compara as rotas da aplicação com a matriz de permissões e quebra o build se faltar alguma |
| **Pessoa desligada com a tela aberta** | Cada conta tem uma versão, que sobe quando o acesso ou a senha muda. Sessão com versão antiga cai na chamada seguinte, e a transmissão ao vivo, em até 1 segundo |
| **Adivinhar senha** | Cinco erros seguidos bloqueiam a conta por 1 minuto. A contagem é uma instrução só no banco, então tentativas simultâneas não escapam |
| **Descobrir quais logins existem** | Login inexistente, senha errada, conta bloqueada e desativada dão a mesma resposta |
| **Sistema sem administrador** | Ninguém altera o próprio acesso, e uma trava no banco impede dois administradores de se desativarem ao mesmo tempo |
| **Senha na auditoria** | O texto digitado no login não é gravado: é comum alguém escrever a senha no campo errado |
| **Outro site usar a sessão (CSRF)** | Token em toda alteração e cookie `SameSite=Strict`. Programas mandam usuário e senha a cada chamada, sem cookie |

Fora da demonstração não há conta pronta: defina `ADMIN_SENHA` na primeira execução para criar o `admin`, e `COOKIE_SEGURO=true` quando houver HTTPS.

## Decisões

- **A chave da mensagem é o carro.** Os eventos dele caem na mesma partição e são processados um por vez; carros diferentes seguem em paralelo.
- **Recalcular em vez de atualizar.** Um carro tem poucas dezenas de eventos. Refazer a conta é barato e elimina a classe inteira de erros de ordem.
- **Server-Sent Events, não WebSocket.** O painel só recebe, e o navegador já sabe reconectar.
- **Versão no carro (`@Version`).** Se dois consumidores mexerem no mesmo carro durante um rebalanceamento, o segundo falha e tenta de novo.

**Limites conhecidos:** não há HTTPS, então o Compose só abre a porta para a própria máquina. As sessões ficam na memória: reiniciar a aplicação pede login de novo. Quem souber um login consegue bloqueá-lo por 1 minuto errando a senha. O Kafka roda com um nó só, sem réplica nem senha.

## Testes

- **Regras:** 2.000 combinações de ordem e repetição dos mesmos eventos têm de dar o mesmo trajeto; valor limite do atraso; estação parada.
- **Integração, com Testcontainers:** evento entregue três vezes, fora de ordem, mensagem inválida, banco indisponível, API e transmissão.
- **Acesso:** matriz com todas as rotas e perfis, bloqueio, erros simultâneos, CSRF, sessão derrubada, disputa entre administradores.
- **Navegador, com Playwright:** o carro anda sem recarregar a página, atraso e gargalo, queda e volta da conexão, trajeto, login, troca de senha, administração de contas.
- **CI:** além dos testes, sobe o Compose e confere se os carros chegam ao painel.

Desistir quando o banco cai e insistir na mensagem inválida foram defeitos colocados de propósito, assim como tirar a trava entre administradores, a queda da sessão, o token contra CSRF e a restrição de uma rota. Os testes pegaram todos.

## API

```bash
curl -u lider:demonstracao -X POST localhost:4300/api/eventos -H 'content-type: application/json' \
  -d '{"carro":"TESTE-1","estacao":"SOLDA","tipo":"ENTRADA"}'
curl -u lider:demonstracao localhost:4300/api/carros/TESTE-1
```

`id` e `quando` são opcionais. Se a resposta for 503, reenvie com o mesmo `id`: o evento não é contado duas vezes.
