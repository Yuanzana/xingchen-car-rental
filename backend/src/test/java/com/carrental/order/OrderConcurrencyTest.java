package com.carrental.order;

import com.carrental.common.BizException;
import com.carrental.order.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 交易并发、越权与计价规则的集成测试（真实 MySQL）。
 * 无 Docker 环境自动跳过；Docker 可用时验证 P0-1、P1-1 的修复，
 * 以及日历单日价计价、改期后合同作废、未支付订单上限。
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class OrderConcurrencyTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("car_rental")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.sql.init.mode", () -> "always");
        registry.add("spring.sql.init.schema-locations", () -> "file:../sql/schema.sql");
        // 测试不依赖真实 Redis：限流/缓存均为 fail-open
        registry.add("spring.data.redis.port", () -> "6399");
    }

    private static final long USER_A = 99001L;
    private static final long USER_B = 99002L;

    @Autowired
    private OrderService orderService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        // 通过 OrderService 创建的订单使用真实订单号，按用户清理（含合同、资金操作、状态日志）
        jdbc.update("DELETE c FROM contract c JOIN rental_order o ON o.id = c.order_id WHERE o.user_id IN (?, ?)", USER_A, USER_B);
        jdbc.update("DELETE m FROM order_money_op m JOIN rental_order o ON o.id = m.order_id WHERE o.user_id IN (?, ?)", USER_A, USER_B);
        jdbc.update("DELETE l FROM order_status_log l JOIN rental_order o ON o.id = l.order_id WHERE o.user_id IN (?, ?)", USER_A, USER_B);
        jdbc.update("DELETE FROM rental_order WHERE user_id IN (?, ?)", USER_A, USER_B);
        jdbc.update("DELETE FROM order_money_op WHERE order_id IN (SELECT id FROM rental_order WHERE order_no LIKE 'IT%')");
        jdbc.update("DELETE FROM order_status_log WHERE order_id IN (SELECT id FROM rental_order WHERE order_no LIKE 'IT%')");
        jdbc.update("DELETE FROM rental_order WHERE order_no LIKE 'IT%'");
        jdbc.update("DELETE FROM wallet_flow WHERE user_id IN (?, ?)", USER_A, USER_B);
        jdbc.update("DELETE FROM wallet WHERE user_id IN (?, ?)", USER_A, USER_B);
        jdbc.update("DELETE FROM sys_user WHERE id IN (?, ?)", USER_A, USER_B);

        jdbc.update("INSERT INTO sys_user(id, username, password, role, status, token_version) VALUES (?, ?, 'x', 'CUSTOMER', 1, 0)", USER_A, "it_user_a");
        jdbc.update("INSERT INTO sys_user(id, username, password, role, status, token_version) VALUES (?, ?, 'x', 'CUSTOMER', 1, 0)", USER_B, "it_user_b");
        jdbc.update("INSERT INTO wallet(user_id, balance, frozen) VALUES (?, 10000, 0)", USER_A);
        jdbc.update("INSERT INTO wallet(user_id, balance, frozen) VALUES (?, 10000, 0)", USER_B);
    }

    private void insertOrder(String orderNo, long userId, int status) {
        jdbc.update("""
                INSERT INTO rental_order(order_no, user_id, merchant_id, car_id, store_id,
                        start_time, end_time, rent_days, day_price, rent_amount, insurance_amount,
                        one_way_fee, total_amount, deposit_amount, status)
                VALUES (?, ?, 1, 1, 1, NOW(), DATE_ADD(NOW(), INTERVAL 2 DAY), 2, 100, 200, 0,
                        0, 300, 500, ?)
                """, orderNo, userId, status);
    }

    @Test
    void 并发支付同一订单只扣一次款() throws Exception {
        insertOrder("IT_PAY_1", USER_A, 10);
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    go.await(5, TimeUnit.SECONDS);
                    orderService.pay(USER_A, "IT_PAY_1", 1);
                    success.incrementAndGet();
                } catch (Exception ignored) {
                    // 只有一个线程应成功
                }
            }));
        }
        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        for (Future<?> f : futures) {
            f.get(20, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertEquals(1, success.get(), "并发支付只能成功一次");
        Integer balance = jdbc.queryForObject("SELECT balance FROM wallet WHERE user_id = ?", Integer.class, USER_A);
        Integer frozen = jdbc.queryForObject("SELECT frozen FROM wallet WHERE user_id = ?", Integer.class, USER_A);
        assertEquals(9200, balance, "租金只扣一次");
        assertEquals(500, frozen, "押金只冻结一次");

        Integer flows = jdbc.queryForObject("""
                SELECT COUNT(*) FROM wallet_flow WHERE user_id = ? AND biz_id =
                  (SELECT id FROM rental_order WHERE order_no = 'IT_PAY_1')
                """, Integer.class, USER_A);
        assertEquals(2, flows, "支付 + 冻结两条流水，不重复");
    }

    @Test
    void 跨用户读取订单统一提示不存在() {
        insertOrder("IT_OWN_1", USER_A, 20);
        assertThrows(BizException.class, () -> orderService.detail(USER_B, "IT_OWN_1"));
    }

    @Test
    void 并发取消待取车订单只退款一次() throws Exception {
        insertOrder("IT_CANCEL_1", USER_A, 20);
        // 模拟已支付冻结
        // 支付后余额 = 10000 - 租金 300 - 冻结押金 500
        jdbc.update("UPDATE wallet SET balance = 9200, frozen = 500 WHERE user_id = ?", USER_A);

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    go.await(5, TimeUnit.SECONDS);
                    orderService.cancel(USER_A, "IT_CANCEL_1", "测试取消");
                    success.incrementAndGet();
                } catch (Exception ignored) {
                    // 只允许一次
                }
            }));
        }
        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        for (Future<?> f : futures) {
            f.get(20, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertTrue(success.get() <= 1, "取消操作最多成功一次");
        Integer balance = jdbc.queryForObject("SELECT balance FROM wallet WHERE user_id = ?", Integer.class, USER_A);
        Integer frozen = jdbc.queryForObject("SELECT frozen FROM wallet WHERE user_id = ?", Integer.class, USER_A);
        assertEquals(10000, balance, "租金与押金只退回一次");
        assertEquals(0, frozen, "押金只解冻一次");
    }

    /** 在 1 号车（日租金 399）上创建一个未支付订单，返回订单号 */
    private String createUnpaid(int daysFromNow, int durationDays) {
        LocalDateTime start = LocalDate.now().plusDays(daysFromNow).atTime(10, 0);
        return (String) orderService.create(USER_A,
                new OrderService.CreateCmd(1L, start, start.plusDays(durationDays), null, null)).get("orderNo");
    }

    @Test
    void 日历单日价参与计价() {
        // 两天里第一天在日历里设了 199 的单日价，第二天没有设置：租金 = 199 + 399
        LocalDate first = LocalDate.now().plusDays(60);
        jdbc.update("""
                INSERT INTO car_calendar(car_id, biz_date, status, price) VALUES (1, ?, 0, 199.00)
                ON DUPLICATE KEY UPDATE status = 0, order_id = NULL, price = 199.00
                """, first);
        try {
            Map<String, Object> quote = orderService.preview(new OrderService.CreateCmd(
                    1L, first.atTime(10, 0), first.plusDays(2).atTime(10, 0), null, null));
            assertEquals(0, new BigDecimal("598.00").compareTo((BigDecimal) quote.get("rentAmount")));
            assertEquals(0, new BigDecimal("598.00").compareTo((BigDecimal) quote.get("totalAmount")));
        } finally {
            jdbc.update("DELETE FROM car_calendar WHERE car_id = 1 AND biz_date = ?", first);
        }
    }

    @Test
    void 改期后旧合同作废并生成新版本() {
        LocalDateTime start = LocalDate.now().plusDays(30).atTime(10, 0);
        String orderNo = createUnpaid(30, 2);
        try {
            Map<String, Object> first = orderService.contract(USER_A, orderNo);
            assertEquals(0, ((Number) first.get("status")).intValue());

            orderService.changeTime(USER_A, orderNo, start.plusDays(5), start.plusDays(7));

            Integer oldStatus = jdbc.queryForObject("SELECT status FROM contract WHERE id = ?",
                    Integer.class, first.get("id"));
            assertEquals(2, oldStatus, "旧合同应被作废");
            Map<String, Object> second = orderService.contract(USER_A, orderNo);
            assertNotEquals(first.get("id"), second.get("id"), "应生成新版本的合同");
            assertEquals(0, ((Number) second.get("status")).intValue(), "新版本处于待签署状态");
            assertTrue(second.get("content").toString().contains(start.plusDays(5).toLocalDate().toString()),
                    "新合同应体现改期后的取车日期");
            assertTrue(first.get("content").toString().contains(start.toLocalDate().toString()),
                    "被作废的旧合同保留原内容");
        } finally {
            orderService.cancel(USER_A, orderNo, "清理");
        }
    }

    @Test
    void 未支付订单超过上限被拒绝() {
        List<String> created = new ArrayList<>();
        try {
            // 上限为 5 个：第 6 个待支付订单被拒绝
            for (int i = 0; i < 5; i++) {
                created.add(createUnpaid(40 + i * 10, 2));
            }
            assertThrows(BizException.class, () -> createUnpaid(100, 2));

            // 取消一个之后恢复可下单
            orderService.cancel(USER_A, created.remove(0), "清理");
            created.add(createUnpaid(100, 2));
        } finally {
            for (String orderNo : created) {
                orderService.cancel(USER_A, orderNo, "清理");
            }
        }
    }
}
