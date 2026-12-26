# licita-chatbot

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
