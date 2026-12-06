package com.carrental.appointment.service;

import com.carrental.appointment.mapper.AppointmentMapper;
import com.carrental.car.entity.Car;
import com.carrental.car.mapper.CarMapper;
import com.carrental.common.BizException;
import com.carrental.recommend.service.RecommendService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AppointmentService {

    private final AppointmentMapper appointmentMapper;
    private final CarMapper carMapper;
    private final RecommendService recommendService;

    public AppointmentService(AppointmentMapper appointmentMapper, CarMapper carMapper,
                              RecommendService recommendService) {
        this.appointmentMapper = appointmentMapper;
        this.carMapper = carMapper;
        this.recommendService = recommendService;
    }

    @Transactional
    public Map<String, Object> create(Long userId, Long carId, Long storeId,
                                      LocalDateTime appointTime, Integer type, String remark) {
        if (appointTime == null || appointTime.isBefore(LocalDateTime.now())) {
            throw new BizException("预约时间必须晚于当前时间");
        }
        Car car = carMapper.selectById(carId);
        if (car == null || (car.getDeleted() != null && car.getDeleted() == 1)) {
            throw new BizException("车辆不存在");
        }
        if (appointmentMapper.conflict(carId, appointTime) > 0) {
            throw new BizException("该时段已有预约，请换个时间");
        }
        int t = type == null ? 1 : type;
        if (t != 1 && t != 2) {
            throw new BizException("预约类型不合法");
        }
        Long sid = storeId == null ? car.getStoreId() : storeId;
        appointmentMapper.insert(userId, carId, sid, appointTime, t, remark);
        // 必须紧跟 insert 取回自增主键：后面写行为表会改变 LAST_INSERT_ID()
        Long appointmentId = appointmentMapper.lastInsertId();
        recommendService.record(userId, carId, "appointment", 2);
        Map<String, Object> data = new HashMap<>();
        data.put("id", appointmentId);
        data.put("status", 0);
        return data;
    }

    public List<Map<String, Object>> listMine(Long userId) {
        return appointmentMapper.listMine(userId);
    }

    @Transactional
    public void cancel(Long userId, Long id) {
        if (appointmentMapper.cancel(id, userId) == 0) {
            throw new BizException("预约不存在或已处理");
        }
    }
}
