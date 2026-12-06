package com.carrental.task;

import com.carrental.order.entity.RentalOrder;
import com.carrental.order.mapper.OrderMapper;
import com.carrental.order.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/** 超时未支付自动关单：释放日历占用，避免"幽灵锁"把车锁死 */
@Component
public class OrderTimeoutTask {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutTask.class);
    private static final int TIMEOUT_MINUTES = 30;

    private final OrderMapper orderMapper;
    private final OrderService orderService;

    public OrderTimeoutTask(OrderMapper orderMapper, OrderService orderService) {
        this.orderMapper = orderMapper;
        this.orderService = orderService;
    }

    @Scheduled(fixedDelay = 300_000L, initialDelay = 60_000L)
    public void closeTimeoutOrders() {
        LocalDateTime before = LocalDateTime.now().minusMinutes(TIMEOUT_MINUTES);
        List<RentalOrder> list = orderMapper.findTimeoutUnpaid(before);
        if (list.isEmpty()) {
            return;
        }
        int closed = 0;
        for (RentalOrder order : list) {
            try {
                orderService.closeTimeout(order);
                closed++;
            } catch (Exception e) {
                log.warn("关闭超时订单失败 orderNo={}", order.getOrderNo(), e);
            }
        }
        log.info("超时订单清理完成，关闭 {} 单", closed);
    }
}
