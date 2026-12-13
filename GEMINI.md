# GEMINI.md — 工程规范与生产上线 / 迁移避坑指南

> 本文档面向在本仓库进行开发、发版、Docker 部署与跨机器迁移的 AI 助手与工程师，集中记录**生产环境已踩过的坑与硬性工程红线**。

---

## 1. 环境隔离与拓扑架构

| 环境 | 基础设施栈 | 业务服务 | 数据库 / 端口 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| **本地开发 (`dev`)** | `deploy/docker-compose.common.yaml`（项目名 `common`） | 宿主机直跑后端 `:48080` + Vite 前端 | `127.0.0.1:5433/my-workbench`、`127.0.0.1:9000` (MinIO 公开桶)、`127.0.0.1:6379` | 开发联调使用 |
| **本地 Docker 生产 (`prod`)** | `prod-infra`（`/home/marcus/project/infra-prod`） | `prod-workbench`（`deploy/docker-compose.prod.yaml`） | 网关 `127.0.0.1:28080`、PG `127.0.0.1:29432/my_workbench`、MinIO `127.0.0.1:29000/29001`、私有 Redis（不暴露端口） | 物理隔离，互不串库 |

### 操作红线
1. **严禁随意重启或修改 `prod-infra`**：日常发版只重建 `prod-workbench-backend` 与 `prod-workbench-frontend`。
2. **严禁将密钥提交至 Git**：`.local/prod/workbench.env` 与 `/home/marcus/project/infra-prod/.secrets/infra.env` 均不得进入仓库。
3. **连接线上库时务必核对账号与端口**：线上 PostgreSQL 对宿主机仅映射 `127.0.0.1:29432`（库名 `my_workbench`），切勿误连 `5433`（库名 `my-workbench`）。

---

## 2. 标准开发与发版工作流

1. **禁止直接在 `main` 上裸改并部署**：先从 `main` 切开发分支修复，跑通单元/集成测试与前端构建。
2. **合并并推送 `main`**：确认工作区无测试脏数据或密钥后合入 `main` 并推送 `origin/main`。
   - **本机代理避坑**：若 `~/.gitconfig` 残留旧代理导致 `git push` 连接 `127.0.0.1:7892` 失败，显式指定当前可用代理推送：
     `git -c http.proxy=http://127.0.0.1:7890 -c https.proxy=http://127.0.0.1:7890 push origin main`
3. **打包并部署 `docker-prod`**：在 `main` 上运行 `/home/marcus/project/my-workbench/deploy/scripts/prod-deploy.sh`（按顺序编译 JDK 17 后端 JAR、构建前端 `@vben/web-antd` 静态包、`docker compose up -d --build --wait`）。

---

## 3. Docker 独立部署红线（禁止外部宿主依赖）

`prod-workbench-backend` 基础镜像为 `eclipse-temurin:17-jre`，任何能力**必须随镜像自包含**，禁止依赖宿主机文件、WSL2 挂载或外部命令：

1. **中文字体必须内置镜像，禁止 bind-mount 宿主机目录**
   - 教训：曾挂载 `/mnt/c/Windows/Fonts` 到容器供 OpenPDF 导出施工日志，WSL2 9p 挂载 + OpenPDF `TrueTypeFontSubSet` 大量随机 `seek/read` 导致单次导出耗时 ~50s，前端 30s 超时（网关 HTTP 499）。
   - 规范：`deploy/Dockerfile.backend` 内置 `fonts-arphic-uming`（宋/明体）与 `fonts-wqy-zenhei`（黑体），并设置 `ENV ERP_CONSTRUCTION_LOG_PDF_FONT_PATH="/usr/share/fonts/truetype/arphic/uming.ttc,0"`；`ErpConstructionLogPdfService` 启动/首次加载时将字体文件一次性读入 `byte[]` 内存缓存并复用 `BaseFont`（导出耗时从 50s 降至 < 100ms）。
   - **红线**：严禁在 `deploy/docker-compose.prod.yaml` 重新挂载 `/mnt/c/Windows/Fonts` 等宿主机字体目录。

2. **PDF 渲染 / 图像处理必须纯 Java，禁止调用外部 Python / LibreOffice**
   - 教训：合同预览 `ErpContractPreviewService` 曾通过 `ProcessBuilder` 调用 `python3` + `pypdfium2` + `Pillow` 渲染 PNG，JRE 容器内无 Python 环境直接失败。
   - 规范：合同预览已改用纯 Java `org.apache.pdfbox:pdfbox` 渲染 PNG，并在 `deploy/Dockerfile.backend` 与 `deploy/docker-compose.prod.yaml` 默认 `JAVA_OPTS` 中启用 `-Djava.awt.headless=true`。

3. **禁止容器内后端服务 HTTP 请求 `127.0.0.1:<宿主机映射端口>`**
   - 教训：容器内 `127.0.0.1` 指向容器自身，请求 `http://127.0.0.1:29000/...`（MinIO）会直接 `Connection refused`。
   - 规范：内部服务间调用使用 Docker 服务名（`prod-minio:9000`、`prod-postgres:5432`、`workbench-redis:6379`）或注入 `FileService` / Spring Bean 进程内直读。

---

## 4. 文件存储与私有 MinIO 避坑清单

`dev` 使用公开桶（`enablePublicAccess=true`，短 URL），`prod` 保持私有桶（`enablePublicAccess=false`）。两者差异曾导致报销单附件保存 500、合同预览 403、上传链接 24h 后过期等问题。

1. **私有 S3/MinIO 统一落库同源代理相对路径**
   - 规范：`FileServiceImpl`（受 `yudao.file.private-s3-proxy-enabled`，默认 `true` 控制）在检测到 `FileClient.isPrivateS3Access() == true` 时，上传（`createFile`）与直传（`presignPutUrl`）统一返回并落库同源相对路径：
     `/admin-api/infra/file/{configId}/get/{encodedPath}`
   - 优势：**永不过期**（不落库 24h AWS4 预签名 URL）、**长度极短**（不会因签名串或中文编码撑爆 `varchar(500/512)`）、**跨域名/跨机器零改造**、**MinIO 桶继续保持私有**。
   - `FileController.getFileContent` 响应会设置 `Cache-Control: private, max-age=86400`，`S3FileClient.getContent` 在对象不存在时捕获 `NoSuchKeyException` 返回 `null`（输出 404 而非 500）。

2. **注意 `S3FileClientConfig.domain` 校验与进程内缓存**
   - **陷阱**：`S3FileClientConfig.domain` 字段带有 Hibernate `@URL` 注解且用于 `S3Presigner.endpointOverride(...)`，**绝不能**将数据库 `infra_file_config` 的 `domain` 改为相对路径。
   - 规范：`deploy/scripts/prod-seed-minio-config.sh` 将 `endpoint` 与 `domain` 均设为 `http://prod-minio:9000`（`domain` 设为 `http://prod-minio:9000/<bucket>`），完全脱离 `127.0.0.1:29000`。
   - **缓存坑**：修改 `infra_file_config` 表后，不仅要执行 `prod-seed-minio-config.sh` 清理 Redis `file_config*` 缓存，还必须重启 `prod-workbench-backend` 刷新 JVM 内存中的 `FileClient` 实例。

3. **从 URL 提取文件名必须剥离查询串、解码并截断**
   - 教训：`ErpFinReimburseServiceImpl` 曾直接 `StrUtil.subAfter(url, '/', true)`，遇到 361 字符的预签名 URL 时把 `?X-Amz-...` 一起截成 296 字符写入 `erp_fin_attachment.file_name`（`varchar(255)`），导致新增报销单必报错。
   - 规范：任何按 URL 反推 `fileName` 的逻辑必须先剥离 `?` 与 `#`，URL 解码后再截断至 `<= 255` 字符（保留扩展名）。

---

## 5. 数据库、网关与 AI 配置避坑

1. **PostgreSQL + Druid `pool-prepared-statements: false`**
   - `application-prod.yaml` 必须保持 `pool-prepared-statements: false`，否则 PostgreSQL 协议下复用已关闭预编译语句会出现登录隔次 500。
2. **Flyway 迁移规范**
   - 生产库开启 `validate-on-migrate: true`、`out-of-order: false`。已发布到 `main` / `prod` 的 `V*__*.sql` 脚本**严禁修改或改名**，Schema 变更一律新增递增版本号。
3. **前端 `VITE_BASE_URL` 禁止写死生产 IP/端口**
   - `frontend/apps/web-antd/.env.production` 保持 `VITE_BASE_URL=` 留空；WebSocket (`/infra/ws`) 与监控页均通过 `import.meta.env.VITE_BASE_URL || window.location.origin` 动态拼接，支持任意域名/IP 与 HTTPS/WSS 迁移。
4. **容器内访问宿主机 AI 网关**
   - `deploy/docker-compose.prod.yaml` 为 `workbench-backend` 配置了 `extra_hosts: ["host.docker.internal:host-gateway"]`，兼容标准 Linux Docker 与 Docker Desktop。
   - 应用内模型配置（`erp_ai_model_config`）若连接宿主机模型服务（如端口 `3425`），`base_url` 必须填 `http://host.docker.internal:3425/v1`（**不能填 `127.0.0.1`**）。
5. **外部 `/mcp` 端点（Streamable HTTP）**
   - 站内 AI 助手与 AI 识图走 `/admin-api/**` 进程内调用，无需额外配置。
   - 宿主机/外部客户端通过 `prod-gateway`（`http://127.0.0.1:28080/mcp`）接入时，需在 `workbench.conf` 放行 `location /mcp`（`proxy_buffering off`），并在 `application-prod.yaml` 的 `yudao.mcp.allowed-client-ips` 中放行 `prod-net` 网段（`172.29.0.0/24`）；`McpApiKeyAuthenticationFilter` 仍按连接层 `remoteAddr` 校验（不信任 `X-Forwarded-For`）并校验 `Authorization: Bearer ${ERP_MCP_API_KEY}`。
6. **MyBatis-Plus + PostgreSQL 禁止对 `entity` 非空字段重复 `.set(...)`**
   - 教训：`ErpFinReimburseServiceImpl.updateReimburse` 曾在构造非空 `updateObj` 后，又在 `LambdaUpdateWrapper` 中无条件调用 `.set(DO::getSummary, ...)` 等方法，导致生成 `UPDATE ... SET summary = ?, ..., summary = ?`。MySQL 宽松容忍，但 PostgreSQL 严格报错 `ERROR: multiple assignments to same column "summary"`。
   - 规范：使用 `mapper.update(entity, updateWrapper)` 时，仅可在 `entity` 对应字段为 `null` 时使用条件置空：`.set(entity.getX() == null, DO::getX, null)`，严禁对可能非空的实体字段无条件 `.set(...)`。

---

## 6. 环境迁移与上线验收 Checklist

### 6.1 迁移到新服务器步骤摘要
1. 在原机器执行备份（PG dump + MinIO 桶镜像）：
   `/home/marcus/project/infra-prod/scripts/backup.sh`
2. 在新机器启动 `prod-infra`（`prod-postgres`、`prod-minio`、`prod-gateway`），并重新生成独立凭据（`.secrets/infra.env` 与 `.local/prod/workbench.env`）。
3. 将数据库备份 `pg_restore` 导入新 `prod-postgres` 的 `my_workbench` 库，将 MinIO 桶对象同步至新 `prod-minio`。
4. 在 `main` 分支运行：
   - `/home/marcus/project/my-workbench/deploy/scripts/prod-seed-minio-config.sh`
   - `/home/marcus/project/my-workbench/deploy/scripts/prod-deploy.sh`
5. 检查数据库中如存在历史遗留的旧域名/绝对地址（如早期 `127.0.0.1:29000`），按需订正为 `/admin-api/infra/file/<configId>/get/<path>`。

### 6.2 上线 / 迁移后必跑验收清单（6 项）
1. **容器健康**：`prod-workbench-backend`、`prod-workbench-frontend`、`prod-workbench-redis`、`prod-gateway`、`prod-postgres`、`prod-minio` 全部 `healthy`。
2. **启动与运行时日志**：`docker logs --tail 200 prod-workbench-backend` 无 `ERROR` / `Exception`。
3. **施工日志 PDF 导出与预览**：打开已有施工日志点击预览与导出 PDF，秒级完成且中文（宋体/黑体）渲染正常，无乱码、无超时。
4. **上传截图新增报销单**：上传图片（含中文文件名）或用 AI 识图填表后保存报销单成功，图片返回 `/admin-api/infra/file/...` 且新标签页直接打开 `200 inline`，MinIO 直连仍保持 `403` 私有。
5. **合同 PDF 在线预览**：打开《三车间安装工程清单（定价）》等合同预览，页数识别正确且页面图片正常渲染。
6. **AI 识图 / 对话**：验证模型连通性（若用宿主机代理模型，确认 `base_url` 为 `http://host.docker.internal:<port>/v1` 或公网可达地址）。
