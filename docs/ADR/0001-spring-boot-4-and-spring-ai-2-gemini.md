# ADR 0001: Spring Boot 4.2 + Spring AI 2.1 com Google Gemini API (Google AI Studio)

- **Status:** Aceito
- **Data:** 2026-12-03

## Contexto
O projeto precisa integrar um LLM moderno para geração de respostas RAG, *Structured Outputs* e *Tool Calling*, além de um modelo de embeddings, mantendo custo zero em ambiente de estudo/portfólio e compatibilidade com Java 21 LTS e testes offline no CI.

## Decisão
Adotar **Spring Boot `4.2.0`** com **Spring AI `2.1.0`** utilizando os starters oficiais **`spring-ai-starter-model-google-genai`** (`gemini-2.5-flash`) e **`spring-ai-starter-model-google-genai-embedding`** (`text-embedding-004`) autenticados via API Key do **Google AI Studio** (`GEMINI_API_KEY`).

## Alternativas Consideradas
1. **Vertex AI (GCP):** exige criação de projeto GCP, billing/IAM e credenciais JSON mais pesadas para quem quer apenas clonar e testar o repositório.
2. **OpenAI API:** exige cartão/crédito pago sem tier gratuito equivalente ao Google AI Studio.
3. **Ollama apenas local:** dificulta demonstrar o projeto em máquinas sem GPU ou com pouca RAM.

## Consequências
- **Positivas:**
  - Qualquer recrutador ou avaliador gera uma chave gratuita no Google AI Studio e executa o projeto em minutos.
  - Como o código usa abstrações do Spring AI (`ChatClient`, `EmbeddingModel`), é trivial adicionar um profile `ollama` no futuro sem alterar regras de negócio.
  - Em testes automatizados e no CI, `ChatModel` e `EmbeddingModel` são substituídos por stubs determinísticos via `@TestConfiguration`, garantindo build 100% offline.
- **Negativas / Trade-offs:**
  - Sujeito aos limites de taxa (*rate limit*) do tier gratuito do Google AI Studio em cargas intensas.
