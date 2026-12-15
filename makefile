#!/bin/bash
# aidbs: se lanza desde la raiz del repo, en Git Bash o WSL. Requiere JDK 25 y Maven en el PATH
# (en el ZBook: C:\programs\jdk\jdk-25 y C:\programs\maven).
empty :=
.RECIPEPREFIX := $(empty) $(empty)
CURRENT_BRANCH := $(shell git rev-parse --abbrev-ref HEAD)

.PHONY: help build run test test-mysql mysql-down clean gitpush

# feature 13: el tunel HTTP de SQLyog (el PHP de prj-yog) para make test-mysql; si no esta, sus tests se saltan
YOG_TUNNEL_DIR ?= $(if $(wildcard ../prj-ai-dbs-tunnel/backend_web/index.php),../prj-ai-dbs-tunnel/backend_web,$(if $(wildcard ../prj-webyog-tunnel/backend_web/index.php),../prj-webyog-tunnel/backend_web,../prj-yog/backend_web))
YOG_TUNNEL_ABS = $(shell cd $(YOG_TUNNEL_DIR) 2>/dev/null && (pwd -W 2>/dev/null || pwd))
# la carpeta que el tunel ve como /data: su lista de BDs SQLite y el fichero de la clave it/app.sqlite (build/ esta en
# .gitignore y mvn clean no la borra con el contenedor en marcha)
SQLITE_TUNNEL_ABS = $(shell mkdir -p build/sqlite-tunnel && cd build/sqlite-tunnel && (pwd -W 2>/dev/null || pwd))
# task-005: el fichero SQLite de prueba dentro del sshd (ruta con espacio y comilla a proposito) que leen los tests por SSH
SQLITE_SSH_FILE := /data/it db/o'brien.sqlite

help: ## Show this help message · make help
    @echo "usage: make [target]"
    @echo
    @echo "targets:"
    @awk 'BEGIN {FS = ":.*## "} /^[a-zA-Z_-]+:.*## / {printf "  %-12s %s\n", $$1, $$2}' $(MAKEFILE_LIST)

build: ## compila y copia las dependencias a target/lib (sin tests) · make build
    mvn -q -B package -DskipTests

run: build ## compila y abre la app · make run
    bin/desktop

test: ## tests contra su propia BD (target/aidbs-test.sqlite) · make test  |  make test f="ConnectionsServicesTest"
    mvn -B test $(if $(f),-Dtest="$(f)",)

test-mysql: ## tests + integracion contra MySQL 8.4 (127.0.0.1:33306), PostgreSQL 16 (127.0.0.1:35432), Redis 7 (127.0.0.1:36379), MongoDB 7 (127.0.0.1:37017), SQL Server 2022 (127.0.0.1:31433), un sshd (127.0.0.1:32222) y el tunel PHP (127.0.0.1:38080) desechables en Docker · make test-mysql  |  YOG_TUNNEL_DIR=<ruta a backend_web>
    @docker network create aidbs-test-net >/dev/null 2>&1 || true
    @docker start aidbs-test-mysql >/dev/null 2>&1 || docker run -d --name aidbs-test-mysql --network aidbs-test-net -e MYSQL_ROOT_PASSWORD=aidbs-test -p 127.0.0.1:33306:3306 mysql:8.4
    @docker network connect aidbs-test-net aidbs-test-mysql >/dev/null 2>&1 || true
    @docker start aidbs-test-pg >/dev/null 2>&1 || docker run -d --name aidbs-test-pg --network aidbs-test-net -e POSTGRES_PASSWORD=aidbs-test -p 127.0.0.1:35432:5432 postgres:16-alpine
    @until docker exec aidbs-test-pg pg_isready -U postgres 2>/dev/null | grep -q accepting; do sleep 2; done
    @docker start aidbs-test-redis >/dev/null 2>&1 || docker run -d --name aidbs-test-redis --network aidbs-test-net -p 127.0.0.1:36379:6379 redis:7-alpine redis-server --requirepass aidbs-redis
    @until docker exec aidbs-test-redis redis-cli -a aidbs-redis --no-auth-warning ping 2>/dev/null | grep -q PONG; do sleep 1; done
    @docker start aidbs-test-mongo >/dev/null 2>&1 || docker run -d --name aidbs-test-mongo --network aidbs-test-net -p 127.0.0.1:37017:27017 -e MONGO_INITDB_ROOT_USERNAME=root -e MONGO_INITDB_ROOT_PASSWORD=aidbs-mongo mongo:7
    @until docker exec aidbs-test-mongo mongosh -u root -p aidbs-mongo --quiet --eval "db.runCommand({ping: 1}).ok" 2>/dev/null | grep -q 1; do sleep 2; done
    @docker start aidbs-test-ssh >/dev/null 2>&1 || docker run -d --name aidbs-test-ssh --network aidbs-test-net -p 127.0.0.1:32222:22 alpine:3.20 sh -c "apk add --no-cache openssh sqlite >/dev/null && ssh-keygen -A && echo root:aidbs-ssh | chpasswd && sed -i -E 's/^#?PermitRootLogin.*/PermitRootLogin yes/; s/^#?AllowTcpForwarding.*/AllowTcpForwarding yes/; s/^#?PasswordAuthentication.*/PasswordAuthentication yes/' /etc/ssh/sshd_config && exec /usr/sbin/sshd -D -e"
    @until docker exec aidbs-test-mysql mysqladmin -uroot -paidbs-test ping 2>/dev/null | grep -q alive; do sleep 2; done
    @until docker logs aidbs-test-ssh 2>&1 | grep -q "Server listening"; do sleep 2; done
    @for i in $$(seq 1 60); do docker exec aidbs-test-ssh sh -c "command -v sqlite3" >/dev/null 2>&1 && break; sleep 1; done
    @docker exec aidbs-test-ssh sh -c "command -v sqlite3" >/dev/null 2>&1 || { echo "el sshd no tiene sqlite3 (contenedor antiguo): make mysql-down y repite"; exit 1; }
    @MSYS_NO_PATHCONV=1 docker exec -i aidbs-test-ssh sh -c 'mkdir -p "$$(dirname "$$1")" && rm -f "$$1" && sqlite3 "$$1"' sh "$(SQLITE_SSH_FILE)" < tests/docker/sqlite-ssh-seed.sql
    @docker start aidbs-test-mssql >/dev/null 2>&1 || docker run -d --name aidbs-test-mssql --network aidbs-test-net -e ACCEPT_EULA=Y -e MSSQL_SA_PASSWORD=Aidbs-test1 -e MSSQL_PID=Developer -p 127.0.0.1:31433:1433 mcr.microsoft.com/mssql/server:2022-latest
    @until docker logs aidbs-test-mssql 2>&1 | grep -q "ready for client connections"; do sleep 2; done
    @if [ -n "$(YOG_TUNNEL_ABS)" ]; then \
        docker build -q -t aidbs-test-php-tunnel-all -f tests/docker/tunnel-php.Dockerfile tests/docker >/dev/null; \
        printf '{"it/app.sqlite": "/data/app.sqlite"}\n' > build/sqlite-tunnel/sqlite-databases.json; \
        docker start aidbs-test-tunnel-all >/dev/null 2>&1 || MSYS_NO_PATHCONV=1 docker run -d --name aidbs-test-tunnel-all --network aidbs-test-net -p 127.0.0.1:38080:8080 -e PHP_CLI_SERVER_WORKERS=4 -e AIDBS_URL_TOKEN=tok-test-123 -e AIDBS_ALLOWED_HOSTS=aidbs-test-mysql:3306,aidbs-test-pg:5432,aidbs-test-mssql:1433,aidbs-test-redis:6379,aidbs-test-mongo:27017 -e AIDBS_SQLITE_PASSWORD=lite-test -e AIDBS_SQLITE_DATABASES_FILE=/data/sqlite-databases.json -v "$(YOG_TUNNEL_ABS):/app:ro" -v "$(SQLITE_TUNNEL_ABS):/data" -w /app aidbs-test-php-tunnel-all php -S 0.0.0.0:8080 index.php >/dev/null; \
        for i in $$(seq 1 60); do curl -s "http://127.0.0.1:38080/tok-test-123?app" | grep -q TunnelVersion && break; sleep 1; done; \
        curl -s "http://127.0.0.1:38080/tok-test-123?app" | grep -q TunnelVersion || { echo "el tunel PHP no responde al ping en 60 s: revisa sus variables AIDBS_*"; exit 1; }; \
    else echo "sin tunel PHP en $(YOG_TUNNEL_DIR): los tests del tunel HTTP se saltan"; fi
    AIDBS_TEST_MYSQL=127.0.0.1:33306:root:aidbs-test AIDBS_TEST_PGSQL=127.0.0.1:35432:postgres:aidbs-test AIDBS_TEST_REDIS=127.0.0.1:36379:aidbs-redis AIDBS_TEST_REDIS_FROM_SSH=aidbs-test-redis:6379 AIDBS_TEST_MONGO=127.0.0.1:37017:root:aidbs-mongo AIDBS_TEST_MONGO_FROM_SSH=aidbs-test-mongo:27017 AIDBS_TEST_MSSQL=127.0.0.1:31433:sa:Aidbs-test1 AIDBS_TEST_SSH=127.0.0.1:32222:root:aidbs-ssh:aidbs-test-mysql:3306 MSYS2_ENV_CONV_EXCL="AIDBS_TEST_SQLITE_FROM_SSH;AIDBS_TEST_SQLITE_TUNNEL" AIDBS_TEST_SQLITE_FROM_SSH="$(SQLITE_SSH_FILE)" $(if $(YOG_TUNNEL_ABS),AIDBS_TEST_HTTP="http://127.0.0.1:38080/tok-test-123|aidbs-test-mysql|3306" AIDBS_TEST_PGSQL_FROM_TUNNEL=aidbs-test-pg:5432 AIDBS_TEST_MSSQL_FROM_TUNNEL=aidbs-test-mssql:1433 AIDBS_TEST_REDIS_FROM_TUNNEL=aidbs-test-redis:6379 AIDBS_TEST_MONGO_FROM_TUNNEL=aidbs-test-mongo:27017 AIDBS_TEST_SQLITE_TUNNEL="it/app.sqlite|$(SQLITE_TUNNEL_ABS)|lite-test",) mvn -B test

mysql-down: ## borra el MySQL, el PostgreSQL, el Redis, el MongoDB, el SQL Server, el sshd, el tunel PHP y la red desechables de test-mysql · make mysql-down
    docker rm -f aidbs-test-mysql aidbs-test-pg aidbs-test-redis aidbs-test-mongo aidbs-test-mssql aidbs-test-ssh aidbs-test-tunnel aidbs-test-tunnel-all
    docker network rm aidbs-test-net

clean: ## borra target/ · make clean
    mvn -q clean

gitpush: ## git push de la rama actual · make gitpush m="mensaje"
    clear;
    git pull origin $(CURRENT_BRANCH);
    git add .; git commit -m "aidbs: $(m)"; git push origin $(CURRENT_BRANCH);
