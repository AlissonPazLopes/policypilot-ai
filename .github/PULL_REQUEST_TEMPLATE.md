## 📝 Resumo

Descreva de forma clara e objetiva o que foi implementado neste Pull Request.

- **Issue relacionada:** Closes #
- **Entrega do Roadmap:** `#` (conforme `docs/ROADMAP.md`)

---

## 🏷️ Tipo de Mudança

- [ ] `feat` (nova funcionalidade)
- [ ] `fix` (correção de bug)
- [ ] `chore` / `ci` (infraestrutura, build, dependências)
- [ ] `test` (testes unitários, integração ou E2E)
- [ ] `docs` (documentação, ADRs, README)
- [ ] `refactor` (refatoração sem alterar comportamento)

---

## 🧪 Como Testar

Liste os comandos executados localmente e os passos para validar a entrega:

```bash
# Exemplo Backend:
mvn test

# Exemplo Frontend:
npm run build
```

---

## ✅ Checklist antes do Merge

- [ ] Build e testes automatizados passam **100% offline** (sem depender de `GEMINI_API_KEY` real).
- [ ] Check do GitHub Actions CI está verde (`✓`).
- [ ] `docs/STATUS.md` foi atualizado com esta entrega.
- [ ] `docs/API_CONTRACT.md` foi atualizado (se houve mudança de endpoints, DTOs ou MCP tools).
- [ ] Nenhum segredo (`.env`, API keys, tokens) foi incluído no commit.
