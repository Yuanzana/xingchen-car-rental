package com.carrental.ai.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface AiLogMapper {

    @Insert("""
            INSERT INTO ai_tool_call_log(session_id, user_id, tool_name, args, success, cost_ms, error_msg)
            VALUES(#{sessionId}, #{userId}, #{toolName}, #{args}, #{success}, #{costMs}, #{errorMsg})
            """)
    int insertToolLog(@Param("sessionId") String sessionId,
                      @Param("userId") Long userId,
                      @Param("toolName") String toolName,
                      @Param("args") String args,
                      @Param("success") int success,
                      @Param("costMs") int costMs,
                      @Param("errorMsg") String errorMsg);

    /** 管理端看板：工具命中与失败率 */
    @Select("""
            SELECT tool_name AS toolName, COUNT(*) AS calls,
                   SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END) AS successCount,
                   ROUND(AVG(cost_ms)) AS avgCost
              FROM ai_tool_call_log
             WHERE create_time >= DATE_SUB(NOW(), INTERVAL 7 DAY)
             GROUP BY tool_name ORDER BY calls DESC
            """)
    List<Map<String, Object>> toolStats();

    @Select("""
            SELECT COUNT(*) AS calls,
                   COALESCE(SUM(success = 1), 0) AS successCalls,
                   COALESCE(SUM(success = 0), 0) AS failedCalls
              FROM ai_tool_call_log
            """)
    Map<String, Object> summary();
}
