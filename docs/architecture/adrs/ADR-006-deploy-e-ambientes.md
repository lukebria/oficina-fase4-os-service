# ADR-006 — Deploy contínuo e dois ambientes no mesmo Kong

| | |
|---|---|
| **Status** | Aceito (plano 04, passo 6) |
| **Data** | 2026-12-12 |

## Contexto

O enunciado pede pipeline independente por serviço, com deploy automatizado no Kubernetes. Os 3 serviços dividem um
cluster EKS (namespaces `homolog` e `prod`) e um Kong com Load Balancer. Na Fase 3, os dois ambientes usavam o mesmo
host no Kong e colidiam, então só um subia por vez. O Learner Lab tem crédito limitado.

## Decisão

- **CD depois do CI verde**: o `cd.yml` dispara por `workflow_run` quando o CI conclui com sucesso num push em
  `homolog` ou `master` (ou por disparo manual). Só roda com a variable `DEPLOY_ENABLED=true`, que é a chave para não
  gastar crédito sem querer.
- Sequência: `infra.yml` (Terraform) → imagem no ECR com a tag = SHA do commit → `kubectl apply` → `rollout status`
  → smoke test pelo Kong. `homolog` → namespace `homolog`; `master` → `prod`.
- **Roteamento por prefixo** (decisão 13): `/os/**` → OS Service (context path `/os`). A consulta pública do
  cliente (`/os/api/public/service-orders`) tem um Ingress próprio com o plugin JWT do Kong.
- **Ambientes por host**: `prod` responde no hostname do Load Balancer (funciona direto no navegador, no Postman, na
  Lambda e no webhook do Mercado Pago); `homolog` responde em `homolog.oficina-fase4.local`, com o cabeçalho `Host`.
- O que muda a cada recriação da infra (hostname do Kong, endpoint e credenciais do RDS) é descoberto na hora do
  deploy, sem variables gravadas. O Secret do Kubernetes é criado com `kubectl create`, e nenhum valor vai para
  arquivo.

## Alternativas consideradas

- **Deploy no push, em paralelo ao CI** (como na Fase 3): mais rápido, mas pode subir código que falhou nos testes.
- **Prefixo de caminho para homolog** (`/homolog/os/**`): dispensa o cabeçalho, mas complica o Ingress e as URLs do
  Swagger.
- **Um ambiente por vez** (Fase 3): mais simples, mas não deixa comparar homolog e prod.

## Consequências

- O `workflow_run` só funciona com o `cd.yml` na branch padrão (`master`).
- Testar homolog exige o cabeçalho `Host` (a collection Postman tem a variável `hostHeader`).
