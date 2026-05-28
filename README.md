# WebSocket Sharding POC — v1 (no Redis)

A demo of how to spread WebSocket connections across multiple servers using
deterministic userId-based sharding. Same-server messaging works; cross-server
messaging returns an error frame by design (out of scope for this version).

A future version will add Redis pub/sub for cross-server delivery.

---

## What it shows

- A single **router** service maps each `userId` to one of three **WS servers**
  using `hash(userId) % 3`.
- The same hash is used inside every WS server to verify "do I own this user?"
  on connect, so a server independently rejects connections sent to the wrong
  shard.
- Users on the same server can message each other in real time.
- Cross-server, offline-recipient, wrong-server-connect, and malformed-JSON
  cases all return clear error responses.

```
client ──HTTP──> router (8080)            "which server for alice?"
       <─ ws://localhost:808N/ws?userId=alice
       ──WS────> ws-server N (8081 / 8082 / 8083)
                     │
                     ├─ verify hash(userId) % 3 == this.index, else close 4001
                     ├─ local delivery via in-memory SessionRegistry
                     └─ cross-server send -> error frame back to sender
```

---

## Architecture

Four Maven modules:

| Module       | Type     | Port(s)              | Role                                                          |
|--------------|----------|----------------------|---------------------------------------------------------------|
| `common`     | library  | —                    | Shared `Sharding` function + JSON DTOs                        |
| `router`     | HTTP     | 8080                 | `GET /route?userId=…` returns assigned server URL             |
| `ws-server`  | WS       | 8081 / 8082 / 8083   | One module run three times with different `--server.index`    |
| `cli-client` | CLI      | —                    | Calls router, opens WS, reads stdin in `<recipient> <msg>` form |

**Sharding rule** (`Sharding.serverIndex`):
```java
Math.floorMod(userId.hashCode(), 3)
```
`String.hashCode()` is specified by the JLS, so the value is identical across
JVMs — router and every ws-server compute the same shard for a given userId
without coordinating.

---

## Prerequisites

- Java 17+ (verified with Java 21)
- Maven 3.6+

If your default `java -version` shows Java 8, set `JAVA_HOME` to a JDK 17+
install in **every** terminal before running Maven:

```bash
export JAVA_HOME=/Users/sghosh14/Library/Java/JavaVirtualMachines/openjdk-21.0.2/Contents/Home
```

---

## Build

From this folder:

```bash
mvn clean install -DskipTests
```

To run the full unit test suite (21 tests):

```bash
mvn test
```

Expected:
```
ShardingTest         — 6 tests
RouteControllerTest  — 3 tests
SessionRegistryTest  — 4 tests
WsHandlerTest        — 8 tests
BUILD SUCCESS
```

---

## Demo: run it locally

You need 6 terminal windows. In every one, first run:

```bash
cd <path-to>/websocket-sharding-poc-v1
export JAVA_HOME=/Users/sghosh14/Library/Java/JavaVirtualMachines/openjdk-21.0.2/Contents/Home
```

### Terminal 1 — router (port 8080)

```bash
mvn -pl router spring-boot:run
```

You'll see live routing logs every time a client looks up its server:
```
ROUTE userId=alice -> server1 (ws://localhost:8081/ws?userId=alice)
ROUTE userId=bob   -> server2 (ws://localhost:8082/ws?userId=bob)
```

### Terminal 2 — ws-server1 (port 8081, shard 0)

```bash
mvn -pl ws-server spring-boot:run \
  -Dspring-boot.run.arguments="--server.port=8081 --wsdemo.server.id=server1 --wsdemo.server.index=0"
```

### Terminal 3 — ws-server2 (port 8082, shard 1)

```bash
mvn -pl ws-server spring-boot:run \
  -Dspring-boot.run.arguments="--server.port=8082 --wsdemo.server.id=server2 --wsdemo.server.index=1"
```

### Terminal 4 — ws-server3 (port 8083, shard 2)

```bash
mvn -pl ws-server spring-boot:run \
  -Dspring-boot.run.arguments="--server.port=8083 --wsdemo.server.id=server3 --wsdemo.server.index=2"
```

Wait until each prints `Started WsServerApplication in X.X seconds`.

### Terminal 5 — first client

```bash
mvn -pl cli-client exec:java -Dexec.args="--user bob"
```

You'll see:
```
[router assigned server2 -> ws://localhost:8082/ws?userId=bob]
[connected as bob]
Type messages as: <recipientUserId> <text...>  (or 'quit')
>
```

The matching ws-server (server2 here) logs:
```
[server2] CONNECT userId=bob registered
```

### Terminal 6 — second client

```bash
mvn -pl cli-client exec:java -Dexec.args="--user carol"
```

---

## What to try

### 1. Same-shard delivery
In bob's terminal:
```
> carol hello there
```
Carol's terminal prints:
```
<< {"from":"bob","body":"hello there"}
```
server2's log shows:
```
[server2] MESSAGE from=bob to=carol DELIVERED (body="hello there")
```

### 2. Cross-server rejection
In bob's terminal:
```
> alice hi
```
Bob sees:
```
<< {"error":"recipient_on_different_server","to":"alice","recipientServerId":"server1"}
```
server2's log shows:
```
[server2] MESSAGE from=bob to=alice REJECTED (recipient on server1)
```

### 3. Offline rejection (same shard, recipient not connected)
In bob's terminal:
```
> grace hi
```
Bob sees:
```
<< {"error":"recipient_offline","to":"grace"}
```

### 4. Quick sharding check via curl

```bash
curl 'http://localhost:8080/route?userId=alice'
curl 'http://localhost:8080/route?userId=bob'
curl 'http://localhost:8080/route?userId=carol'
```

Sharding is deterministic — same userId always lands on the same server.

To exit a client, type `quit`. To stop a server, Ctrl+C in its terminal.

---

## Automated end-to-end test

With all 4 services running, in a 7th terminal:

```bash
./e2e-test.sh
```

This Python script (needs `pip install websockets`) exercises five scenarios:

1. same-shard delivery
2. cross-server rejection
3. offline rejection
4. connect-to-wrong-server (expects close code 4001)
5. malformed JSON

Expected output:
```
ALL 5 SCENARIOS PASSED
```

---

## File layout

```
websocket-sharding-poc-v1/
├── pom.xml                        parent Maven POM
├── common/                        shared sharding + DTOs
├── router/                        HTTP router service (port 8080)
├── ws-server/                     WebSocket server (run 3x with different args)
├── cli-client/                    Java CLI client
├── e2e-test.sh                    Python end-to-end driver
├── docs/                          design spec + implementation plan
└── README.md                      this file
```

The original design and step-by-step plan live in `docs/superpowers/`.

---

## What's intentionally out of scope (in this version)

- Cross-server message delivery — returns an error frame instead.
- Authentication / authorization
- Persistence (messages and sessions are in-memory)
- Reconnection or heartbeats
- TLS

These can be added on top — the next planned addition is Redis pub/sub so
that cross-server messages actually get delivered instead of rejected.
