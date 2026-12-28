# Bilheteria

Backend de uma plataforma de venda de ingressos com lugar marcado.

O projeto trata dos problemas que aparecem quando muita gente tenta comprar ao mesmo tempo: o mesmo lugar não pode ser vendido para duas pessoas, uma compra não pode ser cobrada duas vezes e quem pagou não pode ficar sem ingresso.

> **Status:** em desenvolvimento, na fase inicial. Veja [o que já existe](#o-que-já-existe).

## Arquitetura

São três serviços que se comunicam apenas por eventos, via RabbitMQ. Cada um tem o próprio banco de dados.

```mermaid
flowchart LR
    cliente([Cliente]) -->|HTTP| core

    subgraph core[core-service]
        direction TB
        identity[identity]
        catalog[catalog]
        reservation[reservation]
        ticketing[ticketing]
    end

    core <-->|eventos| rabbit{{RabbitMQ}}
    rabbit <-->|eventos| payment[payment-service]
    rabbit -->|eventos| notification[notification-service]

    core --- pg1[(PostgreSQL)]
    core --- redis[(Redis)]
    payment --- pg2[(PostgreSQL)]
    notification --- pg3[(PostgreSQL)]
```

| Serviço | Responsabilidade |
|---|---|
| `core-service` | Única API pública. Usuários e autenticação, catálogo de eventos e lugares, reservas e emissão de ingressos. |
| `payment-service` | Faz a cobrança e o estorno de uma reserva junto a um gateway de pagamento simulado e publica o resultado. |
| `notification-service` | Envia os e-mails ao comprador a partir dos eventos dos outros serviços. |

Dentro de cada serviço o código segue Clean Architecture, com o domínio isolado de framework e de banco:

```
<módulo>/
├── domain/        entidades, value objects, regras e interfaces (gateways)
├── application/   casos de uso e DTOs
└── infra/         controllers, repositórios JPA, mensageria, configuração
```

As decisões e os motivos de cada uma estão em [docs/02-arquitetura.md](docs/02-arquitetura.md).

## Stack

- Java 21 e Spring Boot 4
- PostgreSQL 17 com Liquibase
- RabbitMQ 4
- Redis 7
- Gradle
- JUnit 5, AssertJ e Testcontainers
- Docker Compose para o ambiente local

## O que já existe

- Estrutura do `core-service` e ambiente local com Docker Compose (PostgreSQL, RabbitMQ e Redis)
- Migrações com Liquibase
- Domínio do módulo de usuários (`identity`), com testes unitários

Em seguida: cadastro e login com JWT, depois catálogo, reserva de lugares, pagamento e notificação.

## Organização do repositório

```
bilheteria-backend/
├── core-service/   serviço principal (projeto Gradle independente)
└── docs/           visão do projeto e arquitetura
```

Cada serviço é um projeto Gradle independente, com o próprio wrapper. Os serviços `payment-service` e `notification-service` entram nessa mesma estrutura.

## Documentação

- [Visão do projeto](docs/01-visao-do-projeto.md): o que o sistema faz e as regras de negócio, sem termos técnicos
- [Arquitetura e decisões técnicas](docs/02-arquitetura.md): stack, modelo de domínio e o motivo de cada decisão
