package com.carrental.admin.service;

import com.carrental.admin.mapper.AdminMapper;
import com.carrental.ai.client.PythonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 知识库向量化：数据库事务提交后再调用 Python，
 * 成功置 status=1，失败置 status=2 并记录原因，避免"库里有、向量库没有"却显示已入库。
 */
@Component
public class KbRebuildListener {

    private static final Logger log = LoggerFactory.getLogger(KbRebuildListener.class);

    private final AdminMapper adminMapper;
    private final PythonClient pythonClient;

    public KbRebuildListener(AdminMapper adminMapper, PythonClient pythonClient) {
        this.adminMapper = adminMapper;
        this.pythonClient = pythonClient;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRebuild(KbRebuildEvent event) {
        try {
            pythonClient.rebuild(event.adminUserId());
            adminMapper.updateKbStatus(event.docId(), 1, null);
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "向量化失败" : e.getMessage();
            log.warn("知识库向量化失败 docId={}: {}", event.docId(), msg);
            adminMapper.updateKbStatus(event.docId(), 2, msg.length() > 480 ? msg.substring(0, 480) : msg);
        }
    }
}
