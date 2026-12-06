"""FastAPI 入口：对话（SSE）+ 知识库管理 + 健康检查。

浏览器不直连本服务：请求一律经 Java BFF 转发，并携带内部 JWT。
"""
import asyncio
import json
import logging
from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI, HTTPException
from langchain_core.messages import HumanMessage, SystemMessage
from pydantic import BaseModel, Field
from sse_starlette.sse import EventSourceResponse

from app import rag
from app.config import settings
from app.graph import SYSTEM_PROMPT, build_graph, build_model, close_checkpointer
from app.security import Claims, current_session_id, require_internal
from app.tools import TOOLS, BusinessError, _get as internal_get, close_http

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
log = logging.getLogger("car-rental-ai")

state: dict = {"graph": None, "model": None}

# 向量库重建 / 删除串行化：Chroma collection 级操作并发会互相覆盖（R-07）
_kb_lock = asyncio.Lock()

# 仓库默认值 / 示例占位值：生产环境禁止使用（与 Java 侧 SecretGuard 同一份名单）
_PUBLIC_SECRETS = {
    "internal-service-secret-please-change-32b",
    "change-me-to-another-random-32-bytes",
}


def _assert_production_secret() -> None:
    """APP_ENV=production 时内部密钥不得为公开值，否则直接拒绝启动（R-01）。"""
    if settings.app_env.lower() != "production":
        return
    secret = settings.internal_jwt_secret or ""
    if (not secret or secret in _PUBLIC_SECRETS or "change-me" in secret
            or "please-change" in secret or len(secret.encode("utf-8")) < 32):
        raise RuntimeError("INTERNAL_JWT_SECRET 为默认值 / 示例值或长度不足，生产环境禁止启动")


@asynccontextmanager
async def lifespan(_: FastAPI):
    _assert_production_secret()
    model = build_model()
    state["model"] = model
    state["graph"] = build_graph(model)
    log.info("AI 服务启动，模型就绪=%s，工具数=%d", model is not None, len(TOOLS))
    yield
    close_checkpointer()
    await close_http()
    state["graph"] = None
    state["model"] = None


app = FastAPI(title="car-rental-ai", version="0.1.0", lifespan=lifespan)


def _sse(event: str, data) -> dict:
    payload = data if isinstance(data, str) else json.dumps(data, ensure_ascii=False)
    return {"event": event, "data": payload}


class ChatRequest(BaseModel):
    session_id: str = Field(default="", max_length=64)
    message: str = Field(min_length=1, max_length=2000)
    city_code: str | None = Field(default=None, max_length=20)
    context: dict = Field(default_factory=dict)

    model_config = {"populate_by_name": True}


def _check_context(req: ChatRequest) -> None:
    """上下文来自前端，限制体积避免被用来放大模型输入。"""
    if len(json.dumps(req.context or {}, ensure_ascii=False)) > 4096:
        raise HTTPException(status_code=400, detail="context 过大")


class IngestRequest(BaseModel):
    doc_id: int
    title: str
    content: str
    version: str = "v1"


class SearchTestRequest(BaseModel):
    question: str
    top_k: int = 4


@app.get("/v1/health")
async def health():
    return {
        "status": "UP",
        "service": settings.app_name,
        "model": settings.model_name,
        "llm_ready": state["graph"] is not None,
        "tools": [t.name for t in TOOLS],
    }


def _graph_input(req: ChatRequest, user_id: int) -> dict:
    # system 消息带固定 id：add_messages 按 id 覆盖而不是逐轮追加，避免线程历史里重复 N 份（R-16）
    return {
        "messages": [
            SystemMessage(content=SYSTEM_PROMPT, id="system-prompt"),
            HumanMessage(content=req.message),
        ],
        "user_id": user_id,
        "city_code": req.city_code,
        "page_ctx": req.context or {},
    }


def _graph_config(session_id: str, user_id: int) -> dict:
    return {
        "configurable": {"thread_id": session_id, "user_id": user_id},
        "recursion_limit": 6,
    }


def _cards_from_tool_output(output) -> list | None:
    text = getattr(output, "content", None)
    if not isinstance(text, str):
        return None
    try:
        cars = json.loads(text)
    except (json.JSONDecodeError, TypeError):
        return None
    if not isinstance(cars, list) or not cars:
        return None
    return [
        {"carId": c.get("id"), "title": c.get("title"),
         "price": c.get("dayPrice"), "cover": c.get("coverImg")}
        for c in cars[:5] if isinstance(c, dict)
    ]


@app.post("/v1/chat/stream")
async def chat_stream(req: ChatRequest, claims: Claims = Depends(require_internal)):
    _check_context(req)
    current_session_id.set(req.session_id)
    graph = state["graph"]

    async def event_gen():
        yield _sse("meta", {"sessionId": req.session_id, "model": settings.model_name,
                           "traceId": claims.trace_id})

        if graph is None:
            yield _sse("message", {"delta": "智能助手尚未配置模型密钥（DEEPSEEK_API_KEY），暂时无法对话。"})
            yield _sse("done", {"tokens": 0, "degraded": True})
            return

        config = _graph_config(req.session_id, claims.user_id)
        try:
            async for ev in graph.astream_events(_graph_input(req, claims.user_id),
                                                 config=config, version="v2"):
                kind = ev["event"]
                if kind == "on_chat_model_stream":
                    chunk = ev["data"].get("chunk")
                    content = getattr(chunk, "content", None)
                    if isinstance(content, str) and content:
                        yield _sse("message", {"delta": content})
                elif kind == "on_tool_start":
                    yield _sse("tool", {"name": ev.get("name"), "status": "running"})
                elif kind == "on_tool_end":
                    name = ev.get("name")
                    yield _sse("tool", {"name": name, "status": "done"})
                    if name == "query_available_cars":
                        cards = _cards_from_tool_output(ev["data"].get("output"))
                        if cards:
                            yield _sse("cards", cards)
            yield _sse("done", {"tokens": 0})
        except Exception as exc:  # 模型超时/限流/工具异常
            # 原始异常只进日志；对外固定文案，避免把上游 SDK 的错误细节透给浏览器（R-17）
            log.exception("对话失败 session=%s", req.session_id)
            yield _sse("error", {"code": "AI_ERROR",
                                 "msg": "智能助手暂时无法回答，请稍后重试", "detail": type(exc).__name__})

    return EventSourceResponse(
        event_gen(),
        ping=15,
        headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"},
    )


@app.post("/v1/chat")
async def chat(req: ChatRequest, claims: Claims = Depends(require_internal)):
    _check_context(req)
    graph = state["graph"]
    if graph is None:
        return {"reply": "智能助手尚未配置模型密钥（DEEPSEEK_API_KEY）。", "degraded": True}
    result = await graph.ainvoke(_graph_input(req, claims.user_id),
                                 config=_graph_config(req.session_id, claims.user_id))
    return {"reply": result["messages"][-1].content}


# ---------------- 知识库 ----------------
# Chroma / embedding 都是同步 SDK：统一丢到线程池执行，避免阻塞事件循环；
# 否则一次全量重建期间所有 SSE 流与健康检查都会卡住（R-07）。

@app.post("/v1/kb/ingest")
async def kb_ingest(req: IngestRequest, _: Claims = Depends(require_internal)):
    try:
        return {"chunks": await asyncio.to_thread(rag.ingest, req.doc_id, req.title, req.content, req.version)}
    except rag.RagUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.post("/v1/kb/rebuild")
async def kb_rebuild(_: Claims = Depends(require_internal)):
    try:
        chunks = await internal_get("/internal/kb/chunks")
    except BusinessError as exc:
        raise HTTPException(status_code=502, detail=f"拉取分块失败：{exc}") from exc
    async with _kb_lock:
        try:
            return {"chunks": await asyncio.to_thread(rag.rebuild, chunks or [])}
        except rag.RagUnavailable as exc:
            raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.delete("/v1/kb/{doc_id}")
async def kb_delete(doc_id: int, _: Claims = Depends(require_internal)):
    def _delete() -> int:
        store = rag.get_store()
        ids = store.get(where={"doc_id": doc_id}).get("ids", [])
        if ids:
            store.delete(ids=ids)
        return len(ids)

    async with _kb_lock:
        try:
            return {"deleted": await asyncio.to_thread(_delete)}
        except rag.RagUnavailable:
            # 向量库不可用（未配置 embedding Key / 未安装依赖）时不可能存在向量，
            # 视为清理成功；否则文档在降级部署下永远删不掉
            return {"deleted": 0, "skipped": True}


@app.post("/v1/kb/search-test")
async def kb_search_test(req: SearchTestRequest, _: Claims = Depends(require_internal)):
    """管理端召回测试：返回 topK 片段、来源与距离，便于调参与论文截图。"""
    try:
        hits = await asyncio.to_thread(rag.search, req.question, max(1, min(req.top_k, 10)))
        return {"question": req.question, "hits": hits}
    except rag.RagUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.post("/v1/copywriting/car")
async def copywriting_car(car: dict, _: Claims = Depends(require_internal)):
    """车商 AI 文案助手：有模型时生成，无 Key 时返回规则模板，保证功能可用。"""
    labels = {1: "经济型", 2: "舒适型", 3: "豪华型", 4: "SUV", 5: "MPV", 6: "新能源"}
    energy = {1: "燃油", 2: "纯电", 3: "混动"}
    template = "{title}，{category}{seats} 座 {energy}车型，日租金 ¥{price} 起。{tags}".format(
        title=car.get("title", "优质车辆"),
        category=labels.get(car.get("category"), ""),
        seats=car.get("seatNum", 5),
        energy=energy.get(car.get("energy"), "燃油"),
        price=car.get("dayPrice", "—"),
        tags=car.get("tags") or "车况良好，保险齐全，支持在线预订与异地还车。",
    )
    model = state.get("model")
    if model is None:
        return {"text": template, "degraded": True}

    prompt = (
        "你是汽车租赁平台的资深文案。根据下面的车辆信息，写一段 80-120 字的中文车辆介绍，"
        "突出车型级别、座位、能源、价格与适用场景，语气专业克制，不要编造不存在的数据，"
        f"只输出正文。车辆信息：{json.dumps(car, ensure_ascii=False)}"
    )
    try:
        resp = await model.ainvoke(prompt)
        text = getattr(resp, "content", None)
        if isinstance(text, str) and text.strip():
            return {"text": text.strip()}
        return {"text": template, "degraded": True}
    except Exception as exc:
        log.warning("AI 文案生成失败，使用模板: %s", exc)
        return {"text": template, "degraded": True}


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("app.main:app", host="0.0.0.0", port=8000, reload=False)
