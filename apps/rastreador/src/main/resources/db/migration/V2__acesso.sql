create table usuario (
    login         varchar(30) primary key check (login ~ '^[a-z0-9.]{3,30}$'),
    nome          varchar(80) not null,
    senha         varchar(100) not null, -- só o hash
    perfil        varchar(10) not null check (perfil in ('OPERADOR', 'LIDER', 'ADMIN')),
    estacao       varchar(20),
    ativo         boolean not null default true,
    -- sobe a cada mudança de acesso ou senha; sessão aberta com número antigo deixa de valer
    versao        integer not null default 1,
    falhas        integer not null default 0,
    bloqueado_ate timestamptz,
    check ((perfil = 'OPERADOR') = (estacao is not null))
);

create table auditoria (
    id      bigint generated always as identity primary key,
    quando  timestamptz not null default now(),
    quem    varchar(30) not null,
    acao    varchar(30) not null,
    detalhe varchar(200) not null
);
