-- Fatia 07d: orçamento (ADR 0025).
-- Um limite de gasto por mês e por categoria de despesa; o mês é guardado como o primeiro dia dele. O gasto e o previsto
-- não ficam aqui: são calculados a cada pedido, o gasto com a regra de Relatórios e o previsto com as recorrências.
CREATE TABLE orcamentos (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id     BIGINT        NOT NULL REFERENCES usuarios (id) ON DELETE CASCADE,
    mes            DATE          NOT NULL,
    categoria_id   BIGINT        NOT NULL,
    natureza       VARCHAR(10)   NOT NULL DEFAULT 'DESPESA',
    limite         NUMERIC(19,2) NOT NULL,
    criado_em      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    atualizado_em  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_orcamentos_mes CHECK (EXTRACT(DAY FROM mes) = 1),
    CONSTRAINT ck_orcamentos_natureza CHECK (natureza = 'DESPESA'),
    CONSTRAINT ck_orcamentos_limite CHECK (limite > 0),
    -- Um limite por mês e categoria; serve também à leitura do mês e à exclusão do usuário.
    CONSTRAINT uq_orcamentos_mes_categoria UNIQUE (usuario_id, mes, categoria_id),
    -- O orçamento é uso da categoria (ADR 0012): RESTRICT. A natureza entra na chave, como nas regras (V6): o banco recusa
    -- categoria de receita e de outro usuário.
    CONSTRAINT fk_orcamentos_categoria FOREIGN KEY (categoria_id, usuario_id, natureza)
        REFERENCES categorias (id, usuario_id, natureza) ON DELETE RESTRICT
);

-- Exclusão de categoria (RESTRICT) e uso da categoria.
CREATE INDEX ix_orcamentos_categoria ON orcamentos (categoria_id);
