# 🌿 Fluxo Diário no GitHub — Issues, Branches, Commits, PRs e Merges

Este guia garante **consistência real no gráfico de contribuições** do GitHub (~18 a 20 ciclos completos entre criação de repositório, issues, commits, PRs e merges) mantendo o histórico limpo e profissional para recrutadores.

---

## 1. Configuração Inicial (Apenas no Dia 0)

1. Crie o repositório vazio no GitHub (público, **sem** README/gitignore automático para evitar conflito):
   - Nome: `policypilot-ai`
   - Descrição sugerida: `🧭 Enterprise Knowledge & Helpdesk Copilot with Java 21, Spring Boot 4, Spring AI (Gemini + pgvector RAG + @Tool + MCP Server), Keycloak OIDC & React`
   - Topics sugeridos: `java-21`, `spring-boot`, `spring-ai`, `gemini-api`, `pgvector`, `rag`, `mcp-server`, `keycloak`, `postgresql`, `react`, `typescript`, `docker`
2. Na pasta local `policypilot-ai/`, faça o primeiro commit da documentação base e envie para a `main`:
   ```powershell
   git add .
   git commit -m "docs: initialize PolicyPilot AI architecture, ADRs, roadmap and GitHub templates"
   git remote add origin https://github.com/AlissonPazLopes/policypilot-ai.git
   git push -u origin main
   ```

> **Dica opcional:** o GitHub CLI (`gh`) ainda não está instalado nesta máquina. Se quiser abrir issues e PRs direto pelo terminal no futuro, pode instalar com `winget install --id GitHub.cli` e rodar `gh auth login`. Pelo navegador também funciona perfeitamente!

---

## 2. Ciclo Diário para Cada Entrega (Entregas #1 a #18)

Repita estes 7 passos para cada item de [docs/ROADMAP.md](ROADMAP.md):

### Passo 1 — Abrir a Issue no GitHub
- Vá na aba **Issues → New issue** e escolha o template **Feature / Delivery Task**.
- Copie o **Título sugerido da Issue**, a **Branch semântica** e os **Critérios de Aceite** do `docs/ROADMAP.md`.
- Anote o número da issue criada (ex.: `#1`).

### Passo 2 — Criar a Branch Semântica a partir da `main` atualizada
```powershell
git checkout main
git pull origin main
git checkout -b chore/backend-bootstrap-ci
```
*(Substitua pelo nome de branch da entrega atual — nunca use prefixos como `day-01`.)*

### Passo 3 — Desenvolver usando o Chat do Contexto Certo
- Abra um novo chat usando o prompt de `docs/CHAT_PROMPTS.md` (Backend ou Frontend).
- O chat vai consultar `AGENTS.md` + `docs/STATUS.md` + `docs/ROADMAP.md`, implementar o código, rodar os testes offline e atualizar `docs/STATUS.md`.

### Passo 4 — Fazer Commits Semânticos Pequenos e Claros
Evite um único commit gigante. Quebre em commits lógicos durante a sessão:
```powershell
git add backend/pom.xml .github/workflows/ci.yml
git commit -m "chore(backend): setup Maven Spring Boot 4.2 and Spring AI 2.1 BOM with CI"

git add backend/src/ docs/STATUS.md
git commit -m "feat(common): add RFC 7807 ProblemDetail handler and offline context tests"
```

### Passo 5 — Enviar a Branch para o GitHub
```powershell
git push -u origin chore/backend-bootstrap-ci
```

### Passo 6 — Abrir o Pull Request
- No GitHub, clique em **Compare & pull request** (o `.github/PULL_REQUEST_TEMPLATE.md` será carregado automaticamente).
- Preencha **Resumo**, **Como testar**, o **Checklist** e coloque `Closes #1` (para fechar a issue automaticamente ao fazer merge).
- Aguarde o check do **GitHub Actions CI** ficar verde (`✓`).

### Passo 7 — Merge & Limpeza
- Faça o merge do PR na `main` (**Merge pull request** ou **Squash and merge** — *Merge pull request* preserva os commits individuais no histórico).
- Delete a branch remota no botão do GitHub e sincronize localmente:
```powershell
git checkout main
git pull origin main
git branch -d chore/backend-bootstrap-ci
```

---

## 3. Como Alcançar ~18 a 20+ Dias de Contribuições Naturais

- **Dia 0:** Push inicial da arquitetura, ADRs, roadmap e políticas de demo.
- **Entregas #1 a #12 (12 dias):** 1 entrega de Backend por dia (cada uma com Issue + commits + PR + Merge).
- **Entregas #13 a #16 (4 dias):** 1 entrega de Frontend por dia.
- **Entregas #17 a #18 (2 dias):** Suíte E2E/Dockerfiles e polimento final/release `v1.0.0`.
- **Extras opcionais (+1 a 2 dias):** revisão de bugs encontrados durante testes reais com sua `GEMINI_API_KEY` ou refinamentos visuais/documentação — abertos como novas issues com branch `fix/...` ou `docs/...`.
