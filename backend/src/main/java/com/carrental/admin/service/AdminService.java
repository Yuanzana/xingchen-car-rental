package com.carrental.admin.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.carrental.admin.mapper.AdminMapper;
import com.carrental.ai.client.PythonClient;
import com.carrental.ai.mapper.AiLogMapper;
import com.carrental.common.BizException;
import com.carrental.common.PageResult;
import com.carrental.order.service.OrderService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdminService {

    private static final int CHUNK_SIZE = 500;
    private static final int CHUNK_OVERLAP = 80;

    private final AdminMapper adminMapper;
    private final AiLogMapper aiLogMapper;
    private final OrderService orderService;
    private final PythonClient pythonClient;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;

    public AdminService(AdminMapper adminMapper, AiLogMapper aiLogMapper, OrderService orderService,
                        PythonClient pythonClient, PasswordEncoder passwordEncoder,
                        ApplicationEventPublisher eventPublisher) {
        this.adminMapper = adminMapper;
        this.aiLogMapper = aiLogMapper;
        this.orderService = orderService;
        this.pythonClient = pythonClient;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
    }

    public Map<String, Object> overview() {
        return adminMapper.overview();
    }

    public List<Map<String, Object>> trend(int days) {
        return adminMapper.trend(Math.min(Math.max(days, 1), 90));
    }

    public List<Map<String, Object>> category() {
        return adminMapper.category();
    }

    public List<Map<String, Object>> city() {
        return adminMapper.city();
    }

    public Map<String, Object> aiDashboard() {
        Map<String, Object> data = new HashMap<>();
        data.put("summary", aiLogMapper.summary());
        data.put("tools", aiLogMapper.toolStats());
        return data;
    }

    public PageResult<Map<String, Object>> merchants(int page, int size, Integer auditStatus) {
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        IPage<Map<String, Object>> result = adminMapper.merchants(p, auditStatus);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    @Transactional
    public void auditMerchant(Long id, Integer status, String remark) {
        if (status == null || (status != 1 && status != 2)) {
            throw new BizException("审核结果只能是 1通过 / 2驳回");
        }
        Long userId = adminMapper.merchantUserId(id);
        if (userId == null) {
            throw new BizException("车商不存在");
        }
        if (status == 2 && adminMapper.countActiveOrders(id) > 0) {
            // 驳回会把角色回收为 CUSTOMER，车商端随即无法取车 / 还车核销，押金也会卡住（R-08）
            throw new BizException("该车商名下仍有进行中的订单，请先在「订单监管」处理完毕再驳回");
        }
        adminMapper.auditMerchant(id, status, remark);
        if (status == 1) {
            adminMapper.promoteToMerchant(userId);
        } else {
            // 驳回已通过的车商：回收角色并下架其车辆，避免继续接单
            adminMapper.demoteToCustomer(userId);
            adminMapper.offlineCarsOfMerchant(id);
        }
    }

    public PageResult<Map<String, Object>> cars(int page, int size, Integer auditStatus, String keyword) {
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        IPage<Map<String, Object>> result = adminMapper.cars(p, auditStatus, keyword);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    @Transactional
    public void auditCar(Long id, Integer status, String remark) {
        if (status == null || (status != 1 && status != 2)) {
            throw new BizException("审核结果只能是 1通过 / 2驳回");
        }
        if (adminMapper.auditCar(id, status, remark, status == 1 ? 1 : 0) == 0) {
            throw new BizException("车辆不存在");
        }
    }

    public PageResult<Map<String, Object>> orders(int page, int size, Integer status, String keyword) {
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        IPage<Map<String, Object>> result = adminMapper.orders(p, status, keyword);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> refund(String orderNo, String reason) {
        return orderService.adminRefund(orderNo, reason);
    }

    public PageResult<Map<String, Object>> users(int page, int size, String role, String keyword) {
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        IPage<Map<String, Object>> result = adminMapper.users(p, role, keyword);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    @Transactional
    public void updateUserStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("用户状态只能是 0禁用 / 1正常");
        }
        if (adminMapper.updateUserStatus(id, status) == 0) {
            throw new BizException("用户不存在或管理员账号不可禁用");
        }
    }

    @Transactional
    /**
     * 管理员重置密码：留空时生成随机密码并在响应里返回一次，不再回落到公开的 123456（R-10）。
     * 返回 {password, generated}，前端据此提示"请复制并告知用户"。
     */
    public Map<String, Object> resetPassword(Long id, String password) {
        boolean generated = password == null || password.isBlank();
        String raw = generated ? randomPassword(10) : password;
        if (raw.length() < 6) {
            throw new BizException("密码至少 6 位");
        }
        if (adminMapper.resetPassword(id, passwordEncoder.encode(raw)) == 0) {
            throw new BizException("用户不存在或管理员账号不可重置");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("password", raw);
        data.put("generated", generated);
        return data;
    }

    private static final String PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();

    private String randomPassword(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(PASSWORD_CHARS.charAt(RANDOM.nextInt(PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }

    public PageResult<Map<String, Object>> kbDocs(int page, int size) {
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100));
        IPage<Map<String, Object>> result = adminMapper.kbDocs(p);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    /** 新建知识库文档：Java 负责切分与存储，提交后异步向量化 */
    @Transactional
    public Map<String, Object> createKbDoc(String title, String category, String content,
                                           String version, Long adminUserId) {
        if (title == null || title.isBlank()) {
            throw new BizException("文档标题不能为空");
        }
        if (content == null || content.isBlank()) {
            throw new BizException("文档内容不能为空");
        }
        String v = version == null || version.isBlank() ? "v1" : version;
        adminMapper.insertKbDoc(title.trim(), category, content, v);
        Long docId = adminMapper.lastInsertId();
        int chunks = saveChunks(docId, content);
        adminMapper.updateKbDoc(docId, chunks, 0);
        eventPublisher.publishEvent(new KbRebuildEvent(docId, adminUserId));

        Map<String, Object> data = new HashMap<>();
        data.put("docId", docId);
        data.put("chunks", chunks);
        data.put("embedded", false);
        data.put("async", true);
        return data;
    }

    @Transactional
    public Map<String, Object> rebuildKbDoc(Long docId, Long adminUserId) {
        Map<String, Object> doc = adminMapper.kbDoc(docId);
        if (doc == null) {
            throw new BizException("文档不存在");
        }
        Object content = doc.get("content");
        if (content == null || String.valueOf(content).isBlank()) {
            throw new BizException("文档内容为空，无法重建");
        }
        int chunks = saveChunks(docId, String.valueOf(content));
        adminMapper.updateKbDoc(docId, chunks, 0);
        eventPublisher.publishEvent(new KbRebuildEvent(docId, adminUserId));

        Map<String, Object> data = new HashMap<>();
        data.put("docId", docId);
        data.put("chunks", chunks);
        data.put("async", true);
        return data;
    }

    /** 删除：先清理向量库，成功后再删数据库，避免向量成为孤儿被检索到 */
    @Transactional
    public Map<String, Object> deleteKbDoc(Long docId, Long adminUserId) {
        if (adminMapper.kbDoc(docId) == null) {
            throw new BizException("文档不存在");
        }
        try {
            pythonClient.deleteDoc(adminUserId, docId);
        } catch (Exception e) {
            throw new BizException("向量库清理失败，文档未删除：" + e.getMessage());
        }
        adminMapper.deleteKbChunks(docId);
        adminMapper.deleteKbDoc(docId);

        Map<String, Object> data = new HashMap<>();
        data.put("deleted", 1);
        data.put("vectorDeleted", true);
        return data;
    }

    public Map<String, Object> searchTest(Long adminUserId, String question, int topK) {
        if (question == null || question.isBlank()) {
            throw new BizException("请输入测试问题");
        }
        return pythonClient.searchTest(adminUserId, question, Math.min(Math.max(topK, 1), 10));
    }

    public List<Map<String, Object>> configs() {
        return adminMapper.configs();
    }

    @Transactional
    public void updateConfig(String key, String value) {
        if (key == null || key.isBlank()) {
            throw new BizException("配置键不能为空");
        }
        if (adminMapper.updateConfig(key, value) == 0) {
            throw new BizException("配置项不存在");
        }
    }

    public PageResult<Map<String, Object>> stores(int page, int size) {
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100));
        IPage<Map<String, Object>> result = adminMapper.stores(p);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    @Transactional
    public void createStore(Long merchantId, String name, String cityCode, String address,
                            BigDecimal lng, BigDecimal lat, String phone,
                            String openTime, String closeTime, Integer supportReturn) {
        validateStore(merchantId, name, cityCode);
        adminMapper.insertStore(merchantId, name, cityCode, address, lng, lat, phone,
                openTime == null ? "08:00" : openTime,
                closeTime == null ? "20:00" : closeTime,
                supportReturn == null ? 1 : supportReturn);
    }

    @Transactional
    public void updateStore(Long id, String name, String cityCode, String address,
                            BigDecimal lng, BigDecimal lat, String phone,
                            String openTime, String closeTime, Integer supportReturn, Integer status) {
        if (name == null || name.isBlank() || cityCode == null || cityCode.isBlank()) {
            throw new BizException("网点名称与城市不能为空");
        }
        if (adminMapper.updateStore(id, name, cityCode, address, lng, lat, phone,
                openTime, closeTime, supportReturn, status == null ? 1 : status) == 0) {
            throw new BizException("网点不存在");
        }
    }

    private void validateStore(Long merchantId, String name, String cityCode) {
        if (merchantId == null || name == null || name.isBlank() || cityCode == null || cityCode.isBlank()) {
            throw new BizException("车商、网点名称与城市不能为空");
        }
    }

    /** 按段落/句号切分，块间保留 80 字重叠，避免语义被截断 */
    private int saveChunks(Long docId, String content) {
        adminMapper.deleteKbChunks(docId);
        List<Map<String, Object>> chunks = split(docId, content);
        if (!chunks.isEmpty()) {
            adminMapper.insertKbChunks(chunks);
        }
        return chunks.size();
    }

    private List<Map<String, Object>> split(Long docId, String content) {
        List<Map<String, Object>> chunks = new ArrayList<>();
        String text = content.replace("\r\n", "\n").trim();
        int index = 0;
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + CHUNK_SIZE, text.length());
            if (end < text.length()) {
                int line = text.lastIndexOf('\n', end);
                int dot = text.lastIndexOf('。', end);
                int cut = Math.max(line, dot);
                if (cut > start + CHUNK_SIZE / 2) {
                    end = cut + 1;
                }
            }
            String part = text.substring(start, end).trim();
            if (!part.isEmpty()) {
                Map<String, Object> chunk = new HashMap<>();
                chunk.put("docId", docId);
                chunk.put("chunkIndex", index++);
                chunk.put("content", part);
                chunk.put("tokenCount", Math.max(1, part.length() / 2));
                chunks.add(chunk);
            }
            if (end >= text.length()) {
                break;
            }
            start = Math.max(end - CHUNK_OVERLAP, start + 1);
        }
        return chunks;
    }
}
