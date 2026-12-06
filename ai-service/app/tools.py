"""业务工具：Python 侧只做"翻译"，真正的校验与数据都在 Java /internal/**。

铁律（docs/01 §6.5）：
1. 函数签名里没有 user_id —— 身份从内部 JWT 解出的 contextvar 取；
2. 写操作（预约/取消）本版本未开放，避免模型误操作；
3. 返回值裁剪到必要字段，控制上下文长度。

每次工具调用都会把耗时、成功与否回写 Java `/internal/ai/tool-log`，
供管理端看板统计工具命中率与失败率；日志失败不影响主流程。
"""
import asyncio
import json
import logging
import re
import time
from typing import Annotated, Any

import httpx
from langchain_core.tools import tool
from pydantic import Field

from app.config import settings
from app.security import current_session_id, current_token

log = logging.getLogger(__name__)

_client: httpx.AsyncClient | None = None

# 订单号只会由 Java 签发：RO + 时间戳(14) + 6 位随机；模型输出的其它内容一律拒绝拼进 URL（R-15）
_ORDER_NO_PATTERN = re.compile(r"RO\d{14,32}")


def _http() -> httpx.AsyncClient:
    """复用连接池，避免每次工具调用都新建 TCP/TLS 连接。"""
    global _client
    if _client is None or _client.is_closed:
        _client = httpx.AsyncClient(base_url=settings.java_base_url, timeout=6.0)
    return _client


async def close_http() -> None:
    global _client
    if _client is not None:
        await _client.aclose()
        _client = None


class BusinessError(RuntimeError):
    """业务侧拒绝（如订单不属于当前用户），需要原样告诉模型"""


def _clean(params: dict[str, Any] | None) -> dict[str, Any]:
    if not params:
        return {}
    return {k: v for k, v in params.items() if v is not None and v != "" and v != 0}


def _extract_msg(resp: httpx.Response) -> str:
    try:
        return resp.json().get("msg") or f"HTTP {resp.status_code}"
    except Exception:
        return f"HTTP {resp.status_code}"


async def _get(path: str, params: dict[str, Any] | None = None) -> Any:
    token = current_token.get()
    if not token:
        raise BusinessError("缺少内部凭证，无法访问业务接口")
    resp = await _http().get(path, params=_clean(params),
                             headers={"Authorization": f"Bearer {token}"})
    if resp.status_code >= 400:
        raise BusinessError(_extract_msg(resp))
    body = resp.json()
    if body.get("code") not in (0, None):
        raise BusinessError(body.get("msg") or "业务处理失败")
    return body.get("data")


async def _log_tool(name: str, args: dict[str, Any], started: float, ok: bool, error: str = "") -> None:
    token = current_token.get()
    if not token:
        return
    payload = {
        "sessionId": current_session_id.get() or "unknown",
        "toolName": name,
        "args": json.dumps(args, ensure_ascii=False)[:1000],
        "success": ok,
        "costMs": int((time.perf_counter() - started) * 1000),
        "errorMsg": (error or "")[:500],
    }
    try:
        await _http().post("/internal/ai/tool-log", json=payload, timeout=2.0,
                           headers={"Authorization": f"Bearer {token}"})
    except Exception as exc:  # 观测失败不影响工具结果
        log.debug("工具日志回写失败 %s: %s", name, exc)


def _dumps(data: Any) -> str:
    return json.dumps(data, ensure_ascii=False, separators=(",", ":"))


@tool
async def query_available_cars(
    city_code: Annotated[str, Field(description="城市编码，如上海 310100；不确定就传空")] = "",
    start_date: Annotated[str, Field(description="取车日期，格式 YYYY-MM-DD；不确定就传空")] = "",
    end_date: Annotated[str, Field(description="还车日期，格式 YYYY-MM-DD；不确定就传空")] = "",
    seats: Annotated[int, Field(description="最少座位数，例如 7；0 表示不限")] = 0,
    max_price: Annotated[float, Field(description="日租金上限（元），0 表示不限")] = 0,
) -> str:
    """查询可租车辆，返回最多 5 条（车名、日租金、座位数、标签）。
    当用户问"有什么车可租""7 座的车多少钱""明天上海取车推荐"时调用。"""
    started = time.perf_counter()
    args = {"cityCode": city_code, "start": start_date, "end": end_date,
            "seats": seats, "maxPrice": max_price}
    ok, err = False, ""
    try:
        data = await _get("/internal/cars/available", {
            "cityCode": city_code, "start": start_date, "end": end_date,
            "seats": seats, "maxPrice": max_price,
        })
        result = _dumps(data or [])
        ok = True
        return result
    except BusinessError as exc:
        err = str(exc)
        return f"查询失败：{exc}"
    finally:
        await _log_tool("query_available_cars", args, started, ok, err)


@tool
async def get_car_detail(
    car_id: Annotated[int, Field(description="车辆 ID，必须是正整数")],
) -> str:
    """查询单辆车的详细参数、价格、押金与评分。用户问"这车怎么样""押金多少"时调用。"""
    started = time.perf_counter()
    ok, err = False, ""
    try:
        data = await _get(f"/internal/cars/{int(car_id)}")
        result = _dumps(data or {})
        ok = True
        return result
    except BusinessError as exc:
        err = str(exc)
        return f"查询失败：{exc}"
    finally:
        await _log_tool("get_car_detail", {"carId": car_id}, started, ok, err)


@tool
async def get_my_orders(
    status: Annotated[int, Field(description="订单状态码：10待支付 20待取车 30租用中 40待还车 50已完成；0 表示全部")] = 0,
    limit: Annotated[int, Field(description="返回条数，1-5，默认 3")] = 3,
) -> str:
    """查询当前用户自己的租车订单。只能查本人订单，无法查询他人。
    当用户问"我有哪些订单""我的订单到哪一步了"时调用。"""
    started = time.perf_counter()
    ok, err = False, ""
    try:
        data = await _get("/internal/orders", {"status": status, "limit": max(1, min(limit, 5))})
        result = _dumps(data or [])
        ok = True
        return result
    except BusinessError as exc:
        err = str(exc)
        return f"查询失败：{exc}"
    finally:
        await _log_tool("get_my_orders", {"status": status, "limit": limit}, started, ok, err)


@tool
async def get_order_detail(
    order_no: Annotated[str, Field(description="订单号，形如 RO202612031200001234")],
) -> str:
    """查询单笔订单的详情与状态时间线。用户给出订单号或问"订单进展"时调用。"""
    started = time.perf_counter()
    ok, err = False, ""
    order_no = (order_no or "").strip()
    try:
        if not _ORDER_NO_PATTERN.fullmatch(order_no):
            return "订单号格式不正确，应为 RO 开头的字母数字组合，请让用户核对后再试"
        data = await _get(f"/internal/orders/{order_no}")
        if isinstance(data, dict) and isinstance(data.get("timeline"), list):
            data["timeline"] = data["timeline"][-6:]
        result = _dumps(data or {})
        ok = True
        return result
    except BusinessError as exc:
        err = str(exc)
        return f"查询失败：{exc}"
    finally:
        await _log_tool("get_order_detail", {"orderNo": order_no}, started, ok, err)


@tool
async def get_wallet() -> str:
    """查询当前用户的钱包余额与冻结押金。用户问"我余额多少""押金退了吗"时调用。"""
    started = time.perf_counter()
    ok, err = False, ""
    try:
        result = _dumps(await _get("/internal/wallet") or {})
        ok = True
        return result
    except BusinessError as exc:
        err = str(exc)
        return f"查询失败：{exc}"
    finally:
        await _log_tool("get_wallet", {}, started, ok, err)


@tool
async def search_policy(
    question: Annotated[str, Field(description="用户关于押金、退改、违章、保险、取还车规则的原问题")],
) -> str:
    """检索租车政策知识库（押金退还、退改规则、违章处理、保险理赔、取还车注意）。
    涉及规则、流程、条款时优先调用本工具，回答需注明资料来源。"""
    from app.rag import RagUnavailable, search

    started = time.perf_counter()
    ok, err = False, ""
    try:
        hits = await asyncio.to_thread(search, question, settings.top_k)
        ok = True
        if not hits:
            return "知识库中没有检索到相关内容。"
        lines = []
        for i, hit in enumerate(hits, start=1):
            lines.append(f"【资料{i}｜{hit['source']}】{hit['content']}")
        return "\n".join(lines)
    except RagUnavailable as exc:
        err = str(exc)
        return f"知识库暂不可用：{exc}"
    finally:
        await _log_tool("search_policy", {"question": question}, started, ok, err)


TOOLS = [query_available_cars, get_car_detail, get_my_orders, get_order_detail,
         get_wallet, search_policy]
