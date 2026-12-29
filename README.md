## Sobre

O Licita Chatbot é um assistente especializado que auxilia e otimiza o fluxo de trabalho de licitantes em contratações públicas.

## Funcionalidades

- **Analisa editais e termos de referências**: lista requisitos de participação e habilitação, profissionais exigidos, cláusulas de custo e risco (multas, garantia, pagamento, reajuste), inconsistências entre os documentos e prazos de impugnação/esclarecimento.
- **Confere a empresa contra o certame**: compara requisito por requisito com o perfil cadastrado (certidões, atestados, finanças, CNAEs) e aponta onde a empresa atende e onde não atende.
- **Suporte a planilhas de custos**: calcula lucro/prejuízo para um lance, encontra o lance para o lucro desejado e recalcula preço e lances ao mudar o tamanho da equipe.
- **Consultas ao PNCP**: acha o órgão e o certame pelo número, processo ou objeto e traz vencedores, itens e preços já publicados.
- **Busca na legislação** (leis, decretos e instruções normativas, vigentes e revogadas) e em certames parecidos já registrados na base.
- **Reúne o material de uma petição** — impugnação do edital ou pedido de esclarecimento — com os dados do certame e da empresa.

## Harness

```mermaid
%%{init: {"flowchart": {"rankSpacing": 30}}}%%
flowchart LR
  subgraph H[Harness]
    G[Guardrail] -->|liberada| A[Assistente]
    G --->|bloqueada| R[Recusa]
    A --> S[Subagente PNCP<br/>4 ferramentas]
    A --> E[Edital e TR<br/>5 ferramentas]
    A --> C[Custos e lances<br/>4 ferramentas]
    A --> P[Empresa e petição<br/>3 ferramentas]
    A --> L[Leis e similares<br/>3 ferramentas]
  end
  S --> API[API do PNCP]
  S --> DB[(PostgreSQL)]
  E --> DB
  C --> DB
  P --> DB
  L --> DB
  U[Usuário Input] --> G
```

## Pré-requisitos

- **Docker e Docker Compose** (para subir banco, Ollama e API). O `docker-compose.yaml` reserva GPU NVIDIA para o Ollama — sem GPU, ajuste o serviço `ollama`.
- Para rodar sem Docker: **JDK 21**, **Node.js LTS atual** e um **PostgreSQL com pgvector** acessível.

## Configuração

```bash
cp .env.example .env   # no Windows: copy .env.example .env
```

Cada chamada de IA tem provedor e modelo próprios no `.env` (lista completa em `.env.example`):

- **Modelos locais (Ollama)** — recebem dados da empresa ou texto digitado pelo usuário: conduzir o chat, comparar requisitos, achar editais similares, expandir a busca, extrair referências, gerar o título da conversa, identificar o arquivo enviado e ler o prazo de impugnação.
- **Modelos em nuvem** — recebem só dados públicos (edital, TR e dados do PNCP): leitura integral dos arquivos (requisitos, cláusulas e inconsistências), avaliação de cláusulas e o subagente do PNCP. Provedores possíveis: OpenRouter, Gemini, OpenAI, Anthropic e Groq — só é preciso a chave do provedor escolhido em cada chamada.
- **Langfuse** (`LANGFUSE_*`): tracing das conversas via OpenTelemetry. O compose ativa o perfil `langfuse`, então preencha as chaves no `.env` (com dados reais, use um Langfuse hospedado por nós).

Os modelos do Ollama são baixados automaticamente quando faltam (`pull-model-strategy=when_missing`). As tabelas são criadas pelas migrations Flyway (`apps/api/src/main/resources/db/migration/`).

## Como rodar

### Com Docker (API + banco + Ollama)

```bash
docker compose -f docker/docker-compose.yaml up --build
```

- API: `http://localhost:8080`
- PostgreSQL: `localhost:5433` (banco `licita-db`)
- Ollama: `http://localhost:11434`

O front não está no compose; suba-o separadamente (abaixo) e ele fala com a API pela variável `VITE_API_URL` (padrão `http://localhost:8080`).

### Desenvolvimento local

```bash
# banco e Ollama pelo Docker
docker compose -f docker/docker-compose.yaml up -d db ollama

# API (em apps/api) — aponte para o banco no host:
# SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/licita-db
# SPRING_DATASOURCE_USERNAME=root  /  SPRING_DATASOURCE_PASSWORD=root
./mvnw spring-boot:run

# front (em outra aba, em apps/front)
npm install
npm run dev
```

## Testes e avaliações

```bash
# backend (Testcontainers sobe um PostgreSQL para os testes)
./mvnw test

# front
npm run lint
npm run build
```

As avaliações (`apps/api/src/test/java/com/chatbot/licita/evals/`) rodam contra conjuntos com arquivos reais e fictícios de editais e planilhas (`src/test/resources/evals/`), com matriz `smoke`/`prod` e relatório em `target/evals/`:

```bash
docker compose -f docker/docker-compose.evals.yaml up -d   # Ollama de avaliação na porta 11435
./mvnw test -Dtest=RagEval -Deval.matrix=evals/smoke.json
```

## Tecnologias

- **Backend:** Java 21, Spring Boot 4, Spring AI 2, PostgreSQL + pgvector (Flyway), PDFBox, Apache POI, Langfuse/OpenTelemetry
- **Front:** React 19, TypeScript, Vite 8, react-markdown
- **IA:** Ollama (local) e provedores em nuvem (OpenRouter, Gemini, OpenAI, Anthropic, Groq), embeddings `bge-m3`
