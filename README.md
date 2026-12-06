# AI 智能汽车租赁系统

> 三端（租客 / 车商 / 平台）汽车租赁平台，核心亮点是 AI 业务 Agent（Tool Calling + RAG + SSE 双跳流式）、协同过滤推荐与按天占位防超卖。
>
> **Java**：Spring Boot 3.3 · Java 17 · MyBatis-Plus · MySQL 8 · Redis · JWT
> **前端**：Vue 3 · Vite · Element Plus · Pinia · ECharts
> **AI（独立服务）**：Python 3.12 · FastAPI · LangGraph · Chroma · DeepSeek · DashScope Embedding

## 文档索引

| 文件 | 内容 | 用途 |
|---|---|---|
| [`docs/01-技术方案.md`](docs/01-技术方案.md) | 定位、领域模型、双栈架构、选型、AI/推荐/防超卖设计、排期、开题素材 | 开题报告 / 任务书 |
| [`docs/02-数据库设计.md`](docs/02-数据库设计.md) | 35 张表清单、关键设计论证、索引策略 | 论文"系统设计"章节 |
| [`docs/03-接口清单.md`](docs/03-接口清单.md) | REST 契约 + SSE 协议 + `/internal/**` + 工具契约 | 前后端联调 |
| [`docs/04-AI服务设计.md`](docs/04-AI服务设计.md) | Python 服务目录、LangGraph 图、工具写法、RAG 管线、部署、排错清单 | AI 服务开发 |
| [`docs/05-实现说明与假设.md`](docs/05-实现说明与假设.md) | 实际实现范围、与文档偏差、验证记录、已知限制 | 答辩说明 |
| [`sql/schema.sql`](sql/schema.sql) | 可直接执行的建库脚本 + 初始化数据（35 张表）；脚本会先删表重建，只用于全新初始化 | 环境搭建 |
| [`sql/seed_cars_100.sql`](sql/seed_cars_100.sql) | 100 条车辆测试数据（前置校验 + 幂等插入 + 入库校验） | 测试数据 |
| [`sql/rollback_seed_cars_100.sql`](sql/rollback_seed_cars_100.sql) | 清理上述 100 条测试车辆（有订单时自动中止） | 测试清理 |
| [`sql/seed_car_images.sql`](sql/seed_car_images.sql) | 给全部 103 辆车设置本地封面图（图片在 `frontend/public/img/cars/`） | 测试数据 |

## 三端入口与默认账号

| 角色 | 账号 / 密码 | 入口 | 主要页面 |
|---|---|---|---|
| 租客 CUSTOMER | `user / 123456` | `/cars` | 找车、车辆详情、下单支付、订单/合同/续租/改期/评价、收藏、钱包、AI 助手 |
| 车商 MERCHANT | `merchant / 123456` | `/merchant` | 工作台、车辆发布/编辑/上下架/价格日历、订单取还车核销、预约处理、AI 文案 |
| 平台 ADMIN | `admin / 123456` | `/admin` | 数据看板、车商/车辆审核、用户管理、订单监管与退款、AI 知识库（网点管理、系统配置目前只有接口，暂无页面） |

## 已实现功能

### 租客端

- 登录/注册、JWT 鉴权、三角色路由隔离。
- 车辆搜索（城市、租期、车型、座位、价格、关键词、排序）+ 推荐位 + 分页。
- 车辆详情：参数、评分、价格日历、相似车辆、评价列表、收藏、预约看车。
- 下单：试算 → 按天占位防超卖 → 支付（扣租金 + 冻结押金）→ 合同生成/签署 → 取消退款/解冻。租金按天累加，车商设置过单日价的日期按单日价计。
- 订单：状态时间线、续租、改期（待支付）、支付（确认后扣款）、取消、合同、完成后评价。改期 / 续租后原合同作废，再次查看时生成新版本。
- 钱包：余额/冻结/流水、模拟充值/提现。
- AI 助手：SSE 打字机、工具状态、车辆卡片、历史会话持久化。
- 协同过滤推荐：基于 `user_behavior` 的 UserCF，数据不足自动降级热门车型。

### 车商端

- 工作台：车辆数、上架数、待取车、租用中、累计订单、累计收入、最近订单。
- 车辆：发布/编辑（提交平台审核）、上下架/维护、批量设置日历（可租/不可租/维护 + 单日价格，单日价格参与计价）。
- 订单：列表/筛选、取车核销（20→30）、还车验车（30→40→50，押金解冻、出租次数 +1、未来档期释放）。
- 预约处理：确认/完成/取消。
- AI 文案助手：优先调用 Python 模型，未配置 Key 时返回规则模板。

### 平台管理端

- 数据看板：GMV、订单、用户、车辆、待审数、近 30 天订单/收入趋势（ECharts）、车型分布。
- 审核中心：车商入驻审核（通过后自动升级角色，申请人的旧登录随即失效，重新登录后进入车商端）、车辆审核（通过即上架）。
- 用户管理：按角色/关键词查询、禁用/启用、重置密码。
- 订单监管：全量订单筛选、待取车订单平台退款（租金退回 + 押金解冻 + 档期释放）。
- AI 知识库：新增文档（Java 切分落库）→ Python 向量化、重建、删除、召回测试。
- AI 看板：工具调用量、成功率、失败率、平均耗时。
- 网点管理、系统配置查看/修改（加密项不回显）：已提供接口，管理端暂无对应页面。

### AI 服务

- LangGraph `agent ⇄ tools` 循环，RedisSaver 记忆（不可用降级 MemorySaver）。
- 6 个只读工具：`query_available_cars`、`get_car_detail`、`get_my_orders`、`get_order_detail`、`get_wallet`、`search_policy`。
- 工具调用日志回写 Java `/internal/ai/tool-log`，供管理端看板统计。
- SSE 事件：`meta / message / tool / cards / done / error`，`ping=15`。
- RAG：Chroma + DashScope Embedding，距离阈值 `MAX_DISTANCE=1.6`；知识库不可用时明确提示、不编造。
- 未配置 `DEEPSEEK_API_KEY` 时按协议降级，不返回 500。
- 车商 AI 文案接口 `/v1/copywriting/car`。

## 前端设计规范（对齐神州租车）

- **色彩**：品牌黄 `#FFC75D` / 强调黄 `#FABE00`，深藏青导航与页脚 `#121C27`，主文字 `#171721`，次要文字 `#686876`，浅灰背景 `#F8F8FA`，分隔线 `#E9EBEE`。
- **布局**：桌面 1200px 内容栅格；首页全宽 Hero + 叠加预订卡片；列表页左侧筛选 + 右侧车源；详情页左侧图集 + 右侧粘性报价卡。
- **组件**：6-8px 小圆角、克制阴影、图片优先的车型卡片、黄色主 CTA + 深色文字、细线分隔。
- **响应式**：992px 切换汉堡菜单/隐藏侧栏，640px 表单与卡片单列；后台表格窄屏横向滚动；全局 `prefers-reduced-motion` 降级。
- **后台**：深色侧边栏 + 白色顶栏 + 浅灰内容区，商家与平台共用 `ConsoleLayout`，权限路由隔离。
- 设计令牌与 Element Plus 主题覆盖集中在 [`frontend/src/styles/theme.css`](frontend/src/styles/theme.css)，布局组件在 [`frontend/src/layouts/`](frontend/src/layouts)。

## 与"租房系统换皮"的区别

| 租房模型 | 汽车租赁模型 |
|---|---|
| 房源 House | 车辆 Car + 可用性日历 CarCalendar |
| 房东 Landlord | 车商 Merchant + 取还车网点 Store |
| 租住类型（整租/合租） | 租期（日租/周租/月租）+ 保险套餐 |
| 预约看房 | 预约看车 / 试驾 |
| 押一付三 | 押金冻结 + 租金预付 + 异地还车费 |
| — | 里程、油量/电量、违章、事故报修、保养到期 |

## 目录结构

```
汽车租赁/
├── backend/               Java 业务后端（Spring Boot 3.3 + MyBatis-Plus + JWT）
│   ├── Dockerfile
│   └── src/main/java/com/carrental/
│       ├── admin/         管理端（看板、审核、用户、订单、知识库、网点）
│       ├── merchant/      车商端（车辆、日历、订单核销、预约、AI 文案）
│       ├── order/         订单、状态机、计价、合同
│       ├── car/           车辆、日历、搜索
│       ├── favorite/      收藏
│       ├── appointment/   预约看车
│       ├── review/        评价
│       ├── recommend/     UserCF 推荐
│       ├── ai/            BFF 代理、内部接口、会话持久化、Python 客户端
│       ├── wallet/        钱包
│       └── security/      用户 JWT + 内部 JWT
├── ai-service/            Python AI 服务（FastAPI + LangGraph + Chroma）
│   ├── Dockerfile
│   └── app/
│       ├── graph.py       LangGraph 编排
│       ├── tools.py       6 个工具 + 调用日志回写
│       ├── rag.py         Chroma 检索与重建
│       └── main.py        SSE / 知识库 / 文案接口
├── frontend/              Vue 3 + Vite + Element Plus
│   ├── Dockerfile
│   ├── nginx.conf
│   ├── src/layouts/       PortalLayout（租客门户） / ConsoleLayout（商家/平台）
│   ├── src/styles/        theme.css 设计令牌与 Element Plus 主题覆盖
│   ├── src/utils/         车辆封面图选择（封面图优先，否则按车型分类取默认图）
│   ├── public/img/        站点图（site/）与车辆图（cars/），均为本地 WebP
│   └── src/views/         首页、租车、详情、订单、钱包、AI、车商端、管理端
├── sql/schema.sql         建库脚本（35 表 + 初始数据）
├── scripts/
│   ├── smoke_e2e.py       核心交易闭环冒烟（12 项）
│   └── smoke_full.py      三端 + AI + 推荐全量冒烟（33 项）
├── docker-compose.yml     完整栈：MySQL + Redis + 后端 + AI + Nginx
├── docker-compose.infra.yml  本地开发仅 Redis
└── docs/                  设计文档与实现说明
```

## 本地启动

**1. 基础设施（Redis）**

```bash
docker compose -f docker-compose.infra.yml up -d
```

- 镜像必须用 `redis/redis-stack-server`：LangGraph `RedisSaver` 依赖 RediSearch
- 端口映射 **6380**（6379 常被其它项目占用），必须用 **db 0**

**2. 数据库**

```bash
# 仅用于全新初始化：脚本开头会 DROP TABLE，对已有数据的库执行会清空全部表
mysql -u root -p < sql/schema.sql
# 可选：批量生成 100 辆测试车辆（幂等，可重复执行）
mysql -u root -p < sql/seed_cars_100.sql
# 可选：给全部车辆设置本地封面图（schema.sql 的 3 辆 + 上面的 100 辆；按 id 更新，可重复执行）
mysql -u root -p < sql/seed_car_images.sql
# 已部署旧库升级时按版本顺序执行增量脚本（新库由 schema.sql 直接包含这些变更，无需再执行）
mysql -u root -p car_rental < sql/migration/V2__order_money_op.sql
mysql -u root -p car_rental < sql/migration/V3__user_token_version.sql
mysql -u root -p car_rental < sql/migration/V4__kb_embed_error.sql
mysql -u root -p car_rental < sql/migration/V5__car_plate_unique.sql   # 车牌唯一索引；库里有重复车牌时会失败，需先人工处理
mysql -u root -p car_rental < sql/migration/V6__recommend_score_widen.sql
# 测试结束需要清理时执行（默认有订单时会拒绝删除）
mysql -u root -p < sql/rollback_seed_cars_100.sql
```

> 默认连接：`localhost:3306 / car_rental / root / change-me`，
> 可用 `DB_HOST` / `DB_PORT` / `DB_NAME` / `DB_USERNAME` / `DB_PASSWORD` 覆盖。
> `application.yml` 里的口令是占位值，**本地直接启动后端前必须先设置 `DB_PASSWORD` 环境变量**（或走 `docker compose`，它会读 `.env`）。

**3. 后端（:8080）**

```bash
cp .env.example .env          # 至少改掉 APP_JWT_SECRET / APP_INTERNAL_SECRET
cd backend
mvn spring-boot:run           # 本地调试可加 -Dspring-boot.run.profiles=dev 打印 SQL
```

**4. AI 服务（:8000）**

```bash
cd ai-service
python -m pip install -i https://pypi.org/simple -r requirements.txt   # 运行依赖
python -m pip install -r requirements-dev.txt                          # 运行测试时再装
cp .env.example .env          # 填 DEEPSEEK_API_KEY / DASHSCOPE_API_KEY（可留空）
python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

**5. 前端（:5173）**

```bash
cd frontend
npm install --registry=https://registry.npmmirror.com
npm run dev
```

## 一键 Docker 部署

```bash
cp .env.example .env    # 首次必做：把 APP_JWT_SECRET / APP_INTERNAL_SECRET 换成随机值
docker compose up -d --build
# 浏览器访问 http://localhost:8088
```

- MySQL 首次启动自动执行 `sql/schema.sql`；宿主端口不再映射，仅容器网络可达
- Nginx 反向代理 `/api` 到后端，`/internal` 拒绝外网访问，SSE 已关闭 `proxy_buffering`
- 仅前端 `8088` 对外开放；Redis 已启用 `REDIS_PASSWORD`，Swagger 在容器中默认关闭
- AI Key 与密钥通过环境变量注入：`DEEPSEEK_API_KEY` / `DASHSCOPE_API_KEY` / `APP_JWT_SECRET` / `APP_INTERNAL_SECRET` / `REDIS_PASSWORD`
- 容器栈按生产口径启动：缺少 `.env` 时 compose 直接报错；两个密钥仍是 `.env.example` 的示例值、长度不足 32 字节或彼此相同时，后端与 AI 服务拒绝启动
- 更换密钥后，所有已登录用户需要重新登录

## 测试数据

`sql/seed_cars_100.sql` 会插入 100 辆可租车辆到 `car` 表：

- 归属商户 1，分布在虹桥机场店 / 浦东陆家嘴店
- 覆盖宝马、奔驰、奥迪、比亚迪、特斯拉、大众、丰田 7 个品牌
- 覆盖经济、舒适、豪华、SUV、MPV、新能源 6 种车型分类
- 车牌统一以 `沪A·T` 开头，便于识别与回滚（`沪A·T0001` ~ `沪A·T0100`）
- 脚本先用临时表做条数/唯一性/取值域/依赖数据校验，再在事务中插入；重复执行会自动跳过已存在车牌，最终校验测试车辆必须为 100 条
- 回滚脚本会先检查测试车辆是否已产生订单；存在订单时拒绝删除，避免破坏交易数据

车辆封面图由 `sql/seed_car_images.sql` 统一设置（图片文件在 `frontend/public/img/cars/`，随前端镜像一起发布，不依赖任何外部图片服务）：

- 25 辆车各有一张自己的照片（`car-<车辆id>.webp`），其余车辆同一车系共用一张，没有照片的车系借用同品牌、同车身类型的照片（如宝马 X3 用奔驰 GLC 的 SUV 图）
- 全部 103 辆车共用 25 张图；另有 6 张 `cat-<分类>.webp` 是车型分类默认图，车商新建车辆未填封面图时使用
- 要换成真实照片：把图片放进 `frontend/public/img/cars/`，重建前端镜像，再到车商端修改该车的封面图地址；或直接修改 `cover_img`

实测结果：插入 100 条，车辆总数 3 → 103，唯一车牌/标题各 100，依赖引用 0 异常；重复执行插入 0 条且总数保持 100。

## 验证记录

| 项 | 结果 |
|---|---|
| 后端单测 `mvn test` | 22 passed；另有 6 个 Testcontainers 集成用例在本机被跳过（原因见已知限制 7），已在临时 MySQL 容器上实跑 6/6 通过 |
| 后端编译/打包/启动 | 通过；`/api/health` → `status=UP` |
| AI 服务 `pytest` | 13 passed |
| 核心交易冒烟 `smoke_e2e.py` | 12/12 通过（防超卖、押金冻结/解冻、退款、档期释放） |
| 全量冒烟 `smoke_full.py` | **33/33 通过**（含合同签署、车商取还车、评价、收藏、预约、推荐、管理端全部接口） |
| 车商发布车辆链路 | 发布 → 平台审核 → 上架/下架 → AI 文案 → 日历设置，均通过 |
| 知识库链路 | 新增文档 → 切分入库 → 未配置 Key 时返回可读 warning → 删除，均通过 |
| AI 工具日志 | 工具调用回写 `/internal/ai/tool-log`，管理端 AI 看板统计生效 |
| AI 会话持久化 | SSE 完成后 `ai_chat_session` / `ai_chat_message` 落库，历史消息接口可查 |
| 浏览器实测 | 租客登录/车辆列表/详情/钱包/AI；车商工作台/车辆管理/订单核销；管理端看板/审核/知识库，均通过 |
| 并发支付幂等 | 8 个并发支付同一订单：仅 1 次扣租金、1 次冻结押金、2 条流水；重复请求返回业务异常 |
| 并发取消退款 | 取消待取车订单后余额与冻结额精确复原；重复取消被状态机拒绝 |
| 禁用即时生效 | 管理员禁用用户后，旧 JWT 立即 401；重新启用后可正常登录 |
| 权限隔离 | 普通用户访问 `/api/admin/**` 返回 403；未带内部令牌访问 `/internal/**` 返回 401 |
| 新增测试 | `OrderConcurrencyTest`（Testcontainers MySQL）覆盖并发支付/取消、跨用户读取订单；无 Docker 守护进程时自动跳过 |

### 容器级验证（Docker Compose，2026-12-03）

| 项 | 结果 |
|---|---|
| 构建与启动 | `docker compose up -d --build` 成功，mysql/redis/backend/ai-service/frontend 全部启动，MySQL/Redis/AI 健康 |
| 端口暴露 | 仅 `8088` 映射到宿主机；3306/6379/8080/8000 均为容器内 `expose`，宿主机不可直连 |
| 反向代理 | `http://localhost:8088/api/health` → `status=UP`；`/internal/**` → 403 |
| 权限隔离 | 租客登录成功；租客访问 `/api/admin/**` → 403；容器内访问后端 `/internal/wallet` 无令牌 → 401 |
| 接口文档 | `SWAGGER_ENABLED=false` 后，容器内 `/doc.html`、`/v3/api-docs` 均返回 401 |
| 数据库 | 容器库自动创建 `order_money_op`、`sys_user.token_version`、`ai_kb_doc.embed_error` |
| AI 全链路 | 未配置 Key 时 SSE 正常返回 `meta/message/done`（`degraded=true`），Java 成功访问 `ai-service:8000` |
| AI 限流 | 同一用户第 20 次请求触发 429（分钟窗口 20 次） |
| 交易闭环 | 容器内充值 → 下单 → 支付（扣租金 + 冻结押金）→ 取消退款，余额与冻结额精确复原 |
| 并发支付 | 8 个并发支付同一订单：仅 1 次扣款/冻结、2 条 `wallet_flow`、2 条 `order_money_op` |
| 前端 | 首页 200；CSP、X-Content-Type-Options、X-Frame-Options、Referrer-Policy 均生效 |

构建过程中修复的交付缺陷：`langgraph-checkpoint-redis` 版本不存在（改为 `>=0.6,<1.0`）、`pydantic-settings` 与 `langchain-community` 冲突（改为 `>=2.10.1,<3.0`）、测试依赖拆分到 `requirements-dev.txt`、后端 AI 地址改为 `AI_BASE_URL`、补充三个 `.dockerignore`。

| 项 | 结果 |
|---|---|
| 新版 UI 走查 | 首页 Hero/预订组件/热门车型/服务保障/FAQ、租车筛选与结果、详情报价卡、订单状态筛选、钱包、AI 双栏对话均通过 |
| 响应式走查 | 992px 汉堡菜单/隐藏侧栏、640px 单列与表格横向滚动规则已通过断点模拟验证 |

### 第三轮评审整改验证（Docker Compose，2026-12-04）

本轮先用当前源码重建了全部镜像（此前运行的镜像构建于 12-03 19:21，早于其后的 33 个源文件改动），再在重建后的栈上验证。

| 项 | 结果 |
|---|---|
| 密钥 | 重建后暴露出旧栈一直在用仓库默认密钥运行；按当前代码的生产校验要求生成 `.env`（两个随机密钥）后正常启动 |
| 构建与启动 | 5 个容器全部健康；`/api/health` 返回 `status=UP`；`/internal/**` 经 Nginx 返回 403 |
| 集成测试 | 6 个 Testcontainers 用例（并发支付、并发取消、跨用户读订单、日历单日价计价、改期后合同作废、未支付订单上限）在临时 MySQL 容器上 6/6 通过 |
| AI 服务 | `pytest` 13 passed（在 AI 容器内运行）；Java → Python 内部鉴权正常，SSE 返回 `meta / message / done` |
| 冒烟 | `smoke_e2e.py` 12/12、`smoke_full.py` 33/33（修正了脚本中评价列表查错车辆的问题） |
| 日历单日价 | 车商把某一天设为 199 元后，价格日历显示 199，跨该日的两天租金为 598（199 + 399） |
| 同日租搜索 | 某车当天有已支付订单时，同日取还的搜索结果不再包含该车 |
| 合同作废 | 改期后旧合同 `status=2`，再次查看生成 `…V2` 新合同并体现新的取车日期 |
| 未支付订单上限 | 第 6 个待支付订单被拒绝，取消一个后可继续下单 |
| 角色变更 | 车商审核通过后旧 token 立即 401；浏览器刷新后跳到登录页并提示"登录状态已失效"，重新登录直接进入车商工作台 |
| 知识库删除 | 未配置 `DASHSCOPE_API_KEY` 时文档可以删除 |
| 浏览器实测 | 详情页点击"相似车辆"后内容随路由更新；"立即支付"弹出确认框并显示应付金额与押金；AI 回复进行中点击"新对话"或离开页面会中断请求且无报错 |

### 车辆图片本地化（Docker Compose，2026-12-05）

**问题**：前端此前对每辆车实时请求外部文生图接口（`trae-api-cn.mchost.guru`）按车名生成图片。该接口已改为要求登录、不再生成新图，只有浏览器里留有缓存的车辆还能显示，其余车辆显示"图片生成中"的占位图或空白。

**处理**：把仍可取回的 28 张图转成 WebP 放进 `frontend/public/img/`（34 个文件，约 2.1 MB），前端只引用本地图片；用 `sql/seed_car_images.sql` 给 103 辆车设置 `cover_img`。验证前重建了后端与前端镜像（后端只改了"我的订单"查询：关联 `car` 表带出 `cover_img` 与车型分类）。

| 项 | 结果 |
|---|---|
| 图片与数据 | `car` 表 103 行 `cover_img` 全部非空，共 25 张图，逐一核对文件均存在；打包产物中不再出现外部图片域名 |
| 静态资源 | `/img/cars/*.webp`、`/img/site/*.webp` 经 Nginx 返回 200，`image/webp` |
| 浏览器实测 | 首页 8 张、租车列表 13 页、两个详情页（主图 + 4 张相似车）、收藏页、我的订单 19 张，图片全部加载成功；以上页面对外部域名的请求均为 0 |
| 我的订单 | `/api/orders/my` 返回的每条订单带 `carCover` / `carCategory`；下单 → 出现在列表且封面正确 → 取消，链路正常（该测试订单已清除） |
| 入口缓存 | `index.html` 返回 `Cache-Control: no-cache`（此前无缓存策略，发版后浏览器仍可能加载旧入口文件） |
| 后端单测 | `mvn test` 22 passed，6 个 Testcontainers 用例在本机跳过（原因见已知限制 7） |
| “猜你喜欢”溢出 | 租车列表的推荐位被不换行的长标题撑出白框，页面同时出现横向滚动条。改为等宽列、标题最多两行：1280px 及以上 4 列，1279px 及以下 2 列，640px 及以下 1 列；在 1920 ~ 390px 的 11 个宽度下实测，推荐位均在框内 |

本轮没有重跑 `smoke_e2e.py` / `smoke_full.py`：它们会在演示库里再留下测试订单，本轮改动只涉及一条查询语句和静态资源，已用上面的定向检查覆盖。

## 当前进度

- [x] 技术方案、数据库设计、接口契约、AI 服务设计
- [x] 后端骨架（统一响应/异常、JWT + RBAC、CORS、Knife4j）
- [x] 车辆搜索/详情/价格日历/相似车
- [x] 订单试算/下单（按天占位防超卖）/支付/取消/续租/改期 + 状态机与流水
- [x] 合同生成与签署、完成评价
- [x] 钱包（余额/冻结/流水/充值/提现）
- [x] 超时未支付自动关单
- [x] 收藏、预约看车、协同过滤推荐
- [x] 车商端：工作台、车辆发布/审核后上下架、价格日历、取还车核销、预约处理、AI 文案
- [x] 管理端：看板、车商/车辆审核、用户管理、订单监管/退款、AI 知识库、网点、系统配置
- [x] `/internal/**` 内部接口 + 内部 JWT 鉴权 + AI 工具日志
- [x] Python AI 服务（LangGraph + 6 工具 + SSE + 知识库 + 会话持久化）
- [x] SSE 双跳转发（WebClient → SseEmitter）
- [x] 前端三端页面与角色路由
- [x] 前端视觉重构：神州租车风格设计系统、首页、列表/详情、双栏 AI 对话、商家/平台控制台、响应式适配
- [x] Docker Compose / Nginx / Dockerfile
- [x] 第三轮评审整改（2026-12-04）：日历单日价计价、合同作废重建、未支付订单上限、同日租搜索、知识库降级删除、JWT 签名算法固定为 HS256、前端交互修复
- [x] 车辆图片本地化（2026-12-05）：图片随前端镜像发布，不再调用外部生图接口；全部车辆有封面图；入口文件不再被浏览器缓存

## 已知限制（后续可扩展）

1. 文件上传、合同 PDF 下载、地图找车未接入；合同目前为在线正文 + 签署记录。
2. 报修/事故、站内消息、社区、实名/驾照认证、优惠券未实现。
3. AI 写操作工具（预约/取消）与 `confirmToken` 二次确认未开放，避免模型误操作。
4. RAG 仅向量检索；BM25 混合检索与 RAGAS 评测脚本待补（依赖已预留）。
5. 真实大模型与 RAG 需自行配置 `DEEPSEEK_API_KEY` / `DASHSCOPE_API_KEY` 并安装 chromadb。
6. 前端已按 `element-plus` / `echarts` / `vendor` 分包，入口 chunk 约 20 KB；首屏仍会加载 Element Plus，后续可改为按需引入进一步瘦身。
7. 本机 Testcontainers 连接 Docker Desktop 时被守护进程以 HTTP 400 拒绝（升级到 1.21.3 结果相同，原因未查明），`mvn test` 会跳过 `OrderConcurrencyTest` 的 6 个集成用例；可在临时 MySQL 容器上实跑（2026-12-04 结果 6/6 通过）。
8. 支付为模拟钱包扣款，未接入第三方支付渠道与对账。
9. 管理端的网点管理、系统配置，以及租客的"我的预约"（查询 / 取消预约）只有后端接口，没有前端页面。
10. 车辆图片是 AI 生成的示意图，不是真实车辆照片；103 辆车共用 25 张图（同一车系一张，部分车系借用别的品牌同级别车型的图）。未接入图片上传，换真实照片需替换 `frontend/public/img/cars/` 下的文件并修改车辆封面图地址。
11. 车商"AI 文案"接口直接调用大模型，没有按用户限流。
12. 容器以 root 运行；演示账号与数据库口令是公开的默认值，对外部署前必须更换。
13. AI 助手拿不到当前日期，也不使用前端传入的城市和页面上下文，"明天取车"这类相对日期依赖模型推测。
14. 租车列表在 375px 宽度的手机上，底部分页控件比屏幕宽，页面会出现横向滚动。

## 关键设计速记

- **防超卖**：`INSERT IGNORE` 补齐日历 → `UPDATE ... WHERE status=0` 占位 → 校验影响行数等于租期天数，不符回滚。
- **押金**：支付时"可用余额 → 冻结"内部划转；取消/还车解冻，计入流水但不计入营收。
- **三条边界**：Python 不连 MySQL、鉴权只在 Java、Python 不算钱/不实现状态机。
- **身份不交给模型**：`user_id` 只来自内部 JWT 的 sub，工具参数里没有该字段。
- **SSE**：Python `sse-starlette` → Java WebClient → SseEmitter 逐块 flush；Nginx `proxy_buffering off`。
- **计价**：租金按天累加，车商在价格日历里设置过单日价的日期按单日价计，其余按日租金；试算、下单、改期、续租同一口径。
- **合同**：首次查看时生成；改期 / 续租后旧合同作废（保留签署记录），再次查看时生成新版本。
- **未支付订单**：每个用户最多 5 个，超出的下单请求直接拒绝（未支付订单会锁定档期约 30 分钟）。
- **角色与登录态**：禁用、重置密码、车商审核都会让用户的旧 token 立即失效，前端跳到登录页并说明原因。
