package com.carrental.admin.service;

/** 知识库向量化事件：事务提交后异步触发，避免远程调用阻塞数据库事务。 */
public record KbRebuildEvent(Long docId, Long adminUserId) {
}
