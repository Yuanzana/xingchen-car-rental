from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "car-rental-ai"
    # dev / production；production 下启动时校验内部密钥不得为默认值（与 Java 侧 SecretGuard 对齐）
    app_env: str = "dev"

    # 模型
    deepseek_api_key: str = ""
    deepseek_base_url: str = "https://api.deepseek.com"
    model_name: str = "deepseek-chat"
    model_temperature: float = 0.3

    # 向量化（DeepSeek 无 embedding 接口，用 DashScope）
    dashscope_api_key: str = ""
    embedding_model: str = "text-embedding-v3"

    # 内部鉴权：必须与 Java 侧 app.internal.secret 完全一致
    internal_jwt_secret: str = "internal-service-secret-please-change-32b"
    internal_jwt_aud: str = "ai"
    internal_jwt_alg: str = "HS256"

    # 依赖服务
    java_base_url: str = "http://localhost:8080"
    # 6379 被其它项目的容器占用，本项目 Redis 容器映射在 6380
    # 必须是 db 0：RediSearch 不支持在非 0 库建索引（RedisSaver 依赖）
    redis_url: str = "redis://localhost:6380/0"

    # RAG
    chroma_dir: str = "./data/chroma"
    collection: str = "policy"
    top_k: int = 4
    chunk_size: int = 500
    chunk_overlap: int = 80


@lru_cache
def get_settings() -> Settings:
    return Settings()


settings = get_settings()
