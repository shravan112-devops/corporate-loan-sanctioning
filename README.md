# Corporate Loan Sanctioning System

An event-driven, production-oriented **Corporate Loan Sanctioning** microservices backend built with **Java 21**, **Spring Boot**, **Spring Security (JWT)**, **Redis**, **Apache Kafka (KRaft)**, **MySQL 8**, and **Docker**.

---

## Architecture Overview

```text
Client (Postman / Frontend)
   │
   ▼
[1. auth-service :8080]               <-- Spring Security, JWT (Access + Refresh Rotation), Redis Blacklist
   │
   ▼
[2. loan-application-service :8081]   <-- Rate Limiter, Redis Lua Lock, Bloom Filter, Cache-Aside, Outbox/Kafka
   │
   │  Topic: loan-applied-topic (3 Partitions, key = loanId)
   ▼
[3. credit-check-service :8082]       <-- Credit Score (>=700) & Revenue Eligibility Rules + Retry/DLT
   │
   │  Topic: credit-checked-topic (3 Partitions, key = loanId)
   ▼
[4. loan-sanction-service :8083]      <-- Interest Slabs, EMI Calculation, Fencing Tokens, Cache Eviction, Retry/DLT
   │
   │  Topic: loan-sanctioned-topic (3 Partitions, key = loanId)
   ▼
[5. notification-audit-service :8084] <-- Manual Offset Ack + Idempotent MySQL Compliance Audit Trail
```

---

## Microservices

| Service | Port | Responsibility |
| :--- | :--- | :--- |
| **`auth-service`** | `8080` | User registration, login, BCrypt hashing, JWT Access/Refresh tokens, Refresh Token Rotation, Redis JWT Logout Blacklist |
| **`loan-application-service`** | `8081` | Loan submission & status APIs, Redis Distributed Lock + Lua unlock, Dual Rate Limiter (User + IP), Bloom Filter, Cache-Aside + Stampede Mutex, Kafka Producer / Outbox |
| **`credit-check-service`** | `8082` | Evaluates corporate credit score and annual revenue eligibility via Kafka consumer group (`concurrency = 3`) |
| **`loan-sanction-service`** | `8083` | Computes slab interest rates & monthly EMI, updates MySQL, evicts stale Redis cache, handles retries & Dead Letter Topic (DLT) |
| **`notification-audit-service`** | `8084` | Persists immutable compliance audit logs in MySQL using Manual Offset Ack and DB unique constraint idempotency |

---

## Key Engineering Highlights

### Spring Security & JWT (`auth-service`)
- **Stateless `SecurityFilterChain`** with custom `OncePerRequestFilter` (`JwtAuthenticationFilter`)
- **Dual JWT Tokens** (`type = ACCESS` vs `type = REFRESH` claim separation) with `BCryptPasswordEncoder`
- **Refresh Token Rotation** backed by MySQL (`refresh_tokens` table with `revoked` flag)
- **Distributed Logout Blacklist** in Redis using dynamic remaining token TTL

### Redis Production Patterns
- **Distributed Lock + Atomic Lua Unlock:** `SET NX` + TTL with `DefaultRedisScript` to prevent concurrent duplicate loan applications
- **Dual Fixed-Window Rate Limiter:** Atomic Lua `INCR` + `EXPIRE` per user (`3 req / 60s`) and per IP (`10 req / 60s`, `X-Forwarded-For` aware) returning `429 Too Many Requests`
- **Cache-Aside + Cache Eviction:** `10`-min TTL with random jitter; automatic cache eviction upon loan sanction/rejection
- **Cache Penetration & Stampede Defense:** In-memory `BitSet` Bloom Filter, negative (`NOT_FOUND`) caching, and Mutex singleflight rebuild lock

### Apache Kafka Reliability Patterns
- **Partition Key Ordering:** All events keyed by `loanId` across `3`-partition topics
- **Poison Pill & Fault Tolerance:** `ErrorHandlingDeserializer`, non-blocking `@RetryableTopic` with exponential backoff, and `@DltHandler`
- **Idempotent Consumption:** `enable-auto-commit: false`, `AckMode.MANUAL_IMMEDIATE`, and MySQL unique constraint `(loan_id, decision)`
- **Transactional Outbox (Split-Brain Prevention):** Atomic DB write + scheduled relay publisher

---

## Infrastructure Setup (3 Separate Docker Containers)

Dockerfiles for MySQL, Redis, and Kafka (KRaft) are located under `./docker/`:
- `docker/mysql/Dockerfile` (`mysql-loan-db`, port `3306`)
- `docker/redis/Dockerfile` (`redis-loan-cache`, port `6379`)
- `docker/kafka/Dockerfile` (`kafka-loan-broker`, port `9092`)

### Start Infrastructure via Docker Compose
```bash
docker compose up -d --build
```

---

## API Endpoints

| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/register` | Public | Register a new user (`ROLE_CORPORATE` / `ROLE_ADMIN`) |
| `POST` | `/api/auth/login` | Public | Authenticate and receive Access + Refresh JWT tokens |
| `POST` | `/api/auth/refresh` | Public | Rotate refresh token and issue a new token pair |
| `POST` | `/api/auth/logout` | Bearer JWT | Revoke refresh token and blacklist access token in Redis |
| `POST` | `/api/loans/apply` | Bearer JWT | Submit a corporate loan application (`202 Accepted`) |
| `GET` | `/api/loans/{loanId}` | Bearer JWT | Fetch loan status and EMI details (`MYSQL_DB` / `REDIS_CACHE`) |

---

## Tech Stack
- **Language & Framework:** Java 21, Spring Boot, Spring Security, Spring Data JPA, Spring Data Redis, Spring for Apache Kafka
- **Databases & Messaging:** MySQL 8, Redis 7, Apache Kafka 3.9 (KRaft)
- **Tools:** Maven, Docker, Docker Compose, Lombok, Postman