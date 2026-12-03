# ADR 0003: IAM Corporativo com Keycloak 26 (OIDC) e Exposição Nativa via MCP Server

- **Status:** Aceito
- **Data:** 2026-12-03

## Contexto
Sistemas corporativos reais raramente gerenciam senhas e emissão manual de tokens dentro de cada API de domínio; além disso, o ecossistema moderno de IA adota o **Model Context Protocol (MCP)** para permitir que IDEs e assistentes consumam ferramentas empresariais com padrão aberto.

## Decisão
1. Delegar autenticação e gestão de usuários/roles para o **Keycloak 26** (OAuth2 / OpenID Connect) usando **Authorization Code + PKCE** no React (`keycloak-js`) e **OAuth2 Resource Server** no Spring Boot 4, com *realm* exportado e auto-importado no Docker Compose.
2. Expor as capacidades de busca em políticas e gestão de chamados também como um **MCP Server** nativo via `spring-ai-starter-mcp-server-webmvc` (`/mcp`).

## Alternativas Consideradas
- **JWT manual (`jjwt`) + tabela de usuários local:** padrão já amplamente demonstrado em outros projetos do portfólio e menos aderente a arquiteturas *enterprise* com SSO/OIDC.
- **Apenas REST sem MCP:** perderia o diferencial técnico mais recente do Spring AI 2.x para integração direta com clientes agênticos.

## Consequências
- **Positivas:**
  - Demonstra domínio de OAuth2/OIDC real (JWKS, PKCE, mapeamento de roles `realm_access`) e protocolo MCP em produção.
  - Permite testar todo o fluxo sem cadastro manual graças ao `policypilot-realm.json` pré-configurado.
- **Negativas / Trade-offs:**
  - O Keycloak consome memória adicional no Docker Compose local e exige cuidado na configuração de URLs (`issuer-uri`) entre rede Docker e `localhost`.
