# 汽车租赁系统 · 项目评审与整改规格（spec）

> 评审对象：`d:\汽车租赁`（Java BFF + Vue3 前端 + Python AI 服务 + MySQL/Redis + Docker 交付）
> 评审日期：2026-12-03
> 结论口径：只记录**代码可证**的问题；未核对的项在 §7 明确标注为「待核验」，不臆测。

---

## 1. 评审范围与方法

| 维度 | 覆盖内容 |
|---|---|
| 架构与分层 | 三端模块划分、BFF 边界、内部接口契约、AI 身份传递 |
| 安全 | JWT 签发/校验、RBAC、越权、密钥管理、CORS、Swagger、密码策略 |
| 交易正确性 | 订单状态机、计价、押金冻结/解冻、退款、防超卖 |
| 并发与事务 | 占位、支付、取消、退款、还车、超时关单 |
| 数据一致性 | 钱包流水、日历状态、合同、知识库状态 |
| 性能 | 分页、索引依赖、事务内远程调用、前端首屏体积 |
| 前端质量 | 路由守卫、请求封装、SSE 解析、响应式与可访问性 |
| AI 服务 | 鉴权、降级、记忆、工具调用、RAG、限流 |
| 交付与运维 | compose、Nginx、健康检查、配置外置、升级迁移 |

方法：逐文件静态审查 + 对照 README / docs 的声明做一致性核验；未执行压测与渗透测试。

---

## 2. 总体结论

**可用于课程设计/答辩演示，不建议按当前状态直接对外生产运营。**

- **优点**：分层清晰（`car/order/merchant/admin/ai` 分包）；SQL 全参数化且排序字段走白名单，未见注入面；订单状态机集中且服务端计价，金额不信任前端；`car_calendar` 按天占位 + 影响行数校验的防超卖思路正确；AI 侧 `user_id` 只从内部 JWT 的 `sub` 取，不接受模型入参；SSE 双跳已处理 `ASYNC` 二次派发问题；文档、冒烟脚本、种子数据完整度高。
- **主要风险**：**资金类操作缺乏并发幂等**（可重复扣款/退款）、**内部密钥与数据库口令硬编码且无法通过环境变量覆盖**。这两项优先级高于其余所有问题。
- **工程质量**：后端 15 个单测全部集中在纯函数（状态机/租期/计价/JWT），缺少 DB 并发与权限集成测试；前端无 ESLint/单测，主包约 1.08 MB 未分包。

维度评分（10 分制，主观）：

| 维度 | 分数 | 说明 |
|---|---|---|
| 架构分层 | 8.5 | 边界清晰，BFF 定位正确 |
| 功能完整性 | 8.5 | 三端闭环 + AI + 推荐齐全 |
| 交易正确性 | 6.5 | 设计正确，缺并发幂等 |
| 安全性 | 5.5 | 鉴权链路完整，但密钥/口令/暴露面扣分 |
| 性能 | 6.5 | 关键查询可用，缺限流/分页/分包 |
| 可运维性 | 6.0 | 能一键起，缺健康检查、迁移、配置外置 |
| 测试 | 5.5 | 有冒烟脚本，缺集成与前端测试 |
| 文档 | 9.0 | 文档与实现偏差有专门说明，质量较高 |

---

## 3. P0：必须修复（资金/越权）

### P0-1 支付、取消、退款、还车缺少并发幂等，可重复扣款/重复退款

**证据**
- [OrderService.java](backend/src/main/java/com/carrental/order/service/OrderService.java#L128-L154)：`pay` 先 `requireOwn` 查出订单，`assertTransit(order.getStatus(), ...)` 用的是**内存状态**，随后 `walletMapper.deduct` + `freeze` + `updateById(order)`，没有 `WHERE status = 10` 条件更新。
- [OrderService.java](backend/src/main/java/com/carrental/order/service/OrderService.java#L157-L195)：`cancel` 在 `PENDING_PICKUP` 分支直接 `walletMapper.add` 退款，同样无状态条件更新。
- [OrderService.java](backend/src/main/java/com/carrental/order/service/OrderService.java#L290-L321)：`adminRefund` 同上。
- [OrderService.java](backend/src/main/java/com/carrental/order/service/OrderService.java#L243-L285)：`returnCar` 解冻押金同样无幂等保护。
- [WalletMapper.java](backend/src/main/java/com/carrental/wallet/mapper/WalletMapper.java#L25-L43)：`deduct/freeze/unfreeze` 只保证余额充足，**不保证同一订单只执行一次**。

**影响**：两个并发请求（双击支付、重复点取消、管理员与用户同时退款、网关重试）都能通过状态校验，导致扣两次租金、冻结两次押金、退款两次。属于资金损失级缺陷。

**修复要求**
1. 订单状态流转统一改为**条件更新**：
   `UPDATE rental_order SET status=#{to}, ... WHERE id=#{id} AND status=#{from}`，校验影响行数 = 1，否则抛「订单状态已变更，请刷新」。
2. 支付/退款路径增加业务幂等键：`wallet_flow` 增加唯一索引 `(biz_type, biz_id, type)`，或新增 `order_payment(order_id, type)` 唯一表；重复执行直接返回已有结果。
3. `closeTimeout` 同样改为条件更新 `WHERE id=? AND status=10`，并以其影响行数决定是否释放日历（同时解决 P1-3）。
4. 补充并发测试：两个线程同时 `pay` / 同时 `cancel`，断言只扣一次、只退一次。

**验收**：并发 20 次支付同一订单，钱包仅扣 1 次、押金仅冻结 1 次、`wallet_flow` 仅 1 条支付流水。

---

### P0-2 内部 JWT 密钥与数据库口令硬编码，且后端无法通过环境变量覆盖

**证据**
- [application.yml](backend/src/main/resources/application.yml#L46-L55)：`app.jwt.secret`、`app.internal.secret` 为字面量，**没有 `${...}` 占位**。
- [application.yml](backend/src/main/resources/application.yml#L9-L11)：数据库口令默认值曾以明文硬编码，现已改为 `change-me` 占位，真实口令由 `DB_PASSWORD` 注入。
- [docker-compose.yml](docker-compose.yml#L73)：AI 侧 `INTERNAL_JWT_SECRET` 写死为与后端默认值相同的字符串。
- [InternalAuthFilter.java](backend/src/main/java/com/carrental/security/InternalAuthFilter.java#L42-L57)：`/internal/**` 仅凭该 HS256 密钥放行，`sub` 直接作为 `userId`。

**影响**：代码仓库泄露即等于内部接口完全失守——攻击者可自签 `sub=任意用户` 的 token 调用 `/internal/orders`、`/internal/wallet` 读取任意用户订单与余额；生产也无法轮换密钥而不改代码重新打包。

**修复要求**
1. 改为 `secret: ${APP_JWT_SECRET:...}`、`secret: ${APP_INTERNAL_SECRET:...}`，数据库口令改为 `${DB_PASSWORD:...}` 且默认值仅用于本地。
2. compose 中为 backend 注入 `APP_JWT_SECRET` / `APP_INTERNAL_SECRET`，与 ai-service 的 `INTERNAL_JWT_SECRET` 同源（使用同一变量）。
3. 启动时校验密钥长度 ≥ 32 字节且不等于默认值（生产 profile 下），不满足直接拒绝启动。
4. 仓库提供 `.env.example`，`.env` 加入 `.gitignore`。

**验收**：不修改代码，仅改环境变量即可完成密钥轮换并保持 Java↔Python 联调通过；默认口令不出现在生产 compose 渲染结果中。

---

## 4. P1：高优（正确性/安全/交付）

### P1-1 禁用用户的已签发 JWT 仍可使用至过期

**证据**：[JwtAuthFilter.java](backend/src/main/java/com/carrental/security/JwtAuthFilter.java#L26-L42) 只验签，不查库；`AuthService.login` 的禁用校验只在登录时生效（[AuthService.java](backend/src/main/java/com/carrental/user/service/AuthService.java#L52-L61)）。TTL 为 7200 秒（[application.yml](backend/src/main/resources/application.yml#L50)）。

**影响**：管理员「禁用用户」后最长 2 小时内该用户仍可下单、退款、查看订单。

**修复**：JWT 增加 `tokenVersion` 声明（用户表加 `token_version`），改密/禁用时自增；过滤器校验版本；或将用户状态放入 Redis 黑名单（TTL=剩余有效期）。优先 tokenVersion，无需引入强依赖。

---

### P1-2 下单未校验取车时间与租期长度

**证据**：[OrderService.java](backend/src/main/java/com/carrental/order/service/OrderService.java#L85-L124) 直接使用 `cmd.startTime()`；[DateRanges.java](backend/src/main/java/com/carrental/order/domain/DateRanges.java#L17-L30) 只校验 `end > start`，不校验过去时间、最大租期。

**影响**：可创建昨天/去年的订单并占用历史日历；可下 10 年长租单，绕过日历 90 天设置上限，造成长期锁车。

**修复**：`create`/`changeTime`/`renew` 统一校验：`startTime >= now`（允许 15 分钟容差）、`endTime > startTime`、租期 ≤ 90 天；`preview` 同步提示。

---

### P1-3 超时关单与支付存在竞态

**证据**：[OrderTimeoutTask.java](backend/src/main/java/com/carrental/task/OrderTimeoutTask.java#L29-L46) 每 5 分钟扫描；[OrderService.java](backend/src/main/java/com/carrental/order/service/OrderService.java#L197-L209) `closeTimeout` 仅在内存判断状态后无条件 `updateById`。

**影响**：用户在第 30 分钟支付成功的同一时刻，定时任务可能把订单改为「已取消」并释放日历，形成「已扣款但订单取消/档期被释放」。

**修复**：并入 P0-1 的条件更新；`closeTimeout` 更新影响行数为 0 时直接返回，不释放日历。

---

### P1-4 生产交付暴露面过大

**证据**：[docker-compose.yml](docker-compose.yml#L18-L42)：MySQL `3307:3306`、Redis `6381:6379` 对宿主机开放且 Redis 无密码；[docker-compose.yml](docker-compose.yml#L57-L58) 后端 `8080:8080` 直出；[docker-compose.yml](docker-compose.yml#L79-L80) AI `8000:8000` 直出；[SecurityConfig.java](backend/src/main/java/com/carrental/config/SecurityConfig.java#L48-L50) Swagger/Knife4j 匿名可访问。

**影响**：可绕过 Nginx 的 `/internal/` 拒绝直接访问 8080；数据库/缓存暴露；接口文档公开。

**修复**：生产 compose 使用 `expose` 而非 `ports`（仅 frontend 暴露 8088）；Redis 设置 `requirepass`；Swagger 按 `spring.profiles.active=prod` 关闭；Nginx 增加安全响应头。

---

### P1-5 AI 调用无用户级限流与输入长度约束

**证据**：[main.py](ai-service/app/main.py#L44-L51) `message` 无长度上限；`/v1/chat/stream`（[main.py](ai-service/app/main.py#L109-L151)）无频率限制；Java BFF 侧未见限流。

**影响**：单账号脚本可高频调用，直接放大 Token 成本；超长输入可拖垮单实例。

**修复**：Java 侧按 `userId` 做 Redis 令牌桶（如 20 次/分钟、200 次/天）；Python 侧 `message` 限制 2000 字符、`context` 限制序列化体积；超限返回 429 并在前端提示。

---

### P1-6 缺少并发与权限集成测试

**证据**：`backend/src/test` 仅 4 个测试类、15 个用例，全部为纯函数（状态机/租期/计价/JWT）；无 DB 事务、并发、越权用例。前端无测试脚本（[package.json](frontend/package.json#L6-L10)）。

**影响**：P0-1、P1-1 这类问题无法被现有测试发现；后续改动易回归。

**修复**：增加 `@SpringBootTest` + Testcontainers(MySQL/Redis) 集成测试：并发支付/取消、跨用户读订单、车商越权操作他车、禁用用户 token。前端至少补 `chatStream` 解析与路由守卫单测。

---

## 5. P2：中优（质量/性能/体验）

| 编号 | 问题 | 证据 | 建议 |
|---|---|---|---|
| P2-1 | 车辆详情公开接口返回下架/未审核车辆，且暴露车牌 | [CarMapper.java](backend/src/main/java/com/carrental/car/mapper/CarMapper.java#L56-L68)、[CarService.java](backend/src/main/java/com/carrental/car/service/CarService.java#L45-L51) 仅按 `deleted=0` 查询并返回 `status/auditStatus/plateNo` | 公开详情加 `status=1 AND audit_status=1`；车牌仅商户/管理端可见 |
| P2-2 | 弱密码与默认重置口令 | [AdminService.java](backend/src/main/java/com/carrental/admin/service/AdminService.java#L128-L137) 默认重置为 `123456`；注册无密码强度校验（[AuthService.java](backend/src/main/java/com/carrental/user/service/AuthService.java#L32-L50)） | 至少 8 位含字母数字；重置生成随机一次性口令并强制首登改密 |
| P2-3 | 知识库重建在事务内做远程全量重建，失败后状态不一致 | [AdminService.java](backend/src/main/java/com/carrental/admin/service/AdminService.java#L144-L193) 方法 `@Transactional` 内调用 `pythonClient.rebuild`，异常被吞后仍提交且 `status=1` | 事务内只落库并置 `status=0(待向量化)`；提交后异步重建，成功后回置；失败置 `status=2` |
| P2-4 | RedisSaver 连接从不关闭 | [graph.py](ai-service/app/graph.py#L55-L68) `cm.__enter__()` 后未保存/关闭 | 保存 context manager，在 `lifespan` 关闭时 `__exit__` |
| P2-5 | 同步向量检索阻塞事件循环 | [tools.py](ai-service/app/tools.py#L188-L211) 在 async 工具内调用同步 `search` | 用 `asyncio.to_thread` 包装 |
| P2-6 | 多处列表无分页 | [MerchantService.java](backend/src/main/java/com/carrental/merchant/service/MerchantService.java#L156-L158) 预约全量；`AdminMapper.stores/kbDocs` 全量；我的订单固定 limit 50 | 统一分页参数与上限 |
| P2-7 | 生产日志/文档/CORS 配置过宽 | [application.yml](backend/src/main/resources/application.yml#L27) `StdOutImpl`；[SecurityConfig.java](backend/src/main/java/com/carrental/config/SecurityConfig.java#L73-L84) 允许 localhost 任意端口带凭证 | prod 关闭 SQL 打印与 Swagger；CORS 白名单化 |
| P2-8 | 前端请求层健壮性不足 | [api.js](frontend/src/api.js#L24-L50) 无超时/重试；[api.js](frontend/src/api.js#L55-L65) `chatStream` 未处理 401；token 存 localStorage | 增加 `AbortController` 超时；SSE 401 清理并跳登录；评估 HttpOnly Cookie |
| P2-9 | 前端首屏与安全头 | [vite.config.js](frontend/vite.config.js) 无 `manualChunks`；[nginx.conf](frontend/nginx.conf) 无 gzip/安全头 | 按路由分包；补 `X-Content-Type-Options`、`Referrer-Policy`、CSP、gzip |
| P2-10 | 审核回退不回收角色 | [AdminService.java](backend/src/main/java/com/carrental/admin/service/AdminService.java#L71-L84) 仅通过时升级为 MERCHANT，驳回已通过车商不降级 | 增加降级与在售车辆下架联动 |
| P2-11 | 管理员可重置其他管理员密码 | [AdminMapper.java](backend/src/main/java/com/carrental/admin/mapper/AdminMapper.java#L143-L144) 无 `role <> 'ADMIN'` 条件（禁用有） | 与禁用保持一致，或限定仅超级管理员 |

---

## 6. P3：低优（可读性/细节）

1. [PriceCalculator.java](backend/src/main/java/com/carrental/order/domain/PriceCalculator.java#L13-L41) `Quote.depositAmount` 恒为 `ZERO`，字段无意义，易误用。
2. [WalletMapper.java](backend/src/main/java/com/carrental/wallet/mapper/WalletMapper.java#L45-L56) `balance_after` 用子查询写入，并发下可能记录到别的流水之后的余额。
3. `generateNo()` 时间戳 + 4 位随机（[OrderService.java](backend/src/main/java/com/carrental/order/service/OrderService.java#L591-L593)），高并发依赖唯一索引兜底，失败信息不友好。
4. 前端路由守卫只判断 token 是否存在（[router.js](frontend/src/router.js#L57-L63)），过期 token 会先渲染页面再被 401 踢出。
5. 种子数据脚本与业务数据共库，需继续依赖车牌前缀识别，长期建议独立测试库。

---

## 7. 本次未核验项（不纳入结论，需补查）

- `sql/schema.sql` 的实际索引覆盖（`car_calendar(car_id,biz_date)` 唯一索引、`rental_order(status,create_time)`、`wallet_flow(user_id,id)` 等）——性能结论以此为前提。
- `GlobalExceptionHandler` 是否会把内部异常信息直接返回前端。
- `AiProxyController` / `PythonClient` 的 SSE 超时、断连与资源释放细节。
- Dockerfile 是否以非 root 运行、是否多阶段构建。
- 前端 `Chat.vue`/`Orders.vue` 的具体交互实现。

---

## 8. 整改范围与策略

**In scope（建议本轮修复）**：P0-1、P0-2、P1-1~P1-6、P2-1~P2-11 中标注「低成本」的项。
**Out of scope（保持现状并写入已知限制）**：真实支付渠道、合同 PDF、文件上传、写操作 AI 工具、地图找车、BM25 混合检索。

**实施原则**
1. 不改变对外 API 契约；错误码沿用现有 `BizException`。
2. 每个 P0/P1 修复必须附带可复现验证（单测或冒烟脚本用例）。
3. 数据库变更以增量 SQL 交付，不直接改 `schema.sql` 的历史部分（避免已部署环境不一致）。

---

## 9. 验证方案（整改后必须全绿）

| 项 | 命令/方式 | 通过标准 |
|---|---|---|
| 后端单测 | `cd backend; mvn test` | 原 15 个 + 新增并发/权限用例全部通过 |
| 并发支付 | 新增集成测试，20 线程同时支付 | 扣款 1 次、流水 1 条、状态唯一 |
| 并发取消/退款 | 20 线程同时取消同一订单 | 退款 1 次、押金解冻 1 次 |
| 越权 | 用户 A 读 B 订单 / 车商 A 操作车商 B 车辆 | 均返回业务异常且不泄露存在性 |
| 禁用用户 | 禁用后立即用旧 token 调接口 | 401 |
| 密钥外置 | 仅改 env 启动 Java+Python | 联调通过，旧 token 失效 |
| AI 限流 | 单用户 1 分钟 30 次请求 | 第 21 次起 429 |
| 冒烟 | `python scripts/smoke_e2e.py`、`smoke_full.py` | 12/12、33/33 |
| 前端构建 | `cd frontend; npm run build` | 成功且主包 < 700 KB |
| 交付 | `docker compose up -d --build` | 仅 8088 对外，内部端口不可直连 |

---

## 10. 需你确认的决策

1. **整改范围**：只修 P0，还是 P0+P1 全修？（建议 P0+P1，P2 分批）
2. **P0-1 幂等实现**：采用「状态条件更新 + 唯一流水索引」，还是引入独立幂等表？前者改动小，建议前者。
3. **禁用即时生效**：接受在用户表加 `token_version` 字段（需增量 SQL）吗？
4. **是否允许我改动 `application.yml` 与 `docker-compose.yml` 的默认口令/密钥占位**（会要求你本地提供 `.env`）？
5. **是否补 Testcontainers 集成测试**（会新增 Maven 测试依赖与镜像拉取耗时）。

批准后按 `tasks.md` 顺序执行；未批准前不改动任何代码。
