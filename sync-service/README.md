# 同步服务

轻量阅读进度同步后端（Spring Boot 3 + SQLite），为 moyu-mini Windows 端和 Android 阅读器提供同一套进度云同步。

## 接口

- `POST /api/v1/spaces`：创建同步空间，返回一次性同步码 `ms1.<spaceId>.<secret>`
- `GET /api/v1/progress?since=<revision>`：Bearer 同步码，增量拉取进度
- `PUT /api/v1/progress/{bookId}`：Bearer 同步码，按 `updatedAt` LWW 推送进度
- `GET /health`：健康检查

## 构建与运行

```bash
cd sync-service
mvn -q -DskipTests package
java -jar target/sync-service-1.0.0.jar
```

数据库默认写入当前目录的 `sync.db`，可通过 `SYNC_DB_PATH` 指定路径，服务端口默认 `8787`。

## 线上部署

- 线上基地址：`https://moyu.liaoym.cloud`（`/api/` 经 nginx 反向代理到本机 `127.0.0.1:18787`）
- systemd 单元：`moyu-sync.service`
- jar：`/opt/moyu-sync/sync-service.jar`
- SQLite：`/var/lib/moyu-sync/sync.db`
- 客户端默认服务地址即 `https://moyu.liaoym.cloud`。
