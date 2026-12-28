# Bilheteria — Arquitetura e Decisões Técnicas

> Complementa o `01-visao-do-projeto.md`. As regras de negócio citadas aqui como **RN 5.x** se referem às seções daquele documento.

## 1. Objetivo técnico

Construir um backend que demonstre, com evidências, domínio de:

- microsserviços com comunicação assíncrona e arquitetura orientada a eventos;
- Clean Architecture e DDD em um domínio com invariantes reais;
- concorrência e consistência (zero overselling);
- mensageria confiável com RabbitMQ (outbox, idempotência, retry, DLQ, saga);
- Redis além de cache (hold com TTL, rate limit, fila de espera);
- testes automatizados em todos os níveis, incluindo contrato entre serviços;
- práticas de engenharia: CI por serviço, ADRs, observabilidade, versionamento de banco.

## 2. Stack

| Camada | Tecnologia |
|---|---|
| Linguagem | Java 21 |
| Framework | Spring Boot 4.2.x: Web MVC, Data JPA, AMQP, Data Redis, Validation, Actuator |
| Build | Gradle com Groovy DSL, um projeto Gradle por serviço |
| Banco | PostgreSQL (um banco por serviço) + Liquibase (changelogs em YAML) |
| Mensageria | RabbitMQ |
| Cache / estado volátil | Redis |
| Autenticação | JWT emitido pelo próprio core-service, validado com Spring Security OAuth2 Resource Server |
| Testes | JUnit 5, AssertJ, Mockito, Testcontainers, ArchUnit, Awaitility, JSON Schema, k6 |
| Observabilidade | Actuator, Micrometer, Prometheus, Grafana, OpenTelemetry (tracing), logs JSON |
| Infra local | Docker Compose |
| CI | GitHub Actions (um pipeline por serviço) |
| Documentação | OpenAPI (springdoc), ADRs em Markdown, diagramas C4 |

## 3. Arquitetura

### 3.1 Visão geral

Três serviços, cada um com seu processo, seu banco, seu pipeline e sua imagem Docker. **Entre serviços a comunicação é somente por eventos no RabbitMQ.** Não há chamada HTTP síncrona entre eles.

```
                 Cliente (HTTP + JWT)
                        │
                        ▼
              ┌───────────────────┐
              │   core-service    │──── Postgres (core_db)
              │ identity          │──── Redis
              │ catalog           │
              │ reservation       │
              │ ticketing         │
              └─────────┬─────────┘
                        │ eventos
                 ┌──────▼──────┐
                 │  RabbitMQ   │
                 └──┬───────┬──┘
                    │       │
        ┌───────────▼──┐  ┌─▼────────────────────┐
        │payment-service│  │ notification-service │
        │ payment_db    │  │ notification_db      │
        └───────────────┘  └──────────────────────┘
```

### 3.2 Serviços

| Serviço | Responsabilidade | Interface | Dados |
|---|---|---|---|
| **core-service** | Usuários e login, eventos, lugares, reservas, ingressos, check-in, relatórios | API HTTP pública + eventos | `core_db`, Redis |
| **payment-service** | Cobrança e estorno junto ao gateway (simulado) | Somente eventos | `payment_db` |
| **notification-service** | Envio de e-mails | Somente eventos | `notification_db` |

### 3.3 Por que essa divisão (ADR-001)

- **Catálogo, reserva e ingressos ficam juntos** porque compartilham a consistência dos lugares. Separá-los exigiria transação distribuída justamente no ponto mais crítico do sistema (não vender o mesmo lugar duas vezes).
- **Identidade fica no core** porque é pequena e só o core expõe API. Um serviço de autenticação separado só adicionaria infraestrutura.
- **Pagamento é separado** porque depende de um terceiro lento e instável, tem ciclo de vida próprio e não pode derrubar a reserva quando falha.
- **Notificação é separada** porque é um efeito colateral: pode atrasar ou cair sem afetar a compra.
- **Sem API Gateway nesta fase:** só o core-service expõe HTTP. Registrar como evolução futura.

### 3.4 Organização do repositório (ADR-003)

Um único repositório Git (`bilheteria-backend`) com **projetos Gradle independentes**. A raiz não é um projeto Gradle: não tem `settings.gradle`, `build.gradle` nem wrapper.

```
bilheteria-backend/
  .gitignore
  README.md
  docs/                   Visão, arquitetura, ADRs, diagramas
  core-service/           Projeto Gradle completo (settings, build, wrapper, src)
  payment-service/        Idem
  notification-service/   Idem
  contracts/              Biblioteca Java com os formatos dos eventos
  infra/                  Compose do sistema completo, Grafana, k6
```

Regras:

- Cada serviço é gerado no Spring Initializr e colocado na sua pasta sem alterações de estrutura.
- Cada serviço é construído de dentro da sua pasta: `cd core-service && ./gradlew build`.
- Pacote base: `com.gustavo.bilheteria.<serviço>` (`core`, `payment`, `notification`, `contracts`).
- O `contracts` é a **única** dependência compartilhada. Cada serviço que o usa declara no seu `settings.gradle`:

```groovy
includeBuild '../contracts'
```

e no `build.gradle`:

```groovy
implementation 'com.gustavo.bilheteria:contracts'
```

- Nenhum serviço importa código de outro serviço.
- Como o serviço depende de `../contracts`, o Dockerfile de cada serviço usa a raiz do repositório como contexto de build.

Motivos da escolha: cada serviço pode ir para um repositório próprio sem mudança; Docker e CI olham só para a pasta do serviço; a montagem é mais simples que a de um build multi-módulo. O custo é não haver um comando único que construa tudo.

### 3.5 Camadas dentro de cada serviço

O core-service é dividido internamente em módulos (`identity`, `catalog`, `reservation`, `ticketing`), cada um com as três camadas. Os outros serviços têm um módulo só.

```
com.gustavo.bilheteria.core
  reservation/
    domain/
      entity/         Agregados e entidades (Java puro, sem JPA)
      valueobject/    Value objects
      enums/          Enumerações
      gateway/        Interfaces de saída (repositório, publisher, hold store)
      event/          Eventos de domínio
      exception/      Exceções de negócio
    application/
      usecase/        Casos de uso (um por classe)
      dto/            Entradas e saídas dos casos de uso
    infra/
      controller/     Controllers REST
      repository/     Entidades JPA, repositórios Spring Data e implementações dos gateways
      messaging/      Publishers e listeners RabbitMQ
      redis/          Implementações com Redis
      config/
  shared/             Money, IDs, outbox, idempotência, tratamento de erros
```

Regras (validadas por ArchUnit em cada serviço):

- `domain` não depende de nada (nem Spring, nem JPA). A entidade de domínio e a entidade JPA são classes separadas, e a conversão entre elas fica em `infra/repository`.
- A única exceção é o Lombok, que atua só na compilação. No domínio, o uso fica restrito a `@Getter` e `@EqualsAndHashCode`; `@Setter`, `@Data` e construtores gerados não são usados.
- `application` depende só de `domain`.
- `infra` depende de `application` e `domain`.
- Dentro do core, um módulo só acessa outro pelos casos de uso (`application/usecase`), nunca pelo `domain` ou `infra` do vizinho.

### 3.6 Comunicação dentro do core-service (ADR-002)

Os módulos do core se chamam **em processo e na mesma transação** quando a consistência exige. Exemplo: confirmar a reserva e emitir os ingressos acontecem juntos, então quem pagou nunca fica sem ingresso por falha de mensageria. O RabbitMQ é usado onde há fronteira de serviço.

## 4. Modelo de domínio

### 4.1 Agregados e invariantes

**User** (core / identity)
- E-mail único, senha armazenada com hash BCrypt, nome e role (`BUYER`, `ORGANIZER`, `STAFF`, `ADMIN`).
- O cadastro público cria apenas `BUYER`. As demais roles são atribuídas por um `ADMIN`.
- A conta pode ser desativada e reativada por um `ADMIN`. Usuário inativo não se autentica (RN 5.11).
- Guarda `createdAt` e `updatedAt`. O `updatedAt` é atualizado pelos métodos de negócio que alteram o usuário, não pela persistência.

**Event** (core / catalog)
- Estados: `DRAFT → PUBLISHED → ON_SALE → SALES_CLOSED → FINISHED`, e `CANCELLED` a partir de qualquer estado anterior a `FINISHED`.
- Após `ON_SALE`, data, local e lugares são imutáveis (RN 5.1).
- Contém `Sector` (nome, preço em `Money`) e `Seat` (fila, número).

**EventSeat** (core / reservation)
- Estado de venda de um lugar em um evento: `AVAILABLE`, `HELD`, `SOLD`.
- Possui `version` para lock otimista.
- Criado quando o evento entra em `ON_SALE`.

**Reservation** (core / reservation)
- Estados: `PENDING ⇄ AWAITING_PAYMENT → CONFIRMED → REFUNDED`; `PENDING → EXPIRED`; `PENDING → CANCELLED`.
- Guarda os lugares, o preço congelado de cada um, `expiresAt`, o total e os dados de contato do comprador.
- Invariantes: 1 a 6 lugares; todos do mesmo evento; só uma tentativa de pagamento em andamento por vez; só confirma se não expirada.

**Ticket** (core / ticketing)
- Estados: `VALID → USED`, `VALID → CANCELLED`.
- Código único; check-in só uma vez (RN 5.7).

**Payment** (payment-service)
- Estados: `REQUESTED → APPROVED | DECLINED`, `APPROVED → REFUNDED`.
- Um registro por tentativa (`paymentRequestId` único).

### 4.2 Value objects

`Money` (valor + moeda, nunca negativo), `Email`, `SeatNumber` (fila + número), `TicketCode`, `ReservationId`, `EventId`, `UserId`, `SalesWindow` (abertura e fechamento).

### 4.3 Eventos de integração (entre serviços)

| Evento | Publicado por | Consumido por |
|---|---|---|
| `PaymentRequested` | core | payment |
| `PaymentApproved` | payment | core |
| `PaymentDeclined` | payment | core, notification |
| `ReservationConfirmed` (com ingressos) | core | notification |
| `ReservationExpired` | core | notification |
| `ReservationCancelled` | core | notification |
| `RefundRequested` | core | payment |
| `RefundCompleted` | payment | core, notification |
| `EventCancelled` | core | notification |

Os eventos carregam os dados que o consumidor precisa (por exemplo, nome e e-mail do comprador), para que nenhum serviço precise consultar outro (event-carried state transfer).

## 5. Decisões técnicas centrais

Cada item abaixo vira um **ADR** em `docs/adr/`.

### 5.1 Autenticação e autorização (ADR-004)

Autenticação stateless com JWT emitido pela própria aplicação. Não é OAuth 2.0: não há servidor de autorização separado nem os fluxos do protocolo.

- `POST /auth/register` cria um usuário `BUYER`; `POST /auth/login` confere e-mail e senha e devolve o token. Conta desativada tem o login recusado.
- O token é assinado com a chave privada RSA do core (`NimbusJwtEncoder`) e carrega `sub` (id do usuário), `email`, `role`, `iat` e `exp`. Validade curta, de 30 minutos.
- A validação usa o Spring Security OAuth2 Resource Server apontado para a chave pública. Nenhum filtro de JWT escrito à mão.
- A role do token é convertida em autoridade do Spring (`ROLE_BUYER` etc.) para uso em `hasRole`.
- Senhas com `BCryptPasswordEncoder`.
- Par de chaves: em desenvolvimento, arquivo fora do controle de versão ou gerado na inicialização; em produção, por variável de ambiente.
- Autorização por role nos endpoints e por dono do recurso nos casos de uso (organizador só altera seus eventos; comprador só vê suas reservas).
- Payment e notification não expõem API pública: apenas health check e métricas, em rede interna.
- Fora do escopo inicial: refresh token, recuperação de senha e confirmação de e-mail.

Por que não Keycloak: seria mais um contêiner pesado para subir e configurar, sem relação com o que o projeto quer demonstrar. Como a validação segue o padrão do Resource Server, trocar por um provedor externo no futuro é mudança de configuração.

### 5.2 Hold de lugares (ADR-005, ADR-006)

Duas barreiras, com papéis diferentes:

1. **Redis (caminho rápido):** um script Lua faz `SET hold:{eventId}:{seatId} {reservationId} NX EX 600` para todos os lugares de uma vez. Se qualquer um já existir, desfaz e retorna falha (tudo ou nada, RN 5.3).
2. **Postgres (fonte da verdade):** `UPDATE event_seat SET status='HELD', reservation_id=?, version=version+1 WHERE id IN (...) AND status='AVAILABLE'`. Se o número de linhas afetadas for diferente do pedido, faz rollback e remove as chaves do Redis.

O Redis absorve a disputa sem tocar no banco; o Postgres garante a consistência mesmo se o Redis cair ou perder dados. Há ainda um índice único parcial em `ticket(event_seat_id) WHERE status <> 'CANCELLED'` como última linha de defesa.

### 5.3 Expiração da reserva

- **Principal:** ao criar a reserva, o core publica uma mensagem em uma fila de espera com TTL de 10 minutos e dead-letter para `core.reservation-expiration`. O consumidor expira a reserva somente se ela estiver `PENDING`.
- **Pagamento em andamento:** se a reserva estiver `AWAITING_PAYMENT`, a expiração é adiada até a resposta chegar (RN 5.4). O payment-service garante uma resposta em até 60 s (timeout do gateway vira `PaymentDeclined`).
- **Rede de segurança:** um job `@Scheduled` a cada minuto expira reservas vencidas, usando `FOR UPDATE SKIP LOCKED`.

Não usar keyspace notifications do Redis como mecanismo principal: não têm garantia de entrega.

### 5.4 Outbox pattern (ADR-007)

Implementado no **core-service** e no **payment-service** (os dois que publicam eventos).

- Tabela `outbox` gravada na mesma transação do agregado.
- O gateway `IntegrationEventPublisher` (domínio) é implementado na infraestrutura por uma classe que insere no outbox.
- Um relay faz polling a cada 1 s (`FOR UPDATE SKIP LOCKED`, lote de 100), publica com **publisher confirms** e marca `published_at` somente após o ack.
- Job diário remove registros publicados há mais de 7 dias.

### 5.5 Idempotência

- **HTTP (core):** header `Idempotency-Key` obrigatório em `POST /reservations` e `POST /reservations/{id}/payments`. A chave e a resposta ficam em uma tabela com constraint única (e cache no Redis por 24 h). Repetição devolve a mesma resposta.
- **Consumidores (todos os serviços):** tabela `processed_message (message_id, consumer)` com PK composta, inserida na mesma transação do processamento. Mensagem repetida é ignorada.
- **Pagamento:** `paymentRequestId` com constraint única no `payment_db`. Mesmo que `PaymentRequested` chegue duas vezes, a cobrança acontece uma vez (RN 5.4).

### 5.6 Fluxo de pagamento assíncrono (ADR-009)

1. Cliente chama `POST /reservations/{id}/payments` no core.
2. Core valida a reserva, muda para `AWAITING_PAYMENT`, grava `PaymentRequested` no outbox e responde **202 Accepted**.
3. Payment-service consome, chama o gateway e publica `PaymentApproved` ou `PaymentDeclined`.
4. Core consome o resultado e atualiza a reserva.
5. Cliente acompanha por `GET /reservations/{id}`.

### 5.7 Saga por coreografia (ADR-010)

Fluxo feliz:

```
core: PaymentRequested → payment: PaymentApproved
  → core: confirma reserva + emite ingressos (mesma transação)
  → core: ReservationConfirmed → notification: e-mail
```

Compensações:

| Situação | Ação |
|---|---|
| `PaymentDeclined` | Reserva volta a `PENDING`; cliente pode tentar de novo até expirar |
| Reserva expira | Lugares voltam a `AVAILABLE`; chaves do Redis removidas |
| `PaymentApproved` chega com reserva `EXPIRED` ou `CANCELLED` | Core publica `RefundRequested` |
| Comprador pede reembolso | Core cancela ingressos, libera lugares, publica `RefundRequested` |
| Evento cancelado | Para cada reserva `CONFIRMED`: mesmo fluxo de reembolso, em lote |

### 5.8 Topologia RabbitMQ (ADR-008)

- Exchange principal: `bilheteria.events` (topic). Routing key: `<serviço>.<evento>`, ex. `payment.approved`.
- Uma fila por serviço consumidor e por interesse, ex. `core.payment-approved`, `notification.reservation-confirmed`.
- Retry: 3 tentativas com backoff (5 s, 30 s, 2 min) usando filas de retry com TTL e dead-letter de volta para a fila original.
- Após esgotar: mensagem vai para `<fila>.dlq`. Métrica e alerta para DLQ não vazia.
- Mensagens persistentes, quorum queues, ack manual.
- Cada serviço declara apenas as filas que consome; a exchange é declarada por todos (idempotente).

### 5.9 Contratos de eventos

- Envelope padrão no projeto `contracts`: `messageId`, `type`, `version`, `occurredAt`, `correlationId`, `payload`.
- O `contracts` contém apenas records Java e schemas; nenhuma regra de negócio, nenhuma dependência de Spring.
- Um JSON Schema por evento, versionado em `contracts/schemas/`.
- Evolução somente compatível: adicionar campos opcionais. Mudança incompatível cria nova versão do evento, publicada em paralelo durante a transição.
- Consumidores ignoram campos desconhecidos.

### 5.10 Usos do Redis (core-service)

| Uso | Estrutura |
|---|---|
| Hold de lugares | String com `NX EX` + script Lua |
| Cache do mapa de lugares | Hash por evento, invalidado quando o estado dos lugares muda |
| Rate limiting | Token bucket por usuário/IP |
| Fila de espera (RN 5.8) | Sorted set (score = timestamp de chegada) + token de acesso com TTL de 5 min |
| Cache de idempotência | String com TTL de 24 h |

### 5.11 Gateway de pagamento simulado

Classe de infraestrutura do payment-service que implementa o gateway `PaymentGateway`: atraso aleatório (0,5 a 5 s) e taxa de aprovação configurável. Permite forçar cenários por valor (ex.: centavos `,99` sempre recusa; `,98` gera timeout) para testes determinísticos.

### 5.12 Entrada e erros

- Validação de formato com Bean Validation nos DTOs (`@Valid`); regras de negócio no domínio.
- Erros no padrão RFC 9457 (Problem Details), com um handler global.

## 6. Banco de dados

Um banco por serviço (na mesma instância Postgres em ambiente local, com usuários separados).

| Banco | Tabelas principais |
|---|---|
| `core_db` | `app_user`, `event`, `sector`, `seat`, `event_seat`, `reservation`, `reservation_item`, `ticket`, `outbox`, `processed_message`, `idempotency_key` |
| `payment_db` | `payment`, `refund`, `outbox`, `processed_message` |
| `notification_db` | `notification_log`, `processed_message` |

Convenções Liquibase (por serviço):

- Changelog master em `src/main/resources/db/changelog/db.changelog-master.yaml`, que carrega com `includeAll` todos os arquivos de `db/changelog/migrations/`.
- Migrações nomeadas pela data e hora de criação, `AAAA-MM-DD-HHmm-descricao.yaml`, executadas em ordem alfabética. O `id` do changeset repete o nome do arquivo.
- Mudanças descritas em YAML (`createTable`, `addColumn`); SQL embutido só onde o YAML não cobre, como índices parciais.
- Um changeset por alteração lógica; `rollback` explícito quando o Liquibase não o gera sozinho.
- Changeset aplicado nunca é editado; correções entram como novo changeset.
- `ddl-auto=validate` em todos os ambientes.
- Índices para toda FK e para as consultas do relay e dos jobs (`outbox(published_at)`, `reservation(status, expires_at)`).

## 7. API pública (core-service)

| Método | Rota | Acesso |
|---|---|---|
| POST | `/auth/register`, `/auth/login` | público |
| GET | `/users/me` | autenticado |
| PUT | `/users/{id}/role` | ADMIN |
| POST | `/users/{id}/deactivate`, `/users/{id}/activate` | ADMIN |
| POST | `/events` | ORGANIZER |
| PUT | `/events/{id}` | ORGANIZER |
| POST | `/events/{id}/publish`, `/open-sales`, `/close-sales`, `/cancel` | ORGANIZER |
| GET | `/events`, `/events/{id}` | público |
| GET | `/events/{id}/seats` | público (cacheado) |
| POST | `/events/{id}/queue` e GET `/events/{id}/queue/position` | BUYER |
| POST | `/reservations` | BUYER |
| DELETE | `/reservations/{id}` | BUYER |
| POST | `/reservations/{id}/payments` (202 Accepted) | BUYER |
| GET | `/reservations`, `/reservations/{id}` | BUYER |
| POST | `/reservations/{id}/refund` | BUYER |
| GET | `/tickets` | BUYER |
| POST | `/tickets/{code}/check-in` | STAFF |
| GET | `/events/{id}/sales-report` | ORGANIZER |

Versionamento por prefixo `/api/v1`. Paginação e ordenação padronizadas. Contrato documentado via OpenAPI.

## 8. Estratégia de testes

| Nível | O que cobre | Ferramentas |
|---|---|---|
| Unitário de domínio | Invariantes, transições de estado, value objects | JUnit, AssertJ (sem Spring) |
| Casos de uso | Orquestração com gateways falsos em memória | JUnit, fakes |
| Arquitetura | Regras de dependência entre camadas e módulos | ArchUnit |
| Integração | Repositórios, scripts Lua, listeners, outbox relay | Testcontainers (Postgres, RabbitMQ, Redis) |
| Contrato | Produtor: payload publicado é válido no schema. Consumidor: processa os exemplos do schema | JSON Schema + exemplos em `contracts` |
| API | Fluxos HTTP do core, segurança, erros | MockMvc + Testcontainers |
| Concorrência | N threads disputando o mesmo lugar: exatamente 1 vence | `ExecutorService`, `CountDownLatch` |
| Resiliência | Parar RabbitMQ, Redis ou o payment-service no meio do fluxo e verificar recuperação | Testcontainers + Awaitility |
| Ponta a ponta | Os três serviços no Docker Compose executando a compra completa | Script de smoke test no CI |
| Carga | Abertura de vendas com milhares de usuários virtuais | k6 |

Regra de uso do Testcontainers: só onde o teste depende do comportamento real de banco, broker ou Redis. Regra de negócio e caso de uso são testados sem Spring e sem Docker.

Metas: cobertura ≥ 80% em `domain` e `application` de cada serviço (JaCoCo no CI); teste de carga com **zero overselling** e resultados (p95, throughput) publicados no README.

## 9. Práticas de engenharia

- **Git:** trunk-based com branches curtas (`feat/`, `fix/`, `chore/`), PR para `main` mesmo trabalhando sozinho.
- **Commits:** Conventional Commits com escopo do serviço (`feat(core): cadastro de eventos`). Tipos: `feat`, `fix`, `refactor`, `test`, `docs`, `build`, `ci`, `chore`. Commits pequenos.
- **Revisão de diff:** todo diff é revisado antes do commit (janela Commit do IntelliJ). Nenhum commit entra sem que cada linha tenha sido lida e entendida.
- **CI (GitHub Actions):** um workflow por serviço, disparado por filtro de caminho na pasta do serviço; mudança em `contracts/` dispara todos. Etapas, executadas dentro da pasta do serviço: build, testes, ArchUnit, JaCoCo, análise estática, imagem Docker. `main` protegida.
- **ADRs:** uma decisão por arquivo, formato Contexto / Decisão / Consequências / Alternativas.
- **Observabilidade:** `/actuator/health` em todos os serviços (usado pelo Compose e pelo CI); logs JSON com `correlationId`; contexto de trace propagado nos headers das mensagens; métricas de negócio (reservas criadas, expiradas, confirmadas) e técnicas (tamanho do outbox, mensagens em DLQ, tempo entre `PaymentRequested` e resposta); dashboard Grafana versionado.
- **Configuração:** 12-factor, tudo por variável de ambiente, perfis `local` e `test`. `application.yaml` por serviço.
- **Ambiente local:** `core-service/compose.yaml` com Postgres, RabbitMQ e Redis, iniciado automaticamente pelo Spring Boot Docker Compose ao rodar o serviço. `infra/compose.yaml` sobe o sistema completo para demonstração e testes ponta a ponta.
- **README:** problema, diagrama de arquitetura, como rodar, decisões, resultados dos testes de carga.
