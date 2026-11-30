# Examples

Six standalone examples, from a 10-minute starter to a multi-tenant SaaS.
All build in the Maven reactor and default to SQLite / database queue / log mail —
**no Docker, Redis, broker or npm required**.

Build the framework from the repository root first:

```bash
mvn -DskipTests install
```

## Run

| Example | Story | Port | Command |
|---|---|---|---|
| [starter](https://github.com/MutouLee/Jaravel/tree/main/examples/starter) | 10-minute start: routing, jblade, CRUD, validation | 8000 | `SEED_ON_BOOT=true mvn -pl examples/starter spring-boot:run` |
| [blog](https://github.com/MutouLee/Jaravel/tree/main/examples/blog) | Full content site: Eloquent, components, factories, API resources | 8001 | `SEED_ON_BOOT=true mvn -pl examples/blog spring-boot:run` |
| [auth](https://github.com/MutouLee/Jaravel/tree/main/examples/auth) | Accounts and security: auth, 2FA, RBAC, policies | 8002 | `SEED_ON_BOOT=true mvn -pl examples/auth spring-boot:run` |
| [async](https://github.com/MutouLee/Jaravel/tree/main/examples/async) | Async and realtime: queues, scheduling, mail, notifications, broadcasting | 8003 | `SEED_ON_BOOT=true QUEUE_WORKER_ENABLED=true mvn -pl examples/async spring-boot:run` |
| [api](https://github.com/MutouLee/Jaravel/tree/main/examples/api) | Bookmarks JSON API: token/JWT, OpenAPI, idempotency, rate limit | 8010 | `SEED_ON_BOOT=true mvn -pl examples/api spring-boot:run` |
| [saas](https://github.com/MutouLee/Jaravel/tree/main/examples/saas) | Shared-database multi-tenant issue tracker | 8020 | `SEED_ON_BOOT=true mvn -pl examples/saas spring-boot:run` |

Override any port with `SERVER_PORT`. Each example directory has its own README
with demo data, routes and test commands.

## Demo data

| Example | Demo account / tenant |
|---|---|
| starter | 3 todos |
| blog | 3 authors, 10 posts, tags and comments |
| auth | `admin@example.com` / `member@example.com`, password `password123` |
| async | 2 customers, 3 invoices |
| api | `demo@example.com` / `password123` |
| saas | `alpha` / `beta` tenants |

## Tests

```bash
mvn -pl examples/starter test
mvn -pl examples/blog test
mvn -pl examples/auth test
mvn -pl examples/async test
mvn -pl examples/api test
mvn -pl examples/saas test
```

The default suite needs no external services. Browser and real-database tests are opt-in:

```bash
mvn -pl examples/starter -am test -Djaravel.browser.enabled=true
mvn test -Djaravel.testcontainers=true
```

See
[`examples/README.md`](https://github.com/MutouLee/Jaravel/blob/main/examples/README.md)
for the full feature matrix.
