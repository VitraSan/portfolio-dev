-- Tudo o que aconteceu. A chave é o id do evento: é ela que impede contar duas vezes.
create table evento (
    id          uuid primary key,
    carro       varchar(20) not null,
    estacao     varchar(20) not null,
    tipo        varchar(10) not null,
    quando      timestamptz not null,
    recebido_em timestamptz not null default now()
);
create index evento_carro on evento (carro);

-- Estado calculado a partir dos eventos.
create table carro (
    numero       varchar(20) primary key,
    concluido_em timestamptz,
    versao       bigint not null
);

create table passagem (
    carro           varchar(20) not null references carro,
    ordem           integer not null,
    estacao         varchar(20) not null,
    entrada         timestamptz,
    saida           timestamptz,
    saida_presumida boolean not null,
    primary key (carro, ordem)
);
create index passagem_aberta on passagem (estacao) where saida is null;
create index passagem_saida on passagem (saida);

-- Mensagens recusadas, para alguém olhar depois.
create table evento_invalido (
    particao     integer not null,
    deslocamento bigint not null,
    motivo       varchar(300) not null,
    conteudo     varchar(2000) not null,
    recebido_em  timestamptz not null default now(),
    primary key (particao, deslocamento)
);
