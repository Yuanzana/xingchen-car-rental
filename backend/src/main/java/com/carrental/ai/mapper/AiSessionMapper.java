package com.carrental.ai.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

@Mapper
public interface AiSessionMapper {

    @Insert("""
            INSERT IGNORE INTO ai_chat_session(session_id, user_id, title, message_count)
            VALUES(#{sessionId}, #{userId}, #{title}, 0)
            """)
    int ensureSession(@Param("sessionId") String sessionId, @Param("userId") Long userId,
                      @Param("title") String title);

    @Update("""
            UPDATE ai_chat_session SET message_count = message_count + #{delta}, update_time = NOW()
             WHERE session_id = #{sessionId}
            """)
    int addMessageCount(@Param("sessionId") String sessionId, @Param("delta") int delta);

    @Insert("""
            INSERT INTO ai_chat_message(session_id, role, content, tool_name, tokens, elapsed_ms)
            VALUES(#{sessionId}, #{role}, #{content}, #{toolName}, #{tokens}, #{elapsedMs})
            """)
    int insertMessage(@Param("sessionId") String sessionId, @Param("role") String role,
                      @Param("content") String content, @Param("toolName") String toolName,
                      @Param("tokens") int tokens, @Param("elapsedMs") int elapsedMs);

    @Select("""
            SELECT session_id AS sessionId, title, message_count AS messageCount,
                   create_time AS createTime, update_time AS updateTime
              FROM ai_chat_session
             WHERE user_id = #{userId}
             ORDER BY update_time DESC, id DESC
             LIMIT 30
            """)
    List<Map<String, Object>> sessions(@Param("userId") Long userId);

    @Select("""
            SELECT role, content, tool_name AS toolName, tokens, elapsed_ms AS elapsedMs,
                   create_time AS createTime
              FROM ai_chat_message
             WHERE session_id = #{sessionId}
             ORDER BY id ASC
            """)
    List<Map<String, Object>> messages(@Param("sessionId") String sessionId);

    @Select("SELECT id FROM ai_chat_session WHERE session_id = #{sessionId} AND user_id = #{userId}")
    Long ownSession(@Param("sessionId") String sessionId, @Param("userId") Long userId);

    @Delete("DELETE FROM ai_chat_message WHERE session_id = #{sessionId}")
    int deleteMessages(@Param("sessionId") String sessionId);

    @Delete("DELETE FROM ai_chat_session WHERE session_id = #{sessionId}")
    int deleteSession(@Param("sessionId") String sessionId);
}
