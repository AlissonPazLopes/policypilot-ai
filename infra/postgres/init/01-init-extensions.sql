-- Inicialização do container PostgreSQL 16 (executada apenas na criação do volume):
-- 1. Habilita a extensão pgvector no banco principal (também garantida na V1 do Flyway).
-- 2. Cria o schema isolado `keycloak` para persistência do IAM sem colidir com o Flyway (`public`).
CREATE EXTENSION IF NOT EXISTS vector;
CREATE SCHEMA IF NOT EXISTS keycloak;
