# mercatus-customer-service

Microserviço dono dos dados de cliente da plataforma Mercatus: quem compra e para onde entregar. Mantém o cliente (e-mail único, status) e seus endereços, expondo a fonte de verdade por uma API REST versionada. O Order consulta esses dados ao criar o pedido.

## Funcionalidades

- `Customer` com nome, e-mail (único, sem diferenciar maiúsculas), telefone e status `ACTIVE ⇄ INACTIVE`.
- Cada cadastro é ligado a um login do Keycloak (`identitySubject`, o `sub` do token); um cliente só alcança o próprio cadastro e os próprios endereços.
- `Address` estruturado (CEP, logradouro, número, complemento, bairro, cidade, UF, país `BR` fixo na v1), com no máximo um endereço padrão por cliente.
- Listagem com filtros (status, texto em nome/e-mail), paginação e ordenação.
- Optimistic locking (`@Version`) com conflito de versão → `409`.
- Erros em Problem Details (`400`/`401`/`403`/`404`/`409`/`422`/`503`), DTOs JSON, OpenAPI local, correlation id e e-mail mascarado nos logs.

## Stack

- Java 25, Spring Boot 4.1 (MVC), via `mercatus-parent:1.0.0`
- PostgreSQL + Flyway (`ddl-auto: validate`, schema é a fonte da verdade)
- Spring Security (OAuth2 Resource Server, JWT)
- springdoc-openapi
- Testcontainers, JUnit Jupiter 6, ArchUnit

## Estrutura

Arquitetura Hexagonal (Ports & Adapters), verificada por ArchUnit:

```
src/main/java/com/mercatus/customer/
├── domain/           # núcleo livre de frameworks: Customer (raiz), Address, Email, Status
├── application/      # casos de uso + portas (port/in, port/out)
├── infrastructure/   # adapters de saída: persistence (JPA)
└── web/              # adapters de entrada: controllers, DTOs, Problem Details, config
```

`web` depende das portas de entrada; os casos de uso orquestram o domínio e dependem da porta de saída `CustomerRepository`, implementada em `infrastructure`. O domínio não conhece nenhuma borda. ArchUnit garante: domínio sem dependência de outras camadas nem de frameworks; `application` só depende de `domain`; `@Entity` só em `infrastructure`; `@RestController` só em `web`.

## Configuração

Pré-requisitos: JDK 25, Maven 3.9+, PostgreSQL 17 para executar a aplicação e Docker acessível para os testes de integração. O parent `com.mercatus:mercatus-parent:1.0.0` deve estar instalado localmente ou acessível no GitHub Packages. Confira `mvn -version`: o Java usado pelo Maven deve ser 25; ajuste `JAVA_HOME` se necessário.

| Variável | Descrição | Padrão |
|---|---|---|
| `CUSTOMER_DB_URL` | URL JDBC do banco | `jdbc:postgresql://localhost:5432/customer` |
| `CUSTOMER_DB_USER` | Usuário do banco | `mercatus` |
| `CUSTOMER_DB_PASSWORD` | Senha do banco | `mercatus` |
| `SERVER_PORT` | Porta HTTP, sem sobrescrita por argumento | `8080` |
| `MERCATUS_ISSUER_URI` | Issuer dos tokens JWT (realm do Keycloak) | `http://localhost:8180/realms/mercatus` |
| `MERCATUS_AUDIENCE` | Valor que o claim `aud` do token precisa conter | `customer-service` |
| `MERCATUS_ADMIN_URL` | Admin API do realm, usada para bloquear e liberar o login | `http://localhost:8180/admin/realms/mercatus` |
| `CUSTOMER_CLIENT_ID` / `CUSTOMER_CLIENT_SECRET` | Credenciais do cliente `customer-service` (client credentials) no Keycloak | `customer-service` / vazio |
| `IDENTITY_RELAY_INTERVAL_MS` | Intervalo do envio dos pedidos de bloqueio/liberação ao Keycloak | `5000` |
| `MAVEN_USERNAME` | Usuário do GitHub Packages | — |
| `MAVEN_PASSWORD` | Token do GitHub Packages | — |

### Rodar localmente

Na estrutura guarda-chuva, execute a partir deste repositório. Para instalar o parent localmente:

```bash
mvn -f ../mercatus-parent/pom.xml install
```

Para obter o parent remoto, configure `MAVEN_USERNAME` e `MAVEN_PASSWORD` e acrescente `-s .mvn/settings.xml` aos comandos Maven deste serviço. Esse settings não é carregado automaticamente. Mais detalhes no [README do parent](../mercatus-parent/README.md).

Com os padrões de conexão do Platform:

```bash
docker compose -f ../mercatus-platform/compose/docker-compose.yml --profile core --profile security up -d
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8082
```

O perfil `security` sobe o Keycloak, que emite os tokens aceitos pelo serviço. O initdb cria `customer` somente em volume novo; para volumes existentes ou configuração personalizada, consulte o [README do Platform](../mercatus-platform/README.md). O Flyway aplica `V1__customer.sql` no start e o Hibernate valida o schema.

O exemplo usa a porta `8082` para permitir executar outros serviços ao mesmo tempo. Sem o argumento, o padrão é `8080`.

- Swagger UI: http://localhost:8082/api/v1/swagger-ui/index.html
- OpenAPI JSON: http://localhost:8082/api/v1/v3/api-docs
- Health: http://localhost:8082/api/v1/actuator/health
- Ping: http://localhost:8082/api/v1/ping

O perfil opcional `local` desativa logs JSON. Para usá-lo, acrescente `-Dspring-boot.run.profiles=local` ao comando Maven. Por padrão, os logs usam ECS e o filtro recebe ou gera `X-Correlation-Id`, devolvendo-o na resposta.

## Endpoints (prefixo `/api/v1`)

- `POST /customers`, `GET /customers/me`, `GET /customers/{id}`, `GET /customers`, `PUT /customers/{id}`
- `POST /customers/{id}:activate`, `POST /customers/{id}:deactivate`
- `POST /customers/{id}/addresses`, `GET /customers/{id}/addresses`
- `PUT|DELETE /customers/{id}/addresses/{addressId}`, `PUT /customers/{id}/addresses/{addressId}/default`

Listagens de clientes aceitam `status`, `search` (nome/e-mail), `page=0`, `size=20` e `sort=name,asc` por padrão. A resposta paginada contém `content`, `page`, `size` e `totalElements`. Endereços são retornados como lista, sem paginação.

Exemplo de cadastro, com o token do próprio cliente:

```bash
curl -X POST http://localhost:8082/api/v1/customers \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"name":"Cliente Exemplo","phone":"11999999999"}'

curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/v1/customers/me
```

O cadastro é criado para o login do token: o `sub` vira `identitySubject` e o
e-mail vem do claim `email` do token (o Keycloak é o dono do e-mail de login).
O corpo traz só `name` e `phone`; um campo `email` enviado é ignorado. Token sem
claim `email` → `422`; um segundo cadastro para o mesmo login → `409`.
`PUT /customers/{id}` recebe `name`, `phone` e `version`, e renova o e-mail a
partir do token de quem altera. `GET /customers/me` devolve o cadastro do login
do token (`404` se ainda não existe) e renova a cópia do e-mail quando o token
traz outro (o cliente trocou o e-mail de login no Keycloak); sem mudança, nada é
gravado.

Para adicionar endereço, envie `zipCode`, `street`, `number`, `district`, `city`, `state`, `complement` opcional e `asDefault` para indicar o padrão. O país é definido como `BR` pelo domínio. Os contratos completos ficam no OpenAPI gerado pela aplicação.

## Segurança

Toda rota exige `Authorization: Bearer <token>`, exceto `GET /ping`,
`/actuator/health`, `/actuator/info` e o OpenAPI (`/v3/api-docs`, `/swagger-ui`).
O token é um JWT do realm `mercatus` do Keycloak: o serviço confere assinatura
(chaves públicas do realm, obtidas em `<issuer>/protocol/openid-connect/certs` e
mantidas em cache), issuer, validade e audience (o claim `aud` precisa conter
`customer-service`; um token emitido só para outro serviço recebe `401`), e lê os
papéis de `realm_access.roles`.

| Método e rota | Papéis |
|---|---|
| `POST /customers` | `CUSTOMER` |
| `GET /customers` | `OPERATOR` |
| `GET /customers/me` | `CUSTOMER` |
| `GET /customers/{id}` | `CUSTOMER`, `OPERATOR`, `SERVICE` |
| `PUT /customers/{id}` | `CUSTOMER` |
| `POST /customers/{id}:activate`, `:deactivate` | `ADMIN` |
| `GET /customers/{id}/addresses` | `CUSTOMER`, `OPERATOR` |
| `POST`/`PUT`/`DELETE` em endereços, `PUT .../default` | `CUSTOMER` |

`ADMIN` é composto no realm e inclui `OPERATOR`; `SERVICE` é o papel da conta de
serviço do Order. Qualquer outra rota é negada. Sem token ou com token inválido,
expirado, de outro issuer ou emitido para outro serviço, a resposta é `401` com `WWW-Authenticate: Bearer`;
papel sem permissão recebe `403`; se o token não puder ser verificado porque as
chaves do Keycloak estão inacessíveis, `503`. Todas em Problem Details e com
`X-Correlation-Id`. O serviço inicia mesmo com o Keycloak fora do ar.

Além do papel, vale a regra de dono: um token só com `CUSTOMER` alcança apenas o
cadastro ligado ao seu `sub` e os endereços dele. Cadastro de outro cliente, ou
cadastro antigo sem `identitySubject`, responde `404`, como se não existisse
(um `403` confirmaria que o id existe). Tokens com `OPERATOR` (o `ADMIN` inclui)
ou `SERVICE` não passam por essa checagem nas rotas que a matriz lhes permite.

### Desativação bloqueia o login

Desativar um cliente (`:deactivate`) também bloqueia o login dele no Keycloak, e
reativar (`:activate`) libera. O Customer não chama o Keycloak dentro da
requisição: grava um pedido (`DISABLE_LOGIN`/`ENABLE_LOGIN`) na tabela
`identity_command`, na mesma transação da mudança de status (padrão *transactional
outbox*). Um job envia os pedidos pendentes à Admin API do Keycloak, em ordem de
criação, com o token do cliente `customer-service`, que só tem o papel
`manage-users`. Se o Keycloak estiver fora, a desativação responde normalmente e
o pedido é reenviado até ser aplicado; pedidos seguintes do mesmo login esperam o
anterior. Login inexistente no Keycloak (`404`) descarta o pedido. O job assume
uma instância do Customer.

Ao bloquear, o pedido também encerra as sessões do usuário no Keycloak: o
refresh token deixa de funcionar na hora e um novo login é recusado ("Account
disabled"). O access token já emitido continua válido até vencer (no máximo 5
minutos, a validade do token no realm); o Order já recusa pedidos de cliente
`INACTIVE`.

Para obter um token de cliente no Keycloak local:

```bash
TOKEN=$(curl -s http://localhost:8180/realms/mercatus/protocol/openid-connect/token \
  -d grant_type=password -d client_id=mercatus-dev-tools -d username=customer1 -d password=customer1 \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)["access_token"])')
```

Os usuários de teste e os clientes do realm estão no [README do Platform](../mercatus-platform/README.md).

## Modelagem e regras

- `Customer` é a raiz de agregado e contém seus `Address`; a regra de "no máximo um endereço padrão" é mantida pelo agregado.
- A unicidade de e-mail entre clientes é invariante entre agregados, garantida no banco (índice único em `LOWER(email)`) — não no agregado, que só conhece a si mesmo. E-mail duplicado, inclusive ignorando maiúsculas, retorna `409`.
- O endereço padrão único no banco usa `EXCLUDE (customer_id WITH =) WHERE (is_default) DEFERRABLE INITIALLY DEFERRED`: a verificação acontece no commit, permitindo trocar o padrão (desmarcar o antigo e marcar o novo) no mesmo flush.
- País fixo `BR`; UF normalizada para maiúsculas e validada com dois caracteres.
- `PUT /customers/{id}` recebe `version` do cliente e retorna `409` se divergir da versão atual. Ações de status e operações de endereço não recebem `version` no corpo; continuam sujeitas ao controle de concorrência da persistência do agregado.

## Testes

```bash
mvn test     # unitários (surefire): domínio + ArchUnit
mvn verify   # unitários + integração (failsafe, Testcontainers)
```

Cobrem: validação/normalização de e-mail, endereço padrão único, transições de status, mascaramento de e-mail; e, via Testcontainers, e-mail duplicado case-insensitive → 409, troca de endereço padrão, ativar/desativar, conflito de versão → 409, filtros + paginação e cliente inexistente → 404. `CustomerSecurityIT` cobre rotas públicas, ausência de token, token malformado, assinado por chave desconhecida, expirado, de outro issuer, sem audience e com a audience de outro serviço, `403` por papel, rotas sem regra e a matriz de papéis por endpoint; `CustomerIdentityProviderOutageIT`, o serviço com o Keycloak inacessível (`401` sem token, `503` com token). `LoginAccessIT` cobre o bloqueio e a liberação do login com uma Admin API simulada: envio, ordem desativar → reativar, Keycloak fora com nova tentativa e login inexistente. `CustomerOwnershipIT` cobre o cadastro ligado ao login (e-mail do token, `409` no segundo cadastro, `422` sem e-mail), `/me`, `404` para outro cliente em todas as rotas de cadastro e endereço, acesso de operador e serviço, cadastro antigo sem vínculo e a renovação do e-mail.

Os testes de integração não usam o Keycloak: `TestTokens` gera um par de chaves RSA em memória a cada execução, assina os JWTs e publica a chave pública num servidor HTTP local, no mesmo formato JWKS do Keycloak; o serviço é apontado para ele por `jwk-set-uri`, mantendo a validação de issuer e audience. Nenhuma chave é versionada.

Os testes de integração iniciam PostgreSQL 17 em containers próprios; o Compose não precisa estar iniciado. `mvn test` não substitui a validação de banco de `mvn verify`, que exige Docker acessível.

## CI

O workflow `.github/workflows/ci.yml` executa em pushes e PRs para `main`, com JDK 25 e `mvn -B -s .mvn/settings.xml verify`. O token da execução precisa ter acesso de leitura ao pacote do parent.
