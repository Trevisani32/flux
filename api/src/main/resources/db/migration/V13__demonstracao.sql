-- Fatia 08a: demonstração com usuário temporário (ADR 0026).
-- demo_expira_em nulo é o usuário comum. Preenchido, o usuário é uma demonstração: a sessão não passa dessa hora, e a
-- limpeza a cada 15 minutos apaga o usuário, com tudo dele em cascata, depois dela. O usuário demo tem sempre um e-mail
-- do domínio reservado .invalid (RFC 6761), que nunca recebe nada.
ALTER TABLE usuarios
    ADD COLUMN demo_expira_em TIMESTAMPTZ,
    ADD CONSTRAINT ck_usuarios_demo CHECK (demo_expira_em IS NULL
        OR (email LIKE 'demo-%@demo.invalid' AND demo_expira_em > criado_em));

-- A contagem das demonstrações ativas (o teto) e a limpeza das vencidas leem só as demonstrações.
CREATE INDEX ix_usuarios_demo ON usuarios (demo_expira_em) WHERE demo_expira_em IS NOT NULL;
