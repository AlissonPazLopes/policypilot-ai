# 💬 Prompts Prontos para Chats por Contexto (`PolicyPilot AI`)

Use estes templates sempre que abrir um **novo chat** dedicado ao **Backend**, ao **Frontend** ou a **Code Review**. Como o contexto fica salvo no próprio repositório (`AGENTS.md`, `docs/STATUS.md`, `docs/ROADMAP.md`, `docs/API_CONTRACT.md`), o novo chat continua exatamente de onde o anterior parou.

---

## 1. Template — Chat de Backend (Entregas #1 a #12 e #17)

Copie e substitua `<NUMERO>` pelo número da entrega atual (ex.: `1`, `5`, `7`):

```text
Você vai atuar como Engenheiro Back-end Java/Spring Boot no projeto PolicyPilot AI.

Antes de escrever qualquer código, execute o protocolo obrigatório:
1. Leia `AGENTS.md`, `docs/STATUS.md`, `docs/ARCHITECTURE.md`, `docs/API_CONTRACT.md` e a Entrega #<NUMERO> em `docs/ROADMAP.md`.
2. Verifique `git status` e `git branch` para confirmar que não estamos na `main` (se ainda estivermos na `main`, crie a branch semântica indicada no ROADMAP para a Entrega #<NUMERO>).

Sua missão agora é implementar exclusivamente a Entrega #<NUMERO> seguindo todos os critérios de aceite do ROADMAP:
- Use exatamente as versões e pacotes definidos em `AGENTS.md`.
- Garanta que todos os testes rodem 100% offline (sem depender de GEMINI_API_KEY real).
- Ao finalizar, execute `mvn test` (ou `mvn verify` quando houver testes de integração), atualize `docs/STATUS.md` (e `docs/API_CONTRACT.md` se houver alteração de contrato) e me apresente um resumo dos arquivos criados e sugestões de commits semânticos.
```

---

## 2. Template — Chat de Frontend (Entregas #13 a #16)

Copie e substitua `<NUMERO>` pela entrega de frontend (`13`, `14`, `15` ou `16`):

```text
Você vai atuar como Engenheiro Front-end React + TypeScript + Vite + Tailwind no projeto PolicyPilot AI.

Antes de escrever qualquer código, execute o protocolo obrigatório:
1. Leia `AGENTS.md`, `docs/STATUS.md`, `docs/ARCHITECTURE.md`, `docs/API_CONTRACT.md` e a Entrega #<NUMERO> em `docs/ROADMAP.md`.
2. Verifique o código real já implementado no `backend/` (controllers, DTOs e configuração do Keycloak em `infra/`) para garantir 100% de aderência aos contratos.
3. Confira `git status` e `git branch` para garantir que estamos na branch semântica da Entrega #<NUMERO>.

Sua missão é implementar exclusivamente a Entrega #<NUMERO> dentro de `frontend/`:
- Respeite estritamente os DTOs e status codes de `docs/API_CONTRACT.md`.
- Ao finalizar, execute `npm run build` (e lint/testes se configurados), atualize `docs/STATUS.md` e me entregue o resumo com sugestões de commits semânticos.
```

---

## 3. Template — Chat de Revisão de PR (`Code Review`)

Use antes de fazer o merge de uma branch na `main`:

```text
Atue como Tech Lead revisando a branch atual do PolicyPilot AI antes do Pull Request.

1. Leia `AGENTS.md`, `docs/STATUS.md` e a entrega correspondente em `docs/ROADMAP.md`.
2. Rode `git diff main...HEAD` e `git status`.
3. Verifique:
   - Aderência aos critérios de aceite da entrega e ao `docs/API_CONTRACT.md`.
   - Segurança (sem chaves/segredos, isolamento de departamento derivado apenas do JWT).
   - Qualidade Java/TS (DTOs `record`, `ProblemDetail`, testes offline passando).
   - Se `docs/STATUS.md` foi atualizado corretamente.
4. Liste apenas achados reais e acionáveis, ou confirme que o PR está pronto para merge com a descrição sugerida (`Closes #N`).
```
