# 权限管理平台

基于 RBAC 的统一权限管理基础平台（单体 Spring Boot + Vue 3）。支持账号登录、用户 / 角色 / 菜单 / 部门维护、数据范围拦截、登录与操作审计、系统参数、接入方凭证与限流、个人中心。

需求、开发计划与编码规范见：

- [docs/requirements.md](docs/requirements.md)
- [docs/dev-plan.md](docs/dev-plan.md)
- [docs/coding-standards.md](docs/coding-standards.md)

## 技术栈

| 层 | 版本 |
| --- | --- |
| 后端 | JDK 8 · Spring Boot 2.7.18 · Sa-Token 1.39.0（Redis Jackson）· MyBatis-Plus 3.5.5 · Flyway 9.22.3 |
| 数据 | MySQL 8 · Redis 6 |
| 前端 | Vue 3.4 · Vue Router 4 · Pinia · Element Plus 2.6 · Vite 5 · Node 18.18+ |

## 默认账号

| 项 | 值 |
| --- | --- |
| 用户名 | `admin` |
| 初始密码 | `Admin@123456` |
| 说明 | 初始密码 `Admin@123456`，**首次登录不再强制修改密码**，建议登录后及时修改。超级管理员权限由 `StpInterface` 返回 `*:*:*`，不依赖角色表。 |

## 本地启动

### 1. 基础设施

```bash
docker compose up -d
```

等待 MySQL、Redis 健康后继续。也可用本机已安装的 MySQL 8 / Redis，库名 `permit`，账号 `permit` / `permit123`（见 `src/main/resources/application-dev.yml`）。

### 2. 后端

需要 JDK 8 与 Maven：

```bash
export JAVA_HOME=/usr/lib/jvm/java-8-openjdk-amd64   # 按实际路径调整
mvn -DskipTests package
java -jar target/permit-1.0.0.jar --spring.profiles.active=dev
```

服务监听 **http://127.0.0.1:18080**。健康检查：`GET /actuator/health`。Flyway 首次启动会执行 `V1.0.0__init_schema.sql`。

### 3. 前端

需要 Node.js 18.18+：

```bash
cd web
npm install
npm run dev
```

开发服务 **http://127.0.0.1:15173**，`/api` 代理到后端 18080。

### 4. 接口文档（Knife4j）

dev / test 环境启动后访问 **http://127.0.0.1:18080/doc.html**。先调用 `POST /api/auth/login` 拿到 token，再点右上角 Authorize 填入 token（不需要写 `Bearer ` 前缀）。生产默认关闭，需要时设置环境变量 `API_DOC_ENABLED=true`。

## 打包与部署

### 单体 jar（前端打进后端）

```bash
mvn -Pweb -DskipTests package          # 先 npm ci + npm run build，再把 web/dist 放进 jar 的 /static
java -jar target/permit-1.0.0.jar --spring.profiles.active=prod
```

访问 **http://127.0.0.1:18080/** 即可得到前端页面，前端路由刷新不会 404。已有 `web/dist` 时可加 `-Dweb.skipNpm=true` 跳过 npm。不带 `-Pweb` 时只打后端 jar。

### Docker 全栈

```bash
docker compose --profile full up -d --build
```

会同时启动 MySQL、Redis、应用（仅本机 18080）和 Nginx（默认 **http://127.0.0.1:8088**，可用 `NGINX_PORT` 修改）。只想起依赖时仍然用 `docker compose up -d`。

生产 profile 要求配置 `PERMIT_RSA_PRIVATE_KEY`（以及可选的 `PERMIT_RSA_PUBLIC_KEY`），否则应用会拒绝启动，避免多实例之间公钥不一致导致登录失败。

Nginx 配置见 `deploy/nginx/permit.conf`，HTTPS 示例见 `deploy/nginx/permit-https.conf.example`，上线与回滚步骤见 [docs/deploy.md](docs/deploy.md)。

### 生产相关环境变量

| 变量 | 默认 | 说明 |
| --- | --- | --- |
| `MYSQL_HOST` / `MYSQL_DB` / `MYSQL_USER` / `MYSQL_PASSWORD` | `127.0.0.1` / `permit` / `permit` / `permit123` | 数据库连接，上线务必改密码 |
| `MYSQL_SSL_MODE` | `REQUIRED` | 内网明文库可设为 `DISABLED` |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | `127.0.0.1` / `6379` / 空 | Redis 连接 |
| `API_DOC_ENABLED` | `false` | 是否开放 Knife4j 与 `/v3/api-docs` |
| `CORS_ALLOWED_ORIGINS` | 空（仅同源） | 允许跨域的业务系统域名，逗号分隔，支持通配 |
| `PERMIT_RSA_PRIVATE_KEY` | 空 | 生产必填，登录密码解密私钥，支持 PEM/Base64（PKCS#8） |
| `PERMIT_RSA_PUBLIC_KEY` | 空 | 可选；不配时由私钥推导 |

## 测试与 CI

- 单元测试：`mvn test`，不依赖外部服务。
- 集成测试：`mvn verify`（`*IT` 由 failsafe 执行），连接真实 MySQL 与 Redis（db 1），走完整的拦截器、鉴权、数据权限链路。首次需要建库：

```sql
CREATE DATABASE permit_test DEFAULT CHARACTER SET utf8mb4;
GRANT ALL ON permit_test.* TO 'permit'@'%';
```

  连接信息可用环境变量覆盖：`TEST_MYSQL_HOST` / `TEST_MYSQL_PORT` / `TEST_MYSQL_DB` / `TEST_MYSQL_USER` / `TEST_MYSQL_PASSWORD` / `TEST_REDIS_HOST` / `TEST_REDIS_PORT`。测试夹具会拒绝连接库名不含 `test` 的数据库，避免误删开发数据；夹具只使用 ID ≥ 9000 的角色、用户和名称以 `it-` 开头的接入方。
- 覆盖范围：数据权限矩阵（本人 / 本部门 / 本部门及以下 / 自定义 / 多角色并集 / 全部）及按 ID 的读写越权、批量与导入导出；逐接口扫描未登录 401 与缺权限 403；角色提权与超级管理员保护；权限变更后令牌即时失效；登录与锁定；接入方校验与限流（429）；统一响应与客户端错误处理。
- CI：`.github/workflows/ci.yml` 启动 MySQL 8 与 Redis 6 服务，执行 `mvn -B verify` 并构建前端。使用其它 CI 时照该文件的服务与命令迁移即可。

## 冒烟步骤

1. 打开前端，使用 `admin` / `Admin@123456` 与图形验证码登录。
2. 按提示修改密码（至少 8 位且含字母与数字），完成后重新登录。
3. 登录后应看到「系统管理」「日志监控」等动态菜单。
4. 进入角色管理 → 新增角色（如 `demo`）→ 分配菜单（至少勾选用户管理）→ 配置数据范围（如「本部门」）。
5. 进入用户管理 → 新增用户，选择部门（如研发部）并分配刚创建的角色。初始密码为系统参数 `sys.user.initPassword`。
6. 退出 admin，用新用户登录并修改密码。确认侧边栏仅有被授权菜单；用户列表仅返回其数据范围内的数据。

## 接口约定

- 前缀 `/api`，响应 `{ code, msg, data, traceId }`，成功 `code=200`。
- 认证头 `Authorization: Bearer <token>`；未登录 HTTP 401，无权限 HTTP 403。
- 分页入参 `pageNum` / `pageSize`，出参 `total` / `rows`。
- 日期 `yyyy-MM-dd HH:mm:ss`，时区 Asia/Shanghai。

## 导入、导出与日志

- 用户导入：`GET /api/system/user/importTemplate` 下载模板，`POST /api/system/user/import` 上传。先全量校验，任一错误整批不写入，并按行返回原因。单次最多 5000 行。多个角色编码用英文逗号分隔。初始密码取 `sys.user.initPassword`。
- 用户导出：`GET /api/system/user/export`，沿用当前查询条件与数据权限，手机号脱敏，超过 5 万行拒绝导出。
- 登录日志、操作日志支持按条件导出，以及按 `sys.log.retentionDays` 清理。每天 02:30 自动清理一次。
- 在线用户每 5 分钟剔除已失效会话（只读自建 ZSET，不使用 `KEYS` / `SCAN`）。
- 服务监控：`GET /api/monitor/server`，展示版本、运行时长、MySQL 与 Redis 状态。

## 密码有效期

- 系统参数 `sys.pwd.expireDays`（系统管理 → 参数配置），默认 90 天，取值 0-3650，`0` 表示不启用。
- 起算时间为最近一次改密时间；从未改过密码的账号（如迁移数据）按创建时间计算。超过天数后，登录响应的 `pwdResetRequired` 为 `true`，只能访问改密相关接口，其余接口返回 `A01007`，前端自动跳转改密页。
- 每次请求都按会话里的起算时间和当前参数判断，所以长会话中途到期、或管理员调整有效期，都会在下一次请求生效。改密成功后清除会话，需用新密码重新登录，计时重新开始。新密码不能与旧密码相同。
- 管理员重置密码仍然强制改密；首次登录不再强制改密，不受该参数影响。

## 业务系统接入

1. 管理员在「系统管理 → 接入方管理」新增接入方，得到 `appId` 与 `appSecret`。`appSecret` 只在新增和重置时展示一次，库内只保存 SHA-256 摘要。
2. 业务后端调用远程鉴权接口时必须携带接入凭证和用户 Token：

```bash
curl -H "Authorization: Bearer <用户 token>" \
     -H "X-App-Id: app_xxxxxxxxxxxxxxxx" \
     -H "X-App-Secret: <appSecret>" \
     http://127.0.0.1:18080/api/auth/check
```

3. 返回当前用户信息与权限标识集合。限流按 `appId` 统计（默认每秒 500 次，可按接入方调整），所有实例共享 Redis 计数。超限返回 HTTP 429 与 `Retry-After: 1`。

| HTTP | code | 含义 |
| --- | --- | --- |
| 401 | `A03001` | 缺少 / 错误的 appId 或 appSecret（含已删除的接入方） |
| 403 | `A03002` | 接入方已停用 |
| 429 | `A03003` | 超过该 appId 的每秒调用上限 |

接入方列表可看到今日放行与被限流次数，点击数字查看近 7 天统计。接入方信息有 60 秒 Redis 缓存，编辑、停用、重置、删除后立即失效。联调阶段可临时设置 `permit.security.app-check-enabled=false` 关闭校验，生产不要这样做。

开发环境（`dev`）在 RSA 解密失败时允许明文密码，便于接口调试。生产配置 `permit.security.allow-plaintext-password=false`，解密失败即视为密码错误。

RSA 公钥/私钥可通过 `PERMIT_RSA_PUBLIC_KEY` / `PERMIT_RSA_PRIVATE_KEY`（PEM 或 Base64）配置；生产未配置私钥会启动失败，避免多实例登录失败。前端改密页通过 `GET /api/auth/publicKey` 获取公钥，不再为了公钥请求验证码接口。

## 本期未做（TODO）

- 登录日志按月分表归档任务。
- 列表查询里的关键字按 `LIKE` 匹配，用户输入的 `_`、`%` 没有转义，会被当作通配符（只影响查询结果，不涉及越权）。

## 角色分配上限

操作员只能分配权限不超过自己的角色，超级管理员（`*:*:*`）不受限：

- 角色的菜单、按钮权限必须是操作员权限的子集，多出一项即拒绝（`B02009`）。给角色勾选菜单时同样不能超出自己的权限，避免先把角色加上自己没有的权限再分配出去。
- 数据范围为「全部数据」的角色，只有自己的数据范围也是全部的人能分配。其余数据范围（本部门及以下、本部门、仅本人、自定义）不在这里比较宽窄。
- 超级管理员角色仍然只有超管能分配（`A01003`）。
- 用户管理里的角色下拉只列出当前操作员可以分配的角色。

## 需要产品确认（暂未实现）

- 对接 SSO / 统一身份、多租户、岗位、字典、公告、自助找回密码：需求文档的开放问题尚未结论，不在本期范围。
