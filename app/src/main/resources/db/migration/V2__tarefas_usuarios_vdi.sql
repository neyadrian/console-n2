-- Tarefas com identificador, chave de idempotência e estado antes/depois (§6).
ALTER TABLE tarefas ADD COLUMN acao varchar(255);
ALTER TABLE tarefas ADD COLUMN perfil_solicitante varchar(255);
ALTER TABLE tarefas ADD COLUMN chave_idempotencia varchar(255);
ALTER TABLE tarefas ADD COLUMN iniciada_em timestamp;
ALTER TABLE tarefas ADD COLUMN estado_antes varchar(255);
ALTER TABLE tarefas ADD COLUMN estado_depois varchar(255);
ALTER TABLE tarefas ADD COLUMN correlation_id varchar(255);
CREATE UNIQUE INDEX IF NOT EXISTS ux_tarefas_chave ON tarefas (chave_idempotencia);
CREATE INDEX IF NOT EXISTS ix_tarefas_alvo_status ON tarefas (alvo, status);

-- Usuários: caixas de e-mail atribuídas por conta (§5.2) e data de criação.
ALTER TABLE usuarios ADD COLUMN caixas_email varchar(255);
ALTER TABLE usuarios ADD COLUMN criado_em timestamp;

-- VDI: chave da solicitação, último erro e correlação com a auditoria.
ALTER TABLE instancias_vdi ADD COLUMN chave_solicitacao varchar(64);
ALTER TABLE instancias_vdi ADD COLUMN ultimo_erro varchar(500);
ALTER TABLE instancias_vdi ADD COLUMN atualizada_em timestamp;
ALTER TABLE instancias_vdi ADD COLUMN correlation_id varchar(255);
CREATE UNIQUE INDEX IF NOT EXISTS ux_vdi_chave ON instancias_vdi (chave_solicitacao);

-- Consultas da auditoria (filtros por usuário e período, retenção).
CREATE INDEX IF NOT EXISTS ix_auditoria_instante ON auditoria (instante);
CREATE INDEX IF NOT EXISTS ix_auditoria_usuario ON auditoria (usuario);
CREATE INDEX IF NOT EXISTS ix_auditoria_correlacao ON auditoria (correlation_id);
