package com.carrental.order.service;

import com.carrental.car.entity.Car;
import com.carrental.car.mapper.CarCalendarMapper;
import com.carrental.car.mapper.CarMapper;
import com.carrental.common.BizException;
import com.carrental.common.mapper.LookupMapper;
import com.carrental.merchant.mapper.MerchantMapper;
import com.carrental.order.domain.DateRanges;
import com.carrental.order.domain.OrderStateMachine;
import com.carrental.order.domain.PriceCalculator;
import com.carrental.order.entity.RentalOrder;
import com.carrental.order.mapper.ContractMapper;
import com.carrental.order.mapper.OrderLogMapper;
import com.carrental.order.mapper.OrderMapper;
import com.carrental.recommend.mapper.RecommendMapper;
import com.carrental.wallet.mapper.WalletMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class OrderService {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(OrderService.class);
    private static final BigDecimal ONE_WAY_FEE = new BigDecimal("100.00");
    /** 单个用户同时存在的待支付订单上限：未支付订单会锁定档期约 30 分钟，不设上限可被用来恶意占满车辆 */
    private static final int MAX_UNPAID_ORDERS = 5;
    /** 合同已作废：改期 / 续租后旧版本不再展示，查看时重新生成 */
    private static final int CONTRACT_VOIDED = 2;
    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderMapper orderMapper;
    private final OrderLogMapper orderLogMapper;
    private final CarMapper carMapper;
    private final CarCalendarMapper calendarMapper;
    private final WalletMapper walletMapper;
    private final LookupMapper lookupMapper;
    private final MerchantMapper merchantMapper;
    private final ContractMapper contractMapper;
    private final RecommendMapper recommendMapper;

    public OrderService(OrderMapper orderMapper, OrderLogMapper orderLogMapper, CarMapper carMapper,
                        CarCalendarMapper calendarMapper, WalletMapper walletMapper, LookupMapper lookupMapper,
                        MerchantMapper merchantMapper, ContractMapper contractMapper,
                        RecommendMapper recommendMapper) {
        this.orderMapper = orderMapper;
        this.orderLogMapper = orderLogMapper;
        this.carMapper = carMapper;
        this.calendarMapper = calendarMapper;
        this.walletMapper = walletMapper;
        this.lookupMapper = lookupMapper;
        this.merchantMapper = merchantMapper;
        this.contractMapper = contractMapper;
        this.recommendMapper = recommendMapper;
    }

    public record CreateCmd(Long carId, LocalDateTime startTime, LocalDateTime endTime,
                            Long insuranceId, Long returnStoreId) {
    }

    /** 试算：只算钱，不写库、不占位 */
    public Map<String, Object> preview(CreateCmd cmd) {
        DateRanges.validateRentalWindow(cmd.startTime(), cmd.endTime());
        Car car = requireCar(cmd.carId());
        List<LocalDate> days = DateRanges.occupiedDays(cmd.startTime(), cmd.endTime());
        PriceCalculator.Quote quote = quote(car, cmd, days);
        Map<String, Object> data = new HashMap<>();
        data.put("carId", car.getId());
        data.put("carTitle", car.getTitle());
        data.put("days", days.size());
        data.put("dayPrice", car.getDayPrice());
        data.put("rentAmount", quote.rentAmount());
        data.put("insuranceAmount", quote.insuranceAmount());
        data.put("oneWayFee", quote.oneWayFee());
        data.put("discountAmount", quote.discountAmount());
        data.put("depositAmount", car.getDeposit());
        data.put("totalAmount", quote.totalAmount());
        return data;
    }

    /** 下单：先写订单拿 id，再按天占位；占位行数不符即回滚 */
    @Transactional
    public Map<String, Object> create(Long userId, CreateCmd cmd) {
        // 先锁用户行再数待支付订单，保证同一用户并发下单时上限不会被绕过
        orderMapper.lockUser(userId);
        if (orderMapper.countUnpaidByUser(userId) >= MAX_UNPAID_ORDERS) {
            throw new BizException("未支付订单不能超过 " + MAX_UNPAID_ORDERS + " 个，请先支付或取消后再下单");
        }
        DateRanges.validateRentalWindow(cmd.startTime(), cmd.endTime());
        Car car = requireCar(cmd.carId());
        List<LocalDate> days = DateRanges.occupiedDays(cmd.startTime(), cmd.endTime());
        PriceCalculator.Quote quote = quote(car, cmd, days);

        RentalOrder order = new RentalOrder();
        order.setUserId(userId);
        order.setMerchantId(car.getMerchantId());
        order.setCarId(car.getId());
        order.setCarTitle(car.getTitle());
        order.setStoreId(car.getStoreId());
        order.setReturnStoreId(cmd.returnStoreId() == null ? car.getStoreId() : cmd.returnStoreId());
        order.setStartTime(cmd.startTime());
        order.setEndTime(cmd.endTime());
        order.setRentDays(days.size());
        order.setDayPrice(car.getDayPrice());
        order.setRentAmount(quote.rentAmount());
        order.setInsuranceAmount(quote.insuranceAmount());
        order.setOneWayFee(quote.oneWayFee());
        order.setDiscountAmount(quote.discountAmount());
        order.setDepositAmount(car.getDeposit());
        order.setTotalAmount(quote.totalAmount());
        order.setStatus(OrderStateMachine.PENDING_PAY);
        order.setCreateTime(LocalDateTime.now());
        insertWithUniqueNo(order);

        calendarMapper.insertMissing(car.getId(), days);
        LocalDate from = days.get(0);
        LocalDate toExclusive = days.get(days.size() - 1).plusDays(1);
        int occupied = calendarMapper.occupy(car.getId(), order.getId(), from, toExclusive);
        if (occupied != days.size()) {
            throw new BizException("所选日期已被预订，请换个时间或车型");
        }

        log(order.getId(), null, OrderStateMachine.PENDING_PAY, userId, "USER", "创建订单");
        return detail(userId, order.getOrderNo());
    }

    /** 支付：扣租金 → 冻结押金 → 订单待取车 → 日历转已租 */
    @Transactional
    public Map<String, Object> pay(Long userId, String orderNo, int payType) {
        RentalOrder order = requireOwnForUpdate(userId, orderNo);
        OrderStateMachine.assertTransit(order.getStatus(), OrderStateMachine.PENDING_PICKUP);

        LocalDateTime payTime = LocalDateTime.now();
        if (orderMapper.markPaid(order.getId(), payType, payTime) != 1) {
            throw new BizException("订单状态已变更，请刷新后重试");
        }
        claimMoneyOp(order.getId(), "PAY", order.getTotalAmount());

        walletMapper.initIfAbsent(userId);
        if (walletMapper.deduct(userId, order.getTotalAmount()) == 0) {
            throw new BizException("余额不足，请先到钱包充值");
        }
        walletMapper.addFlow(userId, 2, order.getTotalAmount().negate(), "ORDER", order.getId(), "支付订单 " + orderNo);

        BigDecimal deposit = order.getDepositAmount() == null ? BigDecimal.ZERO : order.getDepositAmount();
        if (deposit.signum() > 0) {
            if (walletMapper.freeze(userId, deposit) == 0) {
                throw new BizException("押金冻结失败，余额不足");
            }
            claimMoneyOp(order.getId(), "DEPOSIT_FREEZE", deposit);
            walletMapper.addFlow(userId, 4, deposit.negate(), "ORDER", order.getId(), "冻结押金 " + orderNo);
        }

        // "下单"行为在真正付款时才计入推荐权重；未支付的订单不算偏好
        try {
            recommendMapper.record(userId, order.getCarId(), "order", new BigDecimal("5.00"));
        } catch (Exception e) {
            LOG.warn("行为埋点写入失败 order={}: {}", orderNo, e.toString());
        }

        order.setStatus(OrderStateMachine.PENDING_PICKUP);
        order.setPayTime(payTime);
        order.setPayType(payType);
        calendarMapper.confirmRented(order.getId());
        log(order.getId(), OrderStateMachine.PENDING_PAY, OrderStateMachine.PENDING_PICKUP,
                userId, "USER", "支付成功");
        return detail(userId, orderNo);
    }

    /** 取消：未支付直接关闭；已支付走退款（租金退回、押金解冻） */
    @Transactional
    public Map<String, Object> cancel(Long userId, String orderNo, String reason) {
        RentalOrder order = requireOwnForUpdate(userId, orderNo);
        int from = order.getStatus();

        if (from == OrderStateMachine.PENDING_PAY) {
            OrderStateMachine.assertTransit(from, OrderStateMachine.CANCELED);
            if (orderMapper.cancelUnpaid(order.getId(), reason) != 1) {
                throw new BizException("订单状态已变更，请刷新后重试");
            }
            order.setStatus(OrderStateMachine.CANCELED);
            order.setCancelReason(reason);
            calendarMapper.release(order.getId());
            log(order.getId(), from, OrderStateMachine.CANCELED, userId, "USER", reason);
            return detail(userId, orderNo);
        }

        if (from == OrderStateMachine.PENDING_PICKUP) {
            OrderStateMachine.assertTransit(from, OrderStateMachine.REFUNDING);
            if (orderMapper.markRefunding(order.getId(), from, reason) != 1) {
                throw new BizException("订单状态已变更，请刷新后重试");
            }
            claimMoneyOp(order.getId(), "CANCEL_REFUND", order.getTotalAmount());
            // 与 adminRefund 保持一致：钱包行缺失时先补齐，避免退款 add 影响 0 行却被静默吞掉（R-20）
            walletMapper.initIfAbsent(userId);
            walletMapper.add(userId, order.getTotalAmount());
            walletMapper.addFlow(userId, 3, order.getTotalAmount(), "ORDER", order.getId(), "取消退款 " + orderNo);
            BigDecimal deposit = order.getDepositAmount() == null ? BigDecimal.ZERO : order.getDepositAmount();
            if (deposit.signum() > 0) {
                if (walletMapper.unfreeze(userId, deposit) == 0) {
                    throw new BizException("押金解冻失败，请联系平台处理");
                }
                claimMoneyOp(order.getId(), "CANCEL_UNFREEZE", deposit);
                walletMapper.addFlow(userId, 5, deposit, "ORDER", order.getId(), "解冻押金 " + orderNo);
            }
            order.setStatus(OrderStateMachine.REFUNDING);
            order.setCancelReason(reason);
            log(order.getId(), from, OrderStateMachine.REFUNDING, userId, "USER", reason);

            if (orderMapper.markRefunded(order.getId()) != 1) {
                throw new BizException("订单状态已变更，请刷新后重试");
            }
            order.setStatus(OrderStateMachine.REFUNDED);
            log(order.getId(), OrderStateMachine.REFUNDING, OrderStateMachine.REFUNDED, userId, "SYSTEM", "退款完成");

            calendarMapper.release(order.getId());
            return detail(userId, orderNo);
        }

        throw new BizException("当前状态（" + OrderStateMachine.label(from) + "）不可取消");
    }

    /** 超时未支付关单（定时任务调用） */
    @Transactional
    public void closeTimeout(RentalOrder order) {
        RentalOrder locked = orderMapper.findByIdForUpdate(order.getId());
        if (locked == null || locked.getStatus() != OrderStateMachine.PENDING_PAY) {
            return;
        }
        if (orderMapper.cancelUnpaid(locked.getId(), "超时未支付，自动关闭") != 1) {
            return;
        }
        calendarMapper.release(locked.getId());
        log(locked.getId(), OrderStateMachine.PENDING_PAY, OrderStateMachine.CANCELED,
                null, "SYSTEM", "超时未支付，自动关闭");
    }

    public List<RentalOrder> listMine(Long userId, Integer status, int limit) {
        return orderMapper.findByUser(userId, status, Math.min(Math.max(limit, 1), 50));
    }

    public Map<String, Object> detail(Long userId, String orderNo) {
        return buildDetail(requireOwn(userId, orderNo));
    }

    // ---------- 车商侧：取车 / 还车核销 ----------

    /** 取车核销：待取车(20) → 租用中(30) */
    @Transactional
    public Map<String, Object> pickup(Long merchantUserId, String orderNo, Integer pickupMileage) {
        Long merchantId = requireMerchantId(merchantUserId);
        RentalOrder order = requireMerchantOrderForUpdate(merchantId, orderNo);
        OrderStateMachine.assertTransit(order.getStatus(), OrderStateMachine.RENTING);
        String remark = pickupMileage == null ? null : "取车里程：" + pickupMileage + " km";
        LocalDateTime pickupTime = LocalDateTime.now();
        if (orderMapper.markPickedUp(order.getId(), pickupTime, remark) != 1) {
            throw new BizException("订单状态已变更，请刷新后重试");
        }
        order.setStatus(OrderStateMachine.RENTING);
        order.setPickupTime(pickupTime);
        if (remark != null) {
            order.setRemark(remark);
        }
        log(order.getId(), OrderStateMachine.PENDING_PICKUP, OrderStateMachine.RENTING,
                merchantUserId, "MERCHANT", "取车核销");
        return buildDetail(order);
    }

    /**
     * 还车验车：租用中(30) → 待还车(40) → 已完成(50)。
     * 完成时解冻押金并累加车辆出租次数，整个流程在同一事务内完成。
     */
    @Transactional
    public Map<String, Object> returnCar(Long merchantUserId, String orderNo,
                                         Integer returnMileage, String remark) {
        Long merchantId = requireMerchantId(merchantUserId);
        RentalOrder order = requireMerchantOrderForUpdate(merchantId, orderNo);
        int status = order.getStatus();

        if (status == OrderStateMachine.RENTING) {
            OrderStateMachine.assertTransit(status, OrderStateMachine.PENDING_RETURN);
            LocalDateTime returnTime = LocalDateTime.now();
            String normalizedRemark = remark == null || remark.isBlank() ? null : remark.trim();
            if (orderMapper.markPendingReturn(order.getId(), returnTime, returnMileage,
                    normalizedRemark) != 1) {
                throw new BizException("订单状态已变更，请刷新后重试");
            }
            order.setStatus(OrderStateMachine.PENDING_RETURN);
            order.setReturnTime(returnTime);
            order.setReturnMileage(returnMileage);
            if (normalizedRemark != null) {
                order.setRemark(normalizedRemark);
            }
            log(order.getId(), status, OrderStateMachine.PENDING_RETURN,
                    merchantUserId, "MERCHANT", "还车验车");
            status = OrderStateMachine.PENDING_RETURN;
        }

        if (status != OrderStateMachine.PENDING_RETURN) {
            throw new BizException("当前状态（" + OrderStateMachine.label(status) + "）不可还车");
        }
        OrderStateMachine.assertTransit(status, OrderStateMachine.FINISHED);

        if (orderMapper.markFinished(order.getId()) != 1) {
            throw new BizException("订单状态已变更，请刷新后重试");
        }

        BigDecimal deposit = nz(order.getDepositAmount());
        if (deposit.signum() > 0) {
            walletMapper.initIfAbsent(order.getUserId());
            if (walletMapper.unfreeze(order.getUserId(), deposit) == 0) {
                throw new BizException("押金解冻失败，请联系平台处理");
            }
            claimMoneyOp(order.getId(), "RETURN_UNFREEZE", deposit);
            walletMapper.addFlow(order.getUserId(), 5, deposit, "ORDER", order.getId(),
                    "还车解冻押金 " + orderNo);
        }

        order.setStatus(OrderStateMachine.FINISHED);
        calendarMapper.releaseFuture(order.getId());
        carMapper.increaseRentCount(order.getCarId());
        log(order.getId(), OrderStateMachine.PENDING_RETURN, OrderStateMachine.FINISHED,
                merchantUserId, "MERCHANT", "订单完成");
        return buildDetail(order);
    }

    // ---------- 管理端：退款 ----------

    /** 管理端退款：仅待取车(20)订单，租金退回、押金解冻、档期释放 */
    @Transactional
    public Map<String, Object> adminRefund(String orderNo, String reason) {
        RentalOrder order = orderMapper.findByNoForUpdate(orderNo);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        int from = order.getStatus();
        OrderStateMachine.assertTransit(from, OrderStateMachine.REFUNDING);

        String cancelReason = reason == null || reason.isBlank() ? "平台退款" : reason;
        if (orderMapper.markRefunding(order.getId(), from, cancelReason) != 1) {
            throw new BizException("订单状态已变更，请刷新后重试");
        }
        claimMoneyOp(order.getId(), "ADMIN_REFUND", order.getTotalAmount());

        walletMapper.initIfAbsent(order.getUserId());
        walletMapper.add(order.getUserId(), order.getTotalAmount());
        walletMapper.addFlow(order.getUserId(), 3, order.getTotalAmount(), "ORDER", order.getId(),
                "平台退款 " + orderNo);
        BigDecimal deposit = nz(order.getDepositAmount());
        if (deposit.signum() > 0) {
            if (walletMapper.unfreeze(order.getUserId(), deposit) == 0) {
                throw new BizException("押金解冻失败，请联系平台处理");
            }
            claimMoneyOp(order.getId(), "ADMIN_UNFREEZE", deposit);
            walletMapper.addFlow(order.getUserId(), 5, deposit, "ORDER", order.getId(),
                    "退款解冻押金 " + orderNo);
        }

        order.setStatus(OrderStateMachine.REFUNDING);
        order.setCancelReason(cancelReason);
        log(order.getId(), from, OrderStateMachine.REFUNDING, null, "ADMIN", cancelReason);

        if (orderMapper.markRefunded(order.getId()) != 1) {
            throw new BizException("订单状态已变更，请刷新后重试");
        }
        order.setStatus(OrderStateMachine.REFUNDED);
        calendarMapper.release(order.getId());
        log(order.getId(), OrderStateMachine.REFUNDING, OrderStateMachine.REFUNDED,
                null, "SYSTEM", "退款完成");
        return buildDetail(order);
    }

    // ---------- 租客侧：改期 / 续租 / 合同 ----------

    /** 改期：仅待支付订单；释放旧档期后重新占位，金额按当前价格重算（日历单日价优先，其次日租金），原合同作废 */
    @Transactional
    public Map<String, Object> changeTime(Long userId, String orderNo,
                                          LocalDateTime startTime, LocalDateTime endTime) {
        RentalOrder order = requireOwnForUpdate(userId, orderNo);
        if (order.getStatus() != OrderStateMachine.PENDING_PAY) {
            throw new BizException("仅待支付订单可改期");
        }
        DateRanges.validateRentalWindow(startTime, endTime);
        Car car = requireCar(order.getCarId());
        List<LocalDate> days = DateRanges.occupiedDays(startTime, endTime);

        BigDecimal insurancePerDay = perDay(order.getInsuranceAmount(), order.getRentDays());
        BigDecimal rent = rentForDays(car.getId(), car.getDayPrice(), days);
        BigDecimal insurance = insurancePerDay.multiply(BigDecimal.valueOf(days.size()));
        BigDecimal total = rent.add(insurance).add(nz(order.getOneWayFee()))
                .subtract(nz(order.getDiscountAmount()));
        if (total.signum() < 0) {
            total = BigDecimal.ZERO;
        }

        calendarMapper.release(order.getId());
        calendarMapper.insertMissing(car.getId(), days);
        int occupied = calendarMapper.occupy(car.getId(), order.getId(),
                days.get(0), days.get(days.size() - 1).plusDays(1));
        if (occupied != days.size()) {
            throw new BizException("新档期已被预订，请换个时间");
        }

        order.setStartTime(startTime);
        order.setEndTime(endTime);
        order.setRentDays(days.size());
        order.setDayPrice(car.getDayPrice());
        order.setRentAmount(rent);
        order.setInsuranceAmount(insurance);
        order.setTotalAmount(total);
        orderMapper.updateById(order);
        // 租期与金额变了，原合同内容已过期：作废后由 contract() 按新订单生成新版本
        contractMapper.voidByOrder(order.getId());
        log(order.getId(), null, OrderStateMachine.PENDING_PAY, userId, "USER", "改期");
        return buildDetail(order);
    }

    /**
     * 续租试算：与 {@link #renew} 共用同一套校验与计价，只读不占位、不扣款。
     * 前端续租弹窗先展示"新增 N 天 / 应付 ¥X"再让用户确认（R-06）。
     */
    public Map<String, Object> renewPreview(Long userId, String orderNo, LocalDateTime newEndTime) {
        RentalOrder order = requireOwn(userId, orderNo);
        Map<String, Object> quote = computeRenewal(order, newEndTime);
        Car car = requireCar(order.getCarId());
        List<LocalDate> extraDays = DateRanges.occupiedDays(order.getEndTime(), newEndTime);
        boolean available = calendarMapper.range(car.getId(), extraDays.get(0),
                extraDays.get(extraDays.size() - 1)).stream()
                .noneMatch(d -> asInt(d.get("status")) != 0);
        quote.put("available", available);
        if (!available) {
            quote.put("reason", "续租档期已被预订，请换个还车时间");
        }
        return quote;
    }

    /** 续租：待取车/租用中可续；新增档期必须可租，费用从钱包扣 */
    @Transactional
    public Map<String, Object> renew(Long userId, String orderNo, LocalDateTime newEndTime) {
        RentalOrder order = requireOwnForUpdate(userId, orderNo);
        Map<String, Object> quote = computeRenewal(order, newEndTime);
        Car car = requireCar(order.getCarId());
        List<LocalDate> extraDays = DateRanges.occupiedDays(order.getEndTime(), newEndTime);
        BigDecimal rent = (BigDecimal) quote.get("rentAmount");
        BigDecimal insurance = (BigDecimal) quote.get("insuranceAmount");
        BigDecimal payable = (BigDecimal) quote.get("payableAmount");

        calendarMapper.insertMissing(car.getId(), extraDays);
        int occupied = calendarMapper.occupy(car.getId(), order.getId(),
                extraDays.get(0), extraDays.get(extraDays.size() - 1).plusDays(1));
        if (occupied != extraDays.size()) {
            throw new BizException("续租档期已被预订，请换个还车时间");
        }

        walletMapper.initIfAbsent(userId);
        if (payable.signum() > 0 && walletMapper.deduct(userId, payable) == 0) {
            throw new BizException("余额不足，请先充值后续租");
        }
        if (payable.signum() > 0) {
            walletMapper.addFlow(userId, 2, payable.negate(), "ORDER", order.getId(),
                    "续租 " + extraDays.size() + " 天 " + orderNo);
        }

        order.setEndTime(newEndTime);
        order.setRentDays(order.getRentDays() + extraDays.size());
        order.setRentAmount(nz(order.getRentAmount()).add(rent));
        order.setInsuranceAmount(nz(order.getInsuranceAmount()).add(insurance));
        order.setTotalAmount(nz(order.getTotalAmount()).add(payable));
        orderMapper.updateById(order);
        // 续租后还车时间与金额变了，原合同同样作废重建
        contractMapper.voidByOrder(order.getId());
        if (order.getStatus() == OrderStateMachine.RENTING) {
            calendarMapper.confirmRented(order.getId());
        }
        log(order.getId(), order.getStatus(), order.getStatus(), userId, "USER",
                "续租 " + extraDays.size() + " 天");
        return buildDetail(order);
    }

    /** 续租校验 + 计价（renew / renewPreview 共用）：返回新增天数、租金、保险、应付 */
    private Map<String, Object> computeRenewal(RentalOrder order, LocalDateTime newEndTime) {
        if (order.getStatus() != OrderStateMachine.PENDING_PICKUP
                && order.getStatus() != OrderStateMachine.RENTING) {
            throw new BizException("当前状态不可续租");
        }
        if (newEndTime == null || !newEndTime.isAfter(order.getEndTime())) {
            throw new BizException("续租后的还车时间必须晚于原还车时间");
        }
        if (newEndTime.isBefore(LocalDateTime.now())) {
            throw new BizException("续租后的还车时间不能早于当前时间");
        }
        Car car = requireCar(order.getCarId());
        List<LocalDate> extraDays = DateRanges.occupiedDays(order.getEndTime(), newEndTime);
        if (extraDays.size() > DateRanges.MAX_RENTAL_DAYS) {
            throw new BizException("单次续租最长 " + DateRanges.MAX_RENTAL_DAYS + " 天");
        }
        BigDecimal rent = rentForDays(car.getId(), car.getDayPrice(), extraDays);
        BigDecimal insurance = perDay(order.getInsuranceAmount(), order.getRentDays())
                .multiply(BigDecimal.valueOf(extraDays.size()));
        BigDecimal payable = rent.add(insurance);

        Map<String, Object> quote = new HashMap<>();
        quote.put("orderNo", order.getOrderNo());
        quote.put("currentEndTime", order.getEndTime());
        quote.put("newEndTime", newEndTime);
        quote.put("dayPrice", car.getDayPrice());
        quote.put("extraDays", extraDays.size());
        quote.put("rentAmount", rent);
        quote.put("insuranceAmount", insurance);
        quote.put("payableAmount", payable);
        return quote;
    }

    /** 合同正文：首次访问时生成并落库，签署后返回签署信息 */
    @Transactional
    public Map<String, Object> contract(Long userId, String orderNo) {
        RentalOrder order = requireOwn(userId, orderNo);
        Map<String, Object> contract = contractMapper.findByOrder(order.getId());
        // 改期 / 续租会把旧合同作废（status=2），下一次查看时按新的租期与金额生成新版本
        if (contract == null || asInt(contract.get("status")) == CONTRACT_VOIDED) {
            int version = contractMapper.countByOrder(order.getId()) + 1;
            String contractNo = "CT" + order.getOrderNo().replaceFirst("^RO", "")
                    + (version > 1 ? "V" + version : "");
            contractMapper.insert(contractNo, order.getId(),
                    order.getUserId(), buildContract(order, contractNo));
            contract = contractMapper.findByOrder(order.getId());
        }
        return contract;
    }

    @Transactional
    public Map<String, Object> signContract(Long userId, String orderNo, String signName, String signIp) {
        if (signName == null || signName.isBlank()) {
            throw new BizException("签署人姓名不能为空");
        }
        RentalOrder order = requireOwn(userId, orderNo);
        if (order.getStatus() != OrderStateMachine.PENDING_PAY
                && order.getStatus() != OrderStateMachine.PENDING_PICKUP
                && order.getStatus() != OrderStateMachine.RENTING) {
            throw new BizException("当前状态不可签署合同");
        }
        contract(userId, orderNo);
        contractMapper.sign(order.getId(), signName.trim(), LocalDateTime.now(), signIp);
        return contractMapper.findByOrder(order.getId());
    }

    private String buildContract(RentalOrder order, String contractNo) {
        return """
                ★ 星辰租车 · 汽车租赁服务合同

                合同编号：%s
                订单编号：%s

                出租方：星辰租车（上海）
                承租方：用户 #%d

                一、租赁车辆
                车辆名称：%s

                二、租赁期限
                取车时间：%s
                还车时间：%s
                租期天数：%d 天

                三、费用明细
                日租金：¥%s
                租金合计：¥%s
                保险费用：¥%s
                异地还车费：¥%s
                优惠金额：¥%s
                应付合计：¥%s
                押金（还车后解冻）：¥%s

                四、双方约定
                1. 承租方应按约定时间到指定网点取还车，逾期还车按日租金标准收取违约金。
                2. 押金在还车验车完成且无违章、无车损后解冻。
                3. 租赁期间产生的违章、事故按平台规则与保险条款处理。
                4. 本合同为电子合同，签署即生效。
                """.formatted(contractNo, order.getOrderNo(), order.getUserId(), order.getCarTitle(),
                order.getStartTime(), order.getEndTime(), order.getRentDays(), order.getDayPrice(),
                order.getRentAmount(), nz(order.getInsuranceAmount()), nz(order.getOneWayFee()),
                nz(order.getDiscountAmount()), order.getTotalAmount(), nz(order.getDepositAmount()));
    }

    // ---------- 内部 ----------

    private Map<String, Object> buildDetail(RentalOrder order) {
        Map<String, Object> data = new HashMap<>();
        data.put("orderNo", order.getOrderNo());
        data.put("carId", order.getCarId());
        data.put("carTitle", order.getCarTitle());
        data.put("storeId", order.getStoreId());
        data.put("returnStoreId", order.getReturnStoreId());
        data.put("startTime", order.getStartTime());
        data.put("endTime", order.getEndTime());
        data.put("rentDays", order.getRentDays());
        data.put("dayPrice", order.getDayPrice());
        data.put("rentAmount", order.getRentAmount());
        data.put("insuranceAmount", order.getInsuranceAmount());
        data.put("oneWayFee", order.getOneWayFee());
        data.put("discountAmount", order.getDiscountAmount());
        data.put("depositAmount", order.getDepositAmount());
        data.put("totalAmount", order.getTotalAmount());
        data.put("status", order.getStatus());
        data.put("statusLabel", OrderStateMachine.label(order.getStatus()));
        data.put("payTime", order.getPayTime());
        data.put("payType", order.getPayType());
        data.put("pickupTime", order.getPickupTime());
        data.put("returnTime", order.getReturnTime());
        data.put("returnMileage", order.getReturnMileage());
        data.put("remark", order.getRemark());
        data.put("cancelReason", order.getCancelReason());
        data.put("createTime", order.getCreateTime());
        data.put("timeline", orderLogMapper.timeline(order.getId()));
        return data;
    }

    private Long requireMerchantId(Long userId) {
        Map<String, Object> merchant = merchantMapper.findByUserId(userId);
        if (merchant == null) {
            throw new BizException("当前账号尚未入驻车商");
        }
        Number audit = (Number) merchant.get("auditStatus");
        if (audit == null || audit.intValue() != 1) {
            throw new BizException("车商资质尚未通过审核");
        }
        return ((Number) merchant.get("id")).longValue();
    }

    private RentalOrder requireMerchantOrder(Long merchantId, String orderNo) {
        RentalOrder order = orderMapper.findByNo(orderNo);
        if (order == null || !merchantId.equals(order.getMerchantId())) {
            throw new BizException("订单不存在");
        }
        return order;
    }

    private RentalOrder requireMerchantOrderForUpdate(Long merchantId, String orderNo) {
        RentalOrder order = orderMapper.findByNoForUpdate(orderNo);
        if (order == null || !merchantId.equals(order.getMerchantId())) {
            throw new BizException("订单不存在");
        }
        return order;
    }

    /** 同一订单的同一资金操作只能落一次；与行锁、条件状态更新共同构成三层防护 */
    private void claimMoneyOp(Long orderId, String op, BigDecimal amount) {
        if (orderMapper.claimMoneyOp(orderId, op, amount == null ? BigDecimal.ZERO : amount) != 1) {
            throw new BizException("该订单资金操作已完成，请勿重复提交");
        }
    }

    private BigDecimal perDay(BigDecimal amount, Integer days) {
        if (amount == null || days == null || days <= 0) {
            return BigDecimal.ZERO;
        }
        return amount.divide(BigDecimal.valueOf(days), 2, java.math.RoundingMode.HALF_UP);
    }

    private BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private int asInt(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private PriceCalculator.Quote quote(Car car, CreateCmd cmd, List<LocalDate> days) {
        BigDecimal insurancePerDay = BigDecimal.ZERO;
        if (cmd.insuranceId() != null) {
            insurancePerDay = lookupMapper.insurancePrice(cmd.insuranceId());
            if (insurancePerDay == null) {
                throw new BizException("保险套餐不存在");
            }
        }
        boolean oneWay = cmd.returnStoreId() != null && !cmd.returnStoreId().equals(car.getStoreId());
        return PriceCalculator.calcRent(rentForDays(car.getId(), car.getDayPrice(), days),
                insurancePerDay, days.size(), oneWay, ONE_WAY_FEE, BigDecimal.ZERO);
    }

    /**
     * 租金按天累加：日历里设置了单日价的日期按单日价计（与详情页价格日历展示给租客的一致），
     * 其余日期按车辆日租金计。
     */
    private BigDecimal rentForDays(Long carId, BigDecimal dayPrice, List<LocalDate> days) {
        Map<LocalDate, BigDecimal> priced = new HashMap<>();
        for (Map<String, Object> row : calendarMapper.range(carId, days.get(0), days.get(days.size() - 1))) {
            Object price = row.get("price");
            if (price != null) {
                priced.put(DateRanges.toLocalDate(row.get("bizDate")), new BigDecimal(price.toString()));
            }
        }
        BigDecimal base = nz(dayPrice);
        BigDecimal rent = BigDecimal.ZERO;
        for (LocalDate day : days) {
            rent = rent.add(priced.getOrDefault(day, base));
        }
        return rent;
    }

    private Car requireCar(Long carId) {
        if (carId == null) {
            throw new BizException("车辆不能为空");
        }
        Car car = carMapper.selectById(carId);
        if (car == null || car.getDeleted() != null && car.getDeleted() == 1) {
            throw new BizException("车辆不存在");
        }
        if (car.getStatus() == null || car.getStatus() != 1) {
            throw new BizException("车辆当前不可租");
        }
        if (car.getAuditStatus() != null && car.getAuditStatus() != 1) {
            throw new BizException("车辆尚未通过审核");
        }
        return car;
    }

    private RentalOrder requireOwn(Long userId, String orderNo) {
        RentalOrder order = orderMapper.findByNo(orderNo);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        if (!order.getUserId().equals(userId)) {
            // 不暴露"存在但不属于你"，统一提示不存在，避免枚举订单号
            throw new BizException("订单不存在");
        }
        return order;
    }

    /** 资金类操作用：先锁订单行，再校验归属，保证同一订单串行执行 */
    private RentalOrder requireOwnForUpdate(Long userId, String orderNo) {
        RentalOrder order = orderMapper.findByNoForUpdate(orderNo);
        if (order == null || !order.getUserId().equals(userId)) {
            throw new BizException("订单不存在");
        }
        return order;
    }

    private void log(Long orderId, Integer from, Integer to, Long operatorId, String operatorType, String reason) {
        orderLogMapper.insert(orderId, from, to, operatorId, operatorType, reason);
    }

    private String generateNo() {
        return "RO" + LocalDateTime.now().format(NO_FMT)
                + ThreadLocalRandom.current().nextInt(100000, 1000000);
    }

    /** 订单号冲突时自动重试，最多 3 次；仍失败则明确提示，不吞异常 */
    private void insertWithUniqueNo(RentalOrder order) {
        for (int attempt = 1; attempt <= 3; attempt++) {
            order.setOrderNo(generateNo());
            try {
                orderMapper.insert(order);
                return;
            } catch (org.springframework.dao.DuplicateKeyException e) {
                if (attempt == 3) {
                    throw new BizException("订单号生成冲突，请稍后重试");
                }
            }
        }
    }
}
