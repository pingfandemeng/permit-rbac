# 部署与回滚指南

本文描述单体形态的上线流程：Spring Boot jar 内置前端静态资源，前面可选 Nginx 做 HTTPS 与入口控制。需求与计划见 `requirements.md`、`dev-plan.md` §8。

## 1. 交付物

| 方式 | 命令 | 产物 |
| --- | --- | --- |
| 单体 jar | `mvn -Pweb -DskipTests package` | `target/permit-1.0.0.jar`（含前端） |
| 仅后端 jar | `mvn -DskipTests package` | 前端另行用 Nginx 托管 `web/dist` |
| 镜像 | `docker build -t permit-app:1.0.0 .` | 多阶段构建：Node 18 构建前端，Maven + JDK 8 打包，JRE 8 运行 |
| 全栈演示 | `docker compose --profile full up -d --build` | MySQL + Redis + 应用 + Nginx |

镜像以非 root 用户运行，日志写入 `/app/logs`（compose 已挂卷）。时区固定 Asia/Shanghai，编码 UTF-8。

## 2. 运行前检查

- JDK 8，MySQL 8.0（utf8mb4），Redis 6。
- 使用 `prod` 配置（`--spring.profiles.active=prod`），通过环境变量提供数据库与 Redis 连接，见 README「生产相关环境变量」。
- `permit.security.allow-plaintext-password` 保持 `false`（`prod` 不会覆盖它）。
- 生产默认关闭 Knife4j 与跨域；业务系统前端跨域调用时设置 `CORS_ALLOWED_ORIGINS`。
- 生产必须配置 `PERMIT_RSA_PRIVATE_KEY`（可选 `PERMIT_RSA_PUBLIC_KEY`），支持 PEM 或 Base64（PKCS#8 私钥 / X.509 公钥）；未配置时应用会拒绝启动，避免多实例公钥不一致。
- 多实例部署时所有实例必须使用同一组 RSA 密钥；未配置固定密钥的系统只适合单实例开发环境。
- 应用端口不要直接暴露到公网。登录限流与日志里的 IP 取自 `X-Forwarded-For`，直连时该头可被伪造。

## 3. Nginx

`deploy/nginx/permit.conf` 为 HTTP 反代示例，`permit-https.conf.example` 为 HTTPS 示例。要点：

- `proxy_set_header X-Forwarded-For $remote_addr`：Nginx 是最外层入口时覆盖该头，客户端伪造的值不会进入应用。前面还有可信负载均衡时再改为 `$proxy_add_x_forwarded_for`，并同步调整应用的取 IP 逻辑。
- `client_max_body_size 10m`：与 `spring.servlet.multipart` 上限一致，用户导入需要。
- `/actuator/` 只放行 `/actuator/health`。
- 应用已对 `/assets/**` 设置一年缓存，`index.html` 为 `no-cache`；Nginx 无需再改写缓存头。

## 4. 上线步骤

1. 备份数据库，并保留上一版 jar / 镜像：

   ```bash
   mysqldump -h <host> -u<user> -p --single-transaction --default-character-set=utf8mb4 permit | gzip > permit-$(date +%F-%H%M).sql.gz
   ```

2. 先在 test 环境用同版本 jar 验证 Flyway 迁移（脚本位于 `src/main/resources/db/migration`，启动时自动执行）。
3. 停服 → 替换 jar 或镜像 → 启动 → 健康检查 `GET /actuator/health` 返回 `UP`。
4. 冒烟：登录、菜单、用户列表、接入方管理、`/api/auth/check` 带凭证调用。
5. 新增迁移脚本若给角色追加了菜单（如接入方管理），已登录用户的权限缓存最长 30 分钟后刷新，或让其重新登录。

## 5. 回滚

- 应用：换回上一版 jar / 镜像并重启，目标 5 分钟内完成。
- 数据库：Flyway 脚本只向前。回滚 DDL 须使用上线前的 `mysqldump` 备份或手工回退脚本，因此每次含 DDL 的发布都要先备份。
- 备份目标：RPO ≤ 24h，RTO ≤ 4h（见需求文档）。
