import asyncio
import time

import jwt
from fastapi.testclient import TestClient

from app import main, rag
from app.config import settings
from app.main import app


def token() -> str:
    return jwt.encode(
        {"sub": "5", "jti": "t_api", "aud": "ai", "exp": int(time.time()) + 60},
        settings.internal_jwt_secret,
        algorithm="HS256",
    )


def test_健康检查() -> None:
    with TestClient(app) as client:
        resp = client.get("/v1/health")
    assert resp.status_code == 200
    assert resp.json()["status"] == "UP"


def test_没有内部令牌不能对话() -> None:
    with TestClient(app) as client:
        resp = client.post("/v1/chat/stream", json={"session_id": "s1", "message": "你好"})
    assert resp.status_code == 401


def test_未配置模型时降级但协议完整() -> None:
    """无 DEEPSEEK_API_KEY 时不报 500，仍按 SSE 协议回 meta/message/done"""
    with TestClient(app) as client:
        resp = client.post(
            "/v1/chat/stream",
            json={"session_id": "s1", "message": "明天上海取车有什么车"},
            headers={"Authorization": f"Bearer {token()}"},
        )
    assert resp.status_code == 200
    body = resp.text
    assert "event: meta" in body
    assert "event: message" in body
    assert "event: done" in body


def test_向量库不可用时删除文档视为成功(monkeypatch) -> None:
    """未配置 embedding Key 时不存在任何向量，删除不能被 503 拦住，否则文档永远删不掉。"""
    def unavailable():
        raise rag.RagUnavailable("未配置 DASHSCOPE_API_KEY，无法生成向量")

    monkeypatch.setattr(rag, "get_store", unavailable)
    assert asyncio.run(main.kb_delete(999999, None)) == {"deleted": 0, "skipped": True}
