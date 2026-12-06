# 整改任务清单（tasks）

> 对应 [spec.md](spec.md)。按顺序执行；每条任务完成后必须先通过该项「验证」再进入下一条。
> 未获批准不得修改业务代码。

## 进度

- [x] T1 订单状态条件更新 + 资金幂等
- [x] T2 密钥与数据库口令外置
- [x] T3 禁用用户即时失效
- [x] T4 下单/改期/续租时间校验
- [x] T5 交付暴露面收敛
- [x] T6 AI 限流与输入约束
- [x] T7 并发与权限测试补齐（Testcontainers 用例已写；本机 Docker 守护进程未启动时自动跳过，已用真实接口完成并发支付/禁用令牌验证）
- [x] T8 车辆详情可见性收敛
- [x] T9 知识库状态一致性与异步重建
- [x] T10 AI 资源与阻塞优化
- [x] T11 列表分页与配置收敛
- [x] T12 前端请求层与构建优化
- [x] T13 管理端权限细节
- [x] T14 细节清理

---

## T1【P0】订单状态流转改为条件更新 + 资金幂等

**涉及文件**
- `backend/src/main/java/com/carrental/order/mapper/OrderMapper.java`
- `backend/src/main/java/com/carrental/order/service/OrderService.java`
- `backend/src/main/java/com/carrental/wallet/mapper/WalletMapper.java`
- `sql/migration/V2__wallet_flow_unique.sql`（新增，增量脚本）

**改动**
1. `OrderMapper` 增加条件流转方法：
   `int transit(@Param("id") Long id, @Param("from") int from, @Param("to") int to, ...)`，SQL 为
   `UPDATE rental_order SET status=#{to}, pay_time=..., ... WHERE id=#{id} AND status=#{from}`。
2. `OrderService.pay/cancel/returnCar/adminRefund/closeTimeout` 全部改为：先做资金操作前后以 `transit` 的**影响行数=1** 作为唯一准入；影响行数为 0 时抛「订单状态已变更，请刷新」。
3. `wallet_flow` 增加唯一索引 `uk_biz (biz_type, biz_id, type)`；`addFlow` 改为 `INSERT ... ON DUPLICATE KEY UPDATE id=id`，或先查询存在则跳过。
4. `closeTimeout` 影响行数为 0 时直接 return，不释放日历。

**验证**
- 新增 `OrderConcurrencyTest`（Testcontainers MySQL）：20 线程同时 `pay` 同一订单，断言钱包 `balance` 只扣一次、`frozen` 只加一次、支付流水仅 1 条。
- 20 线程同时 `cancel` 待取车订单，断言退款仅 1 次。
- `mvn test` 全绿；`smoke_e2e.py` 12/12。

**依赖**：无
**预计风险**：中（涉及订单主流程，必须回归全部状态流转）

---

## T2【P0】密钥与数据库口令外置

**涉及文件**
- `backend/src/main/resources/application.yml`
- `docker-compose.yml`
- `.env.example`（新增）
- `.gitignore`

**改动**
1. `app.jwt.secret` → `${APP_JWT_SECRET:car-rental-dev-secret-key-please-change-32bytes}`；
   `app.internal.secret` → `${APP_INTERNAL_SECRET:internal-service-secret-please-change-32b}`；
   `spring.datasource.password` → `${DB_PASSWORD:change-me}`（占位，真实口令由 `.env` 或环境变量注入）。
2. compose 的 backend 增加 `APP_JWT_SECRET`、`APP_INTERNAL_SECRET`；ai-service 的 `INTERNAL_JWT_SECRET` 改为 `${INTERNAL_JWT_SECRET}`，与后端同源。
3. 新增 `SecretGuard`（`@PostConstruct`）：长度 < 32 或等于默认值且 `spring.profiles.active=prod` 时抛异常阻止启动。
4. `.env.example` 列出 6 个变量；`.env` 与 `docker-data/` 加入 `.gitignore`。

**验证**
- 只改 `.env` 启动 Java+Python，AI 对话与工具调用正常，旧密钥签发的内部 token 返回 401。
- `docker compose config` 中不出现明文默认口令（生产 profile 下）。
- `mvn test` 通过（JwtServiceTest 使用注入值）。

**依赖**：无
**预计风险**：低（配置改动，但需保证两端密钥一致）

---

## T3【P1】禁用用户即时失效

**涉及文件**
- `sql/migration/V3__user_token_version.sql`（新增）
- `backend/src/main/java/com/carrental/user/entity/User.java`
- `backend/src/main/java/com/carrental/user/mapper/UserMapper.java`
- `backend/src/main/java/com/carrental/security/JwtService.java`
- `backend/src/main/java/com/carrental/security/JwtAuthFilter.java`
- `backend/src/main/java/com/carrental/admin/service/AdminService.java`
- `backend/src/main/java/com/carrental/user/service/AuthService.java`

**改动**
1. `sys_user` 增 `token_version INT NOT NULL DEFAULT 0`。
2. JWT 增加 `tv` 声明；`JwtAuthFilter` 解析后按 `userId` 查 `status` 与 `token_version`，不匹配则 401。
3. 管理员禁用/启用、重置密码、用户改密时 `token_version = token_version + 1`。
4. 为降低每请求查库成本，可用 Caffeine/Redis 缓存 60 秒（可选）。

**验证**
- 集成测试：登录拿 token → 管理员禁用 → 旧 token 立即 401。
- 重置密码后旧 token 401，新密码登录成功。

**依赖**：无
**预计风险**：中（每请求多一次查询，需评估缓存）

---

## T4【P1】下单/改期/续租时间校验

**涉及文件**
- `backend/src/main/java/com/carrental/order/domain/DateRanges.java`
- `backend/src/main/java/com/carrental/order/service/OrderService.java`

**改动**
1. 新增 `validateRentalWindow(start, end)`：`start >= now.minusMinutes(15)`、`end > start`、`occupiedDays <= 90`。
2. `create`、`preview`、`changeTime`、`renew` 统一调用；`renew` 仅校验新增区间。
3. 错误文案区分「取车时间不能早于当前时间」「单次租期最长 90 天」。

**验证**
- 单测覆盖：过去时间、end<=start、91 天、边界 90 天。
- `smoke_e2e.py` 回归。

**依赖**：无
**预计风险**：低

---

## T5【P1】交付暴露面收敛

**涉及文件**
- `docker-compose.yml`
- `backend/src/main/resources/application.yml`
- `backend/src/main/java/com/carrental/config/SecurityConfig.java`
- `frontend/nginx.conf`

**改动**
1. 生产 compose：mysql/redis/backend/ai-service 使用 `expose`，仅 frontend 保留 `ports: 8088:80`；Redis 加 `--requirepass`。
2. Swagger/Knife4j 改为 `app.swagger.enabled`，`prod` profile 置 false，并在 `SecurityConfig` 条件放行。
3. Nginx 增加 `X-Content-Type-Options`、`Referrer-Policy`、`X-Frame-Options`、基础 CSP、gzip。
4. `/internal/` 除 Nginx deny 外，后端增加基于来源网段的限制（可选，生产由 compose 网络隔离保证）。

**验证**
- `docker compose up -d --build` 后，宿主机访问 3307/6381/8080/8000 均失败，8088 正常。
- 生产 profile 下 `/doc.html` 404。

**依赖**：T2（密钥环境变量）
**预计风险**：中（影响本地一键部署习惯，需同步 README）

---

## T6【P1】AI 限流与输入约束

**涉及文件**
- `backend/src/main/java/com/carrental/ai/controller/AiProxyController.java`
- `backend/src/main/java/com/carrental/ai/service/*`（如无则新增 `AiRateLimiter`）
- `ai-service/app/main.py`

**改动**
1. Java 侧基于 Redis 的固定窗口/令牌桶：`ai:rate:{userId}:{minute}`，20 次/分钟、200 次/天，超限抛 `BizException(429, ...)`。
2. Python 侧 `message` 加 `max_length=2000`；`context` 序列化后 > 4KB 截断或拒绝；`session_id` 限制长度。
3. 前端 `Chat.vue` 对 429 显示友好提示。

**验证**
- 压测脚本 1 分钟 30 次请求，第 21 次返回 429。
- 2001 字符消息返回 422。

**依赖**：无
**预计风险**：低

---

## T7【P1】测试补齐

**涉及文件**
- `backend/pom.xml`（Testcontainers 依赖）
- `backend/src/test/java/com/carrental/order/OrderConcurrencyTest.java`（新增）
- `backend/src/test/java/com/carrental/security/AuthorizationTest.java`（新增）
- `frontend/src/api.test.js`（新增，Vitest）或至少 `scripts/smoke_full.py` 增用例

**改动**
1. 集成测试覆盖：并发支付/取消、跨用户读订单、车商越权、禁用 token、改期占位冲突。
2. 前端补 `chatStream` SSE 分帧解析单测（含半包、401）。

**验证**
- `mvn test` 全部通过，且新增用例在移除 P0-1 修复时能失败（验证测试有效性）。
- `npm run test`（新增脚本）通过。

**依赖**：T1、T3
**预计风险**：中（Testcontainers 首次拉镜像较慢）

---

## T8【P2】车辆详情可见性收敛

**涉及文件**
- `backend/src/main/java/com/carrental/car/mapper/CarMapper.java`
- `backend/src/main/java/com/carrental/car/service/CarService.java`

**改动**
1. 公开 `detail` SQL 增加 `AND c.status = 1 AND c.audit_status = 1`。
2. 车牌字段从公开返回中移除；商户/管理端另走已有商户接口。
3. 需要预览下架车时，新增带权限的 `/api/merchant/cars/{id}` 接口。

**验证**
- 下架车辆 `GET /api/cars/{id}` 返回「车辆不存在」；商户端仍可查看。

**依赖**：无
**预计风险**：低

---

## T9【P2】知识库状态一致性与异步重建

**涉及文件**
- `backend/src/main/java/com/carrental/admin/service/AdminService.java`
- `backend/src/main/java/com/carrental/admin/mapper/AdminMapper.java`
- `ai-service/app/main.py`

**改动**
1. `createKbDoc/rebuildKbDoc` 事务内只落库并置 `status=0`；提交后通过 `@TransactionalEventListener(AFTER_COMMIT)` 异步触发重建。
2. 重建成功置 `status=1`，失败置 `status=2` 并记录 `embed_error`。
3. 删除文档先删向量再删库，或失败时保留待重试记录。

**验证**
- 断开 AI 服务新增文档：接口 200，文档 `status=2`，恢复后可重建成功。
- 删除文档后 Chroma 无残留（通过 search-test 验证）。

**依赖**：无
**预计风险**：中

---

## T10【P2】AI 资源与阻塞优化

**涉及文件**
- `ai-service/app/graph.py`
- `ai-service/app/tools.py`
- `ai-service/app/rag.py`

**改动**
1. `_checkpointer()` 返回 saver 与 cleanup 回调，`lifespan` 退出时关闭。
2. `search_policy` 用 `await asyncio.to_thread(search, ...)`。
3. `httpx.AsyncClient` 改为模块级复用（生命周期管理），避免每次工具调用新建连接。

**验证**
- 连续 50 轮对话后 Redis 连接数稳定；单轮工具调用延迟不升高。

**依赖**：无
**预计风险**：低

---

## T11【P2】列表分页与配置收敛

**涉及文件**
- `MerchantMapper.appointments`、`AdminMapper.stores/kbDocs`、`OrderService.listMine`
- `application.yml`

**改动**
1. 预约、网点、知识库列表统一 `page/size`，默认 20、上限 100。
2. `mybatis-plus.configuration.log-impl` 改为按 profile 生效（dev 才 `StdOutImpl`）。
3. CORS 从 `localhost:*` 改为显式配置项 `app.cors.allowed-origins`。

**验证**
- 前端对应页面分页正常；prod 启动无 SQL 日志刷屏。

**依赖**：无
**预计风险**：低（需同步前端调用）

---

## T12【P2】前端请求层与构建优化

**涉及文件**
- `frontend/src/api.js`
- `frontend/vite.config.js`
- `frontend/src/views/Chat.vue`

**改动**
1. `fetch` 包裹 `AbortController`（15s 超时）；`chatStream` 401 时清理登录态并跳转。
2. `vite.config.js` 增加 `build.rollupOptions.output.manualChunks`：`element-plus`、`echarts`、`vendor` 分包。
3. `Chat.vue` 处理 `error` 事件的可重试提示。

**验证**
- `npm run build` 成功，主包 < 700 KB。
- 断网/超时场景给出明确提示，不白屏。

**依赖**：T6
**预计风险**：低

---

## T13【P2】管理端权限细节

**涉及文件**
- `backend/src/main/java/com/carrental/admin/mapper/AdminMapper.java`
- `backend/src/main/java/com/carrental/admin/service/AdminService.java`

**改动**
1. `resetPassword` 增加 `AND role <> 'ADMIN'`，或仅允许操作非管理员。
2. 车商审核由「通过」改为「驳回」时，若已升级角色则回退为 CUSTOMER 并将其车辆全部下架。

**验证**
- 管理员重置另一管理员密码返回业务异常。
- 已通过车商被驳回后，其车辆不再出现在搜索列表。

**依赖**：无
**预计风险**：低

---

## T14【P3】细节清理

**涉及文件**
- `PriceCalculator.java`、`WalletMapper.java`、`OrderService.generateNo`

**改动**
1. 删除 `Quote.depositAmount` 或改为实际押金。
2. `balance_after` 改为在应用层读取更新后的余额再写流水，或接受近似并在文档标注。
3. 订单号改为「时间戳 + 6 位随机 + 失败重试」，冲突时自动重试 3 次。

**验证**
- `mvn test` 通过；并发下单 1000 单无重复订单号。

**依赖**：T1
**预计风险**：低

---

## 执行顺序

```
T2 → T1 → T4 → T3 → T6 → T5 → T7 → T8 → T9 → T10 → T11 → T12 → T13 → T14
```

- T2 先做，避免后续环境反复。
- T1 是一切实质性回归的基础，必须在 T7 前完成。
- T5 依赖 T2；T7 依赖 T1、T3。
- P2 项可并行，但同一文件（`AdminService`）的 T9、T13 需串行。

## 全局完成标准

1. `mvn test`、`pytest`、`smoke_e2e.py`、`smoke_full.py`、`npm run build` 全绿。
2. P0/P1 均有对应自动化用例，且移除修复后用例会失败。
3. `docker compose up -d --build` 后仅 8088 对外，密钥全部来自环境变量。
4. 更新 `README.md` 与 `docs/05-实现说明与假设.md` 的验证记录与已知限制。
