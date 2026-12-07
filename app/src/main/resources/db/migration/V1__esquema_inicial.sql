-- Esquema da primeira versão implantada (gerado antes pelo Hibernate com ddl-auto=update).
-- IF NOT EXISTS permite aplicar esta versão sobre o banco que já existe no Debian.
CREATE TABLE IF NOT EXISTS usuarios (
    id integer, ativo boolean not null, password_hash varchar(255) not null, perfil varchar(255) not null,
    username varchar(255) unique, primary key (id));

CREATE TABLE IF NOT EXISTS auditoria (
    id integer, acao varchar(255) not null, correlation_id varchar(255) not null,
    detalhes_sanitizados varchar(1000), instante timestamp not null, perfil varchar(255) not null,
    recurso varchar(255) not null, resultado varchar(255) not null, usuario varchar(255) not null, primary key (id));

CREATE TABLE IF NOT EXISTS configuracoes_versoes (
    id integer, aplicado_em timestamp not null, aplicado_por varchar(255) not null, parametro varchar(255) not null,
    revertida boolean not null, servico varchar(255) not null, valor_anterior varchar(255) not null,
    valor_novo varchar(255) not null, primary key (id));

CREATE TABLE IF NOT EXISTS instancias_vdi (
    id integer, cpus integer not null, criada_em timestamp, estado varchar(255), imagem_base varchar(255),
    ip_atribuido varchar(255), nome varchar(255) not null unique, perfil varchar(255), proprietario varchar(255),
    ram_mb integer not null, uuid_virtual_box varchar(255), primary key (id));

CREATE TABLE IF NOT EXISTS tarefas (
    id integer, alvo varchar(255), criada_em timestamp, duracao_ms bigint, finalizada_em timestamp,
    mensagem_retorno varchar(1000), solicitado_por varchar(255), status varchar(255), tipo varchar(255),
    primary key (id));
