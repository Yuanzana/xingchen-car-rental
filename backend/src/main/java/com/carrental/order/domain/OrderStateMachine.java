package com.carrental.order.domain;

import com.carrental.common.BizException;

import java.util.Map;
import java.util.Set;

/**
 * 订单状态机（docs/01 §10）。
 * 除 0 以外的流转一律拒绝，避免"手改数据库"式状态混乱。
 */
public final class OrderStateMachine {

    public static final int PENDING_PAY = 10;
    public static final int PENDING_PICKUP = 20;
    public static final int RENTING = 30;
    public static final int PENDING_RETURN = 40;
    public static final int FINISHED = 50;
    public static final int CANCELED = 60;
    public static final int REFUNDING = 70;
    public static final int REFUNDED = 80;
    public static final int ABNORMAL = 90;

    private static final Map<Integer, Set<Integer>> ALLOWED = Map.of(
            PENDING_PAY, Set.of(PENDING_PICKUP, CANCELED),
            PENDING_PICKUP, Set.of(RENTING, REFUNDING, ABNORMAL),
            RENTING, Set.of(PENDING_RETURN, ABNORMAL),
            PENDING_RETURN, Set.of(FINISHED, ABNORMAL),
            REFUNDING, Set.of(REFUNDED),
            ABNORMAL, Set.of(FINISHED)
    );

    private OrderStateMachine() {
    }

    public static boolean canTransit(int from, int to) {
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public static void assertTransit(int from, int to) {
        if (!canTransit(from, to)) {
            throw new BizException("订单状态不允许从 " + label(from) + " 流转到 " + label(to));
        }
    }

    public static String label(int status) {
        return switch (status) {
            case PENDING_PAY -> "待支付";
            case PENDING_PICKUP -> "待取车";
            case RENTING -> "租用中";
            case PENDING_RETURN -> "待还车";
            case FINISHED -> "已完成";
            case CANCELED -> "已取消";
            case REFUNDING -> "退款中";
            case REFUNDED -> "已退款";
            case ABNORMAL -> "异常";
            default -> "未知(" + status + ")";
        };
    }
}
