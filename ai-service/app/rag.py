"""RAG：Chroma + DashScope Embedding。

注意（docs/04 §7）：Chroma 的 similarity_search_with_score 返回的是**距离**（越小越近），
不是相似度。阈值不要照抄"0.55"。
"""
import logging

from app.config import settings

log = logging.getLogger(__name__)

_store = None
MAX_DISTANCE = 1.6


class RagUnavailable(RuntimeError):
    """向量库不可用：未安装依赖 / 未配置 embedding key"""


def _build_store():
    if not settings.dashscope_api_key:
        raise RagUnavailable("未配置 DASHSCOPE_API_KEY，无法生成向量")
    try:
        from langchain_chroma import Chroma
        from langchain_community.embeddings import DashScopeEmbeddings
    except ImportError as exc:
        raise RagUnavailable("未安装 langchain-chroma / langchain-community") from exc

    embeddings = DashScopeEmbeddings(
        model=settings.embedding_model,
        dashscope_api_key=settings.dashscope_api_key,
    )
    return Chroma(
        collection_name=settings.collection,
        persist_directory=settings.chroma_dir,
        embedding_function=embeddings,
    )


def get_store():
    global _store
    if _store is None:
        _store = _build_store()
    return _store


def reset_store():
    global _store
    _store = None


def search(question: str, k: int = 4) -> list[dict]:
    store = get_store()
    hits = store.similarity_search_with_score(question, k=k)
    results: list[dict] = []
    for doc, distance in hits:
        distance = float(distance)
        if distance > MAX_DISTANCE:
            continue
        results.append({
            "content": doc.page_content[:400],
            "source": doc.metadata.get("title", "未知来源"),
            "distance": round(distance, 4),
        })
    return results


def _splitter():
    from langchain_text_splitters import RecursiveCharacterTextSplitter
    return RecursiveCharacterTextSplitter(
        chunk_size=settings.chunk_size,
        chunk_overlap=settings.chunk_overlap,
        separators=["\n## ", "\n### ", "\n\n", "\n", "。", ""],
    )


def ingest(doc_id: int, title: str, content: str, version: str = "v1") -> int:
    """切分并写入向量库，返回分块数"""
    store = get_store()
    docs = _splitter().create_documents(
        [content],
        metadatas=[{"doc_id": doc_id, "title": title, "version": version}],
    )
    ids = [f"{doc_id}-{i}" for i in range(len(docs))]
    store.add_documents(docs, ids=ids)
    return len(docs)


def rebuild(chunks: list[dict]) -> int:
    """用 Java 侧 ai_kb_chunk 的全量分块重建索引（向量库是可丢弃的派生数据）"""
    global _store
    store = get_store()
    try:
        store.delete_collection()
    except Exception as exc:  # 集合不存在时忽略
        log.warning("清空 collection 失败（可忽略）: %s", exc)
    _store = None
    store = get_store()

    if not chunks:
        return 0

    from langchain_core.documents import Document

    docs = [
        Document(page_content=c["content"],
                 metadata={"doc_id": c["docId"], "title": c.get("title", ""),
                           "version": c.get("version", "v1")})
        for c in chunks if c.get("content")
    ]
    ids = [f"{c['docId']}-{c['chunkIndex']}" for c in chunks if c.get("content")]
    store.add_documents(docs, ids=ids)
    return len(docs)
