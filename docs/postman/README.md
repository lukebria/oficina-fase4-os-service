# Postman do OS Service

| Arquivo | Conteúdo |
|---|---|
| [`oficina-fase4-os-service.postman_collection.json`](oficina-fase4-os-service.postman_collection.json) | Todas as rotas (`/os/...`), agrupadas por recurso |
| `os-service-local.postman_environment.json` | `baseUrl = http://localhost:3000/os` |
| `os-service-homolog.postman_environment.json` | `baseUrl` = Load Balancer do Kong + `hostHeader = homolog.oficina-fase4.local` |
| `os-service-prod.postman_environment.json` | `baseUrl` = Load Balancer do Kong |

## Uso
1. Importe a collection e o ambiente. Em homolog e prod, troque `<hostname-do-lb-do-kong>` pelo hostname do Kong
   (output `kong_proxy_hostname` do infra-k8s, ou o que o job `deploy` do CD mostra no log).
2. Rode **Auth → Login**: o token fica em `{{token}}` e vale para a collection inteira.
3. Fluxo da saga: **Ordens de serviço → Abrir OS** (grava `{{osId}}` e `{{osCode}}`) e depois **Saga → Estado e
   linha do tempo**. As etapas seguintes chegam por mensagem do Billing e do Execution.
4. Rotas especiais: **Público** usa `{{customerToken}}` (JWT de cliente emitido pela Lambda) e **Interno** usa
   `{{internalApiKey}}`.

Em homolog, um script da collection envia `Host: {{hostHeader}}` em todas as requisições, porque homolog e prod
dividem o mesmo Kong (ADR-006).
