package com.carrental.merchant.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.carrental.car.mapper.CarMapper;
import com.carrental.common.BizException;
import com.carrental.common.PageResult;
import com.carrental.merchant.dto.CarReq;
import com.carrental.merchant.mapper.MerchantMapper;
import com.carrental.order.service.OrderService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class MerchantService {

    private final MerchantMapper merchantMapper;
    private final CarMapper carMapper;
    private final OrderService orderService;
    private final com.carrental.ai.client.PythonClient pythonClient;

    public MerchantService(MerchantMapper merchantMapper, CarMapper carMapper,
                           OrderService orderService,
                           com.carrental.ai.client.PythonClient pythonClient) {
        this.merchantMapper = merchantMapper;
        this.carMapper = carMapper;
        this.orderService = orderService;
        this.pythonClient = pythonClient;
    }

    public Map<String, Object> profile(Long userId) {
        Map<String, Object> merchant = merchantMapper.findByUserId(userId);
        Map<String, Object> data = new HashMap<>();
        data.put("merchant", merchant);
        data.put("stores", merchant == null ? List.of()
                : merchantMapper.stores(asLong(merchant.get("id"))));
        return data;
    }

    @Transactional
    public Map<String, Object> apply(Long userId, String name, String licenseNo, String licenseImg,
                                     String legalPerson, String contactPhone, String cityCode,
                                     String address, String intro) {
        if (name == null || name.isBlank()) {
            throw new BizException("车商名称不能为空");
        }
        if (licenseNo == null || licenseNo.isBlank()) {
            throw new BizException("营业执照号不能为空");
        }
        if (legalPerson == null || legalPerson.isBlank()) {
            throw new BizException("法人姓名不能为空");
        }
        if (contactPhone == null || contactPhone.isBlank()) {
            throw new BizException("联系电话不能为空");
        }
        Map<String, Object> existing = merchantMapper.findByUserId(userId);
        if (existing != null) {
            // 被驳回的申请允许修改后重新提交；待审 / 已通过的不允许重复提交
            Number audit = (Number) existing.get("auditStatus");
            if (audit == null || audit.intValue() != 2) {
                throw new BizException("已提交过入驻申请，请勿重复提交");
            }
            merchantMapper.updateProfile(asLong(existing.get("id")), name.trim(), licenseNo.trim(),
                    legalPerson.trim(), contactPhone.trim(), cityCode, address, intro);
            return profile(userId);
        }
        merchantMapper.insert(userId, name.trim(), licenseNo.trim(), licenseImg, legalPerson.trim(),
                contactPhone.trim(), cityCode, address, intro);
        return profile(userId);
    }

    public Map<String, Object> dashboard(Long userId) {
        Map<String, Object> merchant = requireApproved(userId);
        Long merchantId = asLong(merchant.get("id"));
        Map<String, Object> data = new HashMap<>();
        data.put("merchantName", merchant.get("name"));
        data.put("cars", merchantMapper.carStats(merchantId));
        data.put("orders", merchantMapper.orderStats(merchantId));
        data.put("recentOrders", merchantMapper.recentOrders(merchantId, 5));
        return data;
    }

    public PageResult<Map<String, Object>> cars(Long userId, int page, int size,
                                                Integer status, String keyword) {
        Long merchantId = requireApprovedId(userId);
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        IPage<Map<String, Object>> result = merchantMapper.cars(p, merchantId, status, keyword);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    @Transactional
    public Map<String, Object> createCar(Long userId, CarReq req) {
        Long merchantId = requireApprovedId(userId);
        Map<String, Object> car = toCarMap(merchantId, req);
        car.put("merchantId", merchantId);
        try {
            merchantMapper.insertCar(car);
        } catch (DuplicateKeyException e) {
            throw new BizException("车牌已被其他车辆使用");
        }
        car.put("id", merchantMapper.lastInsertId());
        return car;
    }

    @Transactional
    public Map<String, Object> updateCar(Long userId, Long carId, CarReq req) {
        Long merchantId = requireApprovedId(userId);
        requireCarOwner(merchantId, carId);
        Map<String, Object> car = toCarMap(merchantId, req);
        car.put("id", carId);
        car.put("merchantId", merchantId);
        try {
            merchantMapper.updateCar(car);
        } catch (DuplicateKeyException e) {
            throw new BizException("车牌已被其他车辆使用");
        }
        return car;
    }

    /**
     * 车商查看自己名下车辆的完整信息（含车牌、审核状态、驳回原因）。
     * 公开的 /api/cars/{id} 只返回已上架且审核通过的车、且不含车牌，
     * 车商编辑下架 / 待审 / 被驳回的车必须走这里（R-03）。
     */
    public Map<String, Object> carDetail(Long userId, Long carId) {
        Long merchantId = requireApprovedId(userId);
        requireCarOwner(merchantId, carId);
        Map<String, Object> car = carMapper.detail(carId);
        if (car == null) {
            throw new BizException("车辆不存在");
        }
        return car;
    }

    @Transactional
    public void changeCarStatus(Long userId, Long carId, Integer status) {
        Long merchantId = requireApprovedId(userId);
        if (status == null || (status != 0 && status != 1 && status != 2)) {
            throw new BizException("车辆状态只能是 0下架 / 1上架 / 2维护");
        }
        if (merchantMapper.updateCarStatus(carId, merchantId, status) == 0) {
            throw new BizException("车辆不存在或尚未通过审核");
        }
    }

    /** 批量设置日历：只影响未被订单占用的日期，避免覆盖已成交档期 */
    @Transactional
    public Map<String, Object> setCalendar(Long userId, Long carId, LocalDate from, LocalDate to,
                                           BigDecimal price, Integer status) {
        Long merchantId = requireApprovedId(userId);
        requireCarOwner(merchantId, carId);
        if (from == null || to == null || to.isBefore(from)) {
            throw new BizException("日期区间不合法");
        }
        if (from.plusDays(90).isBefore(to)) {
            throw new BizException("一次最多设置 90 天");
        }
        int st = status == null ? 0 : status;
        if (st != 0 && st != 1 && st != 3) {
            throw new BizException("日历状态只能是 0可租 / 1不可租 / 3维护");
        }
        if (price != null && price.signum() < 0) {
            throw new BizException("价格不能为负数");
        }
        List<LocalDate> dates = from.datesUntil(to.plusDays(1)).toList();
        merchantMapper.insertCalendarDays(carId, dates);
        int updated = merchantMapper.updateCalendarDays(carId, from, to, st, price);
        Map<String, Object> data = new HashMap<>();
        data.put("days", dates.size());
        data.put("updated", updated);
        return data;
    }

    public PageResult<Map<String, Object>> orders(Long userId, int page, int size,
                                                  Integer status, String keyword) {
        Long merchantId = requireApprovedId(userId);
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        IPage<Map<String, Object>> result = merchantMapper.orders(p, merchantId, status, keyword);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    public Map<String, Object> pickup(Long userId, String orderNo, Integer mileage) {
        return orderService.pickup(userId, orderNo, mileage);
    }

    public Map<String, Object> returnCar(Long userId, String orderNo, Integer mileage, String remark) {
        return orderService.returnCar(userId, orderNo, mileage, remark);
    }

    public PageResult<Map<String, Object>> appointments(Long userId, int page, int size, Integer status) {
        Long merchantId = requireApprovedId(userId);
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100));
        IPage<Map<String, Object>> result = merchantMapper.appointments(p, merchantId, status);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    @Transactional
    public void updateAppointment(Long userId, Long id, Integer status) {
        Long merchantId = requireApprovedId(userId);
        if (merchantMapper.appointmentBelongsTo(id, merchantId) == null) {
            throw new BizException("预约不存在");
        }
        if (status == null || (status != 1 && status != 2 && status != 3)) {
            throw new BizException("预约状态不合法");
        }
        if (merchantMapper.updateAppointmentStatus(id, status) == 0) {
            throw new BizException("预约已处理，不能重复操作");
        }
    }

    /** AI 文案助手：优先调用 Python 模型，未配置 Key 时由 Python 返回本地模板 */
    public Map<String, Object> aiDescription(Long userId, Long carId) {
        Long merchantId = requireApprovedId(userId);
        requireCarOwner(merchantId, carId);
        Map<String, Object> car = carMapper.detail(carId);
        String text;
        try {
            text = pythonClient.copywriting(userId, car);
        } catch (Exception e) {
            text = localDescription(car);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("text", text);
        return data;
    }

    private String localDescription(Map<String, Object> car) {
        Object title = car.get("title");
        Object seats = car.get("seatNum");
        Object price = car.get("dayPrice");
        Object tags = car.get("tags");
        Object energy = car.get("energy");
        Object gearbox = car.get("gearbox");
        String energyLabel = "2".equals(String.valueOf(energy)) ? "纯电"
                : "3".equals(String.valueOf(energy)) ? "混动" : "燃油";
        String gearboxLabel = "2".equals(String.valueOf(gearbox)) ? "手动" : "自动";
        return "%s，%s 座 %s %s，日租金 ¥%s 起。%s。适合城市通勤、短途自驾与商务出行，支持在线预订、送车上门与异地还车。"
                .formatted(title, seats, energyLabel, gearboxLabel, price,
                        tags == null || String.valueOf(tags).isBlank() ? "车况良好，保险齐全" : tags);
    }

    // ---------------- 内部 ----------------

    private Map<String, Object> requireApproved(Long userId) {
        Map<String, Object> merchant = merchantMapper.findByUserId(userId);
        if (merchant == null) {
            throw new BizException("当前账号尚未入驻车商");
        }
        Number audit = (Number) merchant.get("auditStatus");
        if (audit == null || audit.intValue() != 1) {
            throw new BizException("车商资质尚未通过审核");
        }
        return merchant;
    }

    private Long requireApprovedId(Long userId) {
        return asLong(requireApproved(userId).get("id"));
    }

    private void requireCarOwner(Long merchantId, Long carId) {
        Map<String, Object> car = merchantMapper.carOwner(carId);
        if (car == null || !merchantId.equals(asLong(car.get("merchantId")))) {
            throw new BizException("车辆不存在");
        }
    }

    private Map<String, Object> toCarMap(Long merchantId, CarReq req) {
        if (req.title() == null || req.title().isBlank()) {
            throw new BizException("车辆名称不能为空");
        }
        if (req.storeId() == null || req.cityCode() == null || req.cityCode().isBlank()) {
            throw new BizException("取车网点与城市不能为空");
        }
        if (req.dayPrice() == null || req.dayPrice().signum() <= 0) {
            throw new BizException("日租金必须大于 0");
        }
        if (req.deposit() != null && req.deposit().signum() < 0) {
            throw new BizException("押金不能为负数");
        }
        // 车牌是车辆在现实中的唯一标识：必填、长度受限，唯一性由 uk_plate 索引保证（R-09）
        if (req.plateNo() == null || req.plateNo().isBlank()) {
            throw new BizException("车牌号不能为空");
        }
        String plateNo = req.plateNo().trim();
        if (plateNo.length() > 20) {
            throw new BizException("车牌号长度不能超过 20 个字符");
        }
        boolean storeOk = merchantMapper.stores(merchantId).stream()
                .anyMatch(s -> asLong(s.get("id")).equals(req.storeId()));
        if (!storeOk) {
            throw new BizException("取车网点不属于当前车商");
        }
        int category = req.category() == null ? 1 : req.category();
        if (category < 1 || category > 6) {
            throw new BizException("车型分类不合法");
        }
        int seatNum = req.seatNum() == null ? 5 : req.seatNum();
        if (seatNum < 1 || seatNum > 9) {
            throw new BizException("座位数必须在 1-9 之间");
        }
        int gearbox = req.gearbox() == null ? 1 : req.gearbox();
        if (gearbox != 1 && gearbox != 2) {
            throw new BizException("变速箱类型不合法");
        }
        int energy = req.energy() == null ? 1 : req.energy();
        if (energy < 1 || energy > 3) {
            throw new BizException("能源类型不合法");
        }

        Map<String, Object> car = new HashMap<>();
        car.put("title", req.title().trim());
        car.put("storeId", req.storeId());
        car.put("cityCode", req.cityCode());
        car.put("brandId", req.brandId());
        car.put("seriesId", req.seriesId());
        car.put("category", category);
        car.put("plateNo", plateNo);
        car.put("seatNum", seatNum);
        car.put("gearbox", gearbox);
        car.put("energy", energy);
        car.put("displacement", req.displacement());
        car.put("dayPrice", req.dayPrice());
        car.put("deposit", req.deposit() == null ? BigDecimal.ZERO : req.deposit());
        car.put("mileage", req.mileage() == null ? 0 : req.mileage());
        car.put("registerDate", req.registerDate());
        car.put("insuranceExpire", req.insuranceExpire());
        car.put("inspectExpire", req.inspectExpire());
        car.put("coverImg", req.coverImg() == null ? "" : req.coverImg());
        car.put("description", req.description());
        car.put("tags", req.tags());
        return car;
    }

    private Long asLong(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }
}
