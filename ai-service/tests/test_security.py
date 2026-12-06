import asyncio
import time

import jwt
import pytest
from fastapi import HTTPException

from app.config import settings
from app.security import require_internal


def make_token(aud: str = "ai", ttl: int = 60, sub: str = "5") -> str:
    return jwt.encode(
        {"sub": sub, "jti": "t_test", "aud": aud, "exp": int(time.time()) + ttl},
        settings.internal_jwt_secret,
        algorithm="HS256",
    )


def test_合法内部令牌() -> None:
    claims = asyncio.run(require_internal(f"Bearer {make_token()}"))
    assert claims.user_id == 5
    assert claims.trace_id == "t_test"


def test_受众不匹配则拒绝() -> None:
    with pytest.raises(HTTPException) as exc:
        asyncio.run(require_internal(f"Bearer {make_token(aud='web')}"))
    assert exc.value.status_code == 401


def test_过期令牌拒绝() -> None:
    with pytest.raises(HTTPException):
        asyncio.run(require_internal(f"Bearer {make_token(ttl=-5)}"))


def test_缺少请求头拒绝() -> None:
    with pytest.raises(HTTPException):
        asyncio.run(require_internal(None))
