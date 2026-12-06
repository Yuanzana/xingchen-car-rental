package com.carrental.admin.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

@Mapper
public interface AdminMapper {

    // ---------------- 看板 ----------------

    @Select("""
            SELECT
              (SELECT COUNT(*) FROM sys_user WHERE deleted = 0) AS userCount,
              (SELECT COUNT(*) FROM car WHERE deleted = 0) AS carCount,
              (SELECT COUNT(*) FROM rental_order) AS orderCount,
              (SELECT COALESCE(SUM(total_amount), 0) FROM rental_order WHERE status IN (20,30,40,50)) AS gmv,
              (SELECT COUNT(*) FROM merchant WHERE deleted = 0 AND audit_status = 0) AS pendingMerchants,
              (SELECT COUNT(*) FROM car WHERE deleted = 0 AND audit_status = 0) AS pendingCars,
              (SELECT COUNT(*) FROM rental_order WHERE DATE(create_time) = CURDATE()) AS todayOrders
            """)
    Map<String, Object> overview();

    @Select("""
            SELECT DATE(create_time) AS bizDate, COUNT(*) AS orders,
                   COALESCE(SUM(CASE WHEN status IN (20,30,40,50) THEN total_amount ELSE 0 END), 0) AS revenue
              FROM rental_order
             WHERE create_time >= DATE_SUB(CURDATE(), INTERVAL #{days} DAY)
             GROUP BY DATE(create_time)
             ORDER BY bizDate ASC
            """)
    List<Map<String, Object>> trend(@Param("days") int days);

    @Select("SELECT category, COUNT(*) AS total FROM car WHERE deleted = 0 GROUP BY category ORDER BY category")
    List<Map<String, Object>> category();

    @Select("SELECT city_code AS cityCode, COUNT(*) AS total FROM car WHERE deleted = 0 GROUP BY city_code ORDER BY total DESC")
    List<Map<String, Object>> city();

    // ---------------- 车商审核 ----------------

    @Select("""
            <script>
            SELECT m.id, m.user_id AS userId, m.name, m.license_no AS licenseNo, m.license_img AS licenseImg,
                   m.legal_person AS legalPerson, m.contact_phone AS contactPhone, m.city_code AS cityCode,
                   m.address, m.intro, m.audit_status AS auditStatus, m.audit_remark AS auditRemark,
                   m.status, m.create_time AS createTime, u.username, u.nickname, u.phone
              FROM merchant m JOIN sys_user u ON u.id = m.user_id
             WHERE m.deleted = 0
            <if test="auditStatus != null"> AND m.audit_status = #{auditStatus} </if>
             ORDER BY m.id DESC
            </script>
            """)
    IPage<Map<String, Object>> merchants(Page<?> page, @Param("auditStatus") Integer auditStatus);

    @Select("SELECT user_id AS userId FROM merchant WHERE id = #{id} AND deleted = 0")
    Long merchantUserId(@Param("id") Long id);

    @Update("UPDATE merchant SET audit_status = #{status}, audit_remark = #{remark} WHERE id = #{id} AND deleted = 0")
    int auditMerchant(@Param("id") Long id, @Param("status") Integer status, @Param("remark") String remark);

    /**
     * 通过审核即升级为车商。旧 token 里的角色声明仍是 CUSTOMER，路由与 /api/merchant/** 都认 token 里的角色，
     * 所以同时递增 token_version 让旧 token 失效，用户重新登录后才能进入车商端。
     * 仅对当前不是车商的用户生效，重复审核已通过的车商不会把人踢下线。
     */
    @Update("""
            UPDATE sys_user SET role = 'MERCHANT', token_version = token_version + 1
             WHERE id = #{userId} AND role <> 'MERCHANT'
            """)
    int promoteToMerchant(@Param("userId") Long userId);

    @Update("""
            UPDATE sys_user SET role = 'CUSTOMER', token_version = token_version + 1
             WHERE id = #{userId} AND role = 'MERCHANT'
            """)
    int demoteToCustomer(@Param("userId") Long userId);

    /** 车商名下进行中的订单数（待取车 / 租用中 / 待还车）：驳回前必须为 0，否则订单无人可核销 */
    @Select("SELECT COUNT(*) FROM rental_order WHERE merchant_id = #{merchantId} AND status IN (20, 30, 40)")
    long countActiveOrders(@Param("merchantId") Long merchantId);

    /** 驳回时车辆置为"审核驳回"而不是"待审核"，否则会出现在管理员的待审核列表里造成误审 */
    @Update("UPDATE car SET status = 0, audit_status = 2, audit_remark = '车商资质已驳回' WHERE merchant_id = #{merchantId} AND deleted = 0")
    int offlineCarsOfMerchant(@Param("merchantId") Long merchantId);

    // ---------------- 车辆审核 ----------------

    @Select("""
            <script>
            SELECT c.id, c.title, c.merchant_id AS merchantId, m.name AS merchantName,
                   c.city_code AS cityCode, c.category, c.day_price AS dayPrice, c.deposit,
                   c.status, c.audit_status AS auditStatus, c.audit_remark AS auditRemark,
                   c.create_time AS createTime
              FROM car c LEFT JOIN merchant m ON m.id = c.merchant_id
             WHERE c.deleted = 0
            <if test="auditStatus != null"> AND c.audit_status = #{auditStatus} </if>
            <if test="keyword != null and keyword != ''">
               AND (c.title LIKE CONCAT('%', #{keyword}, '%') OR m.name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
             ORDER BY c.id DESC
            </script>
            """)
    IPage<Map<String, Object>> cars(Page<?> page, @Param("auditStatus") Integer auditStatus,
                                    @Param("keyword") String keyword);

    @Update("UPDATE car SET audit_status = #{status}, audit_remark = #{remark}, status = #{carStatus} WHERE id = #{id} AND deleted = 0")
    int auditCar(@Param("id") Long id, @Param("status") Integer status,
                 @Param("remark") String remark, @Param("carStatus") Integer carStatus);

    // ---------------- 订单监管 ----------------

    @Select("""
            <script>
            SELECT o.order_no AS orderNo, o.car_title AS carTitle, o.start_time AS startTime,
                   o.end_time AS endTime, o.total_amount AS totalAmount, o.deposit_amount AS depositAmount,
                   o.status, o.create_time AS createTime, o.cancel_reason AS cancelReason,
                   u.nickname AS userName, u.phone AS userPhone,
                   m.name AS merchantName
              FROM rental_order o
              JOIN sys_user u ON u.id = o.user_id
              LEFT JOIN merchant m ON m.id = o.merchant_id
             WHERE 1 = 1
            <if test="status != null"> AND o.status = #{status} </if>
            <if test="keyword != null and keyword != ''">
               AND (o.order_no LIKE CONCAT('%', #{keyword}, '%')
                    OR o.car_title LIKE CONCAT('%', #{keyword}, '%')
                    OR u.nickname LIKE CONCAT('%', #{keyword}, '%'))
            </if>
             ORDER BY o.id DESC
            </script>
            """)
    IPage<Map<String, Object>> orders(Page<?> page, @Param("status") Integer status,
                                      @Param("keyword") String keyword);

    // ---------------- 用户管理 ----------------

    @Select("""
            <script>
            SELECT id, username, nickname, phone, role, status, auth_status AS authStatus,
                   create_time AS createTime
              FROM sys_user
             WHERE deleted = 0
            <if test="role != null and role != ''"> AND role = #{role} </if>
            <if test="keyword != null and keyword != ''">
               AND (username LIKE CONCAT('%', #{keyword}, '%') OR nickname LIKE CONCAT('%', #{keyword}, '%'))
            </if>
             ORDER BY id ASC
            </script>
            """)
    IPage<Map<String, Object>> users(Page<?> page, @Param("role") String role,
                                     @Param("keyword") String keyword);

    @Update("""
            UPDATE sys_user SET status = #{status}, token_version = token_version + 1
             WHERE id = #{id} AND role <> 'ADMIN'
            """)
    int updateUserStatus(@Param("id") Long id, @Param("status") Integer status);

    @Update("""
            UPDATE sys_user SET password = #{password}, token_version = token_version + 1
             WHERE id = #{id} AND role <> 'ADMIN'
            """)
    int resetPassword(@Param("id") Long id, @Param("password") String password);

    // ---------------- 知识库 ----------------

    @Select("""
            SELECT id, title, category, chunk_count AS chunkCount, version, status,
                   embed_error AS embedError, create_time AS createTime, update_time AS updateTime
              FROM ai_kb_doc ORDER BY id DESC
            """)
    IPage<Map<String, Object>> kbDocs(Page<?> page);

    @Select("SELECT id, title, category, content, version, status FROM ai_kb_doc WHERE id = #{id}")
    Map<String, Object> kbDoc(@Param("id") Long id);

    @Insert("""
            INSERT INTO ai_kb_doc(title, category, content, chunk_count, version, status)
            VALUES(#{title}, #{category}, #{content}, 0, #{version}, 0)
            """)
    int insertKbDoc(@Param("title") String title, @Param("category") String category,
                    @Param("content") String content, @Param("version") String version);

    @Select("SELECT LAST_INSERT_ID()")
    Long lastInsertId();

    @Update("UPDATE ai_kb_doc SET chunk_count = #{chunkCount}, status = #{status} WHERE id = #{id}")
    int updateKbDoc(@Param("id") Long id, @Param("chunkCount") int chunkCount, @Param("status") int status);

    @Update("""
            UPDATE ai_kb_doc SET status = #{status}, embed_error = #{error}
             WHERE id = #{id}
            """)
    int updateKbStatus(@Param("id") Long id, @Param("status") int status,
                       @Param("error") String error);

    @Delete("DELETE FROM ai_kb_doc WHERE id = #{id}")
    int deleteKbDoc(@Param("id") Long id);

    @Delete("DELETE FROM ai_kb_chunk WHERE doc_id = #{docId}")
    int deleteKbChunks(@Param("docId") Long docId);

    @Insert("""
            <script>
            INSERT INTO ai_kb_chunk(doc_id, chunk_index, content, token_count)
            VALUES
            <foreach collection="chunks" item="c" separator=",">
              (#{c.docId}, #{c.chunkIndex}, #{c.content}, #{c.tokenCount})
            </foreach>
            </script>
            """)
    int insertKbChunks(@Param("chunks") List<Map<String, Object>> chunks);

    // ---------------- 系统配置 ----------------

    @Select("""
            SELECT config_key AS configKey,
                   CASE WHEN encrypted = 1 THEN '' ELSE config_value END AS configValue,
                   encrypted, remark
              FROM sys_config ORDER BY id ASC
            """)
    List<Map<String, Object>> configs();

    @Update("UPDATE sys_config SET config_value = #{value} WHERE config_key = #{key}")
    int updateConfig(@Param("key") String key, @Param("value") String value);

    // ---------------- 网点 ----------------

    @Select("""
            SELECT s.id, s.merchant_id AS merchantId, s.name, s.city_code AS cityCode, s.address,
                   s.lng, s.lat, s.phone, s.open_time AS openTime, s.close_time AS closeTime,
                   s.support_return AS supportReturn, s.status, m.name AS merchantName
              FROM store s LEFT JOIN merchant m ON m.id = s.merchant_id
             ORDER BY s.id DESC
            """)
    IPage<Map<String, Object>> stores(Page<?> page);

    @Insert("""
            INSERT INTO store(merchant_id, name, city_code, address, lng, lat, phone,
                              open_time, close_time, support_return, status)
            VALUES(#{merchantId}, #{name}, #{cityCode}, #{address}, #{lng}, #{lat}, #{phone},
                   #{openTime}, #{closeTime}, #{supportReturn}, 1)
            """)
    int insertStore(@Param("merchantId") Long merchantId, @Param("name") String name,
                    @Param("cityCode") String cityCode, @Param("address") String address,
                    @Param("lng") java.math.BigDecimal lng, @Param("lat") java.math.BigDecimal lat,
                    @Param("phone") String phone, @Param("openTime") String openTime,
                    @Param("closeTime") String closeTime, @Param("supportReturn") Integer supportReturn);

    @Update("""
            UPDATE store SET name = #{name}, city_code = #{cityCode}, address = #{address},
                   lng = #{lng}, lat = #{lat}, phone = #{phone}, open_time = #{openTime},
                   close_time = #{closeTime}, support_return = #{supportReturn}, status = #{status}
             WHERE id = #{id}
            """)
    int updateStore(@Param("id") Long id, @Param("name") String name,
                    @Param("cityCode") String cityCode, @Param("address") String address,
                    @Param("lng") java.math.BigDecimal lng, @Param("lat") java.math.BigDecimal lat,
                    @Param("phone") String phone, @Param("openTime") String openTime,
                    @Param("closeTime") String closeTime, @Param("supportReturn") Integer supportReturn,
                    @Param("status") Integer status);
}
