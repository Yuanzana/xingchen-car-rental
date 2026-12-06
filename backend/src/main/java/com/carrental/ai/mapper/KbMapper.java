package com.carrental.ai.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface KbMapper {

    /**
     * 向量库的唯一真源：AI 服务重建索引时从这里拉全量分块。
     * 必须包含 status=0（待向量化）的文档：新建 / 重建的文档在触发重建时就是 0，
     * 之前只取 status=1 会导致"被重建的文档本身没进向量库，随后却被标成已入库"（R-26）。
     * status=2（上次向量化失败）的文档由管理端手动重建时先置 0，再被这里带出来重试。
     */
    @Select("""
            SELECT c.id AS chunkId, c.doc_id AS docId, c.chunk_index AS chunkIndex,
                   c.content, d.title, d.version
              FROM ai_kb_chunk c
              JOIN ai_kb_doc d ON d.id = c.doc_id
             WHERE d.status IN (0, 1)
             ORDER BY c.doc_id ASC, c.chunk_index ASC
            """)
    List<Map<String, Object>> allChunks();
}
