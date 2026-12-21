# Plano de teste: painel de saúde dos serviços

**Objetivo:** garantir que a queda de um serviço é percebida em segundos e que o restart pelo painel é seguro.

## Escopo
- Dentro: checagem HTTP, estados (NO AR, LENTO, FORA, REINICIANDO), alarme visual e sonoro, restart com confirmação.
- Fora: autenticação de usuário (o painel roda em rede interna), histórico persistente.

## Riscos e como cada um é coberto

| Risco | Impacto | Cobertura |
|---|---|---|
| Serviço cai e ninguém percebe | parada de linha | E2E "serviço cai, painel dispara alarme…" |
| Alarme falso por instabilidade de rede | equipe ignora o alarme | unitário "uma falha isolada não dispara alarme" |
| Lentidão confundida com queda | restart desnecessário | E2E "serviço lento aparece como LENTO sem disparar alarme" |
| Restart disparado por engano | queda provocada | E2E "cancelar não reinicia" + API exige `x-confirmar` |
| Restart em sequência | serviço nunca sobe | unitário "respeita a espera" |
| Comando arbitrário via requisição | execução remota | comando vem só da configuração; a rota recebe apenas o id |
| Leitura de arquivo fora da pasta pública | vazamento | E2E "API não serve arquivos fora da pasta pública" |

## Critérios de saída
- Todos os testes automatizados verdes no CI.
- Teste exploratório de 15 min: derrubar, deixar lento, reiniciar duas vezes seguidas, silenciar alarme, recarregar a página durante o alarme.

## Fora do automatizado (manual)
- O som toca no navegador da sala de controle, depois do clique em "Ativar som".
- O painel continua legível de 3 m de distância (contraste e tamanho).
