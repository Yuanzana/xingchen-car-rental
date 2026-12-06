"""内部 JWT 校验 + 请求级上下文。

user_id 只来自 token 的 sub，工具入参里不出现 user_id（docs/01 §6.5 铁律 1）。
工具通过 contextvar 取 token / user_id，因此模型无法伪造身份。
"""
from contextvars import ContextVar
from dataclasses import dataclass

import jwt
from fastapi import Header, HTTPException

from app.config import settings

current_token: ContextVar[str] = ContextVar("current_token", default="")
current_user_id: ContextVar[int] = ContextVar("current_user_id", default=0)
current_session_id: ContextVar[str] = ContextVar("current_session_id", default="")


@dataclass(frozen=True)
class Claims:
    user_id: int
    trace_id: str


async def require_internal(authorization: str | None = Header(default=None)) -> Claims:
    if not authorization or not authorization.lower().startswith("bearer "):
        raise HTTPException(status_code=401, detail="缺少内部凭证")

    token = authorization.split(" ", 1)[1].strip()
    try:
        payload = jwt.decode(
            token,
            settings.internal_jwt_secret,
            algorithms=[settings.internal_jwt_alg],
            audience=settings.internal_jwt_aud,
        )
    except jwt.PyJWTError as exc:
        raise HTTPException(status_code=401, detail=f"内部凭证无效: {exc}") from exc

    user_id = int(payload["sub"])
    current_token.set(token)
    current_user_id.set(user_id)
    return Claims(user_id=user_id, trace_id=payload.get("jti", ""))
