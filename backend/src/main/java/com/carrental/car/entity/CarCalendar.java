package com.carrental.car.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 车辆可用日历：按天占位，唯一索引 (car_id, biz_date) 承担并发控制 */
@TableName("car_calendar")
public class CarCalendar {

    public static final int FREE = 0;
    public static final int RENTED = 1;
    public static final int LOCKED = 2;
    public static final int MAINTENANCE = 3;

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long carId;
    private LocalDate bizDate;
    private Integer status;
    private Long orderId;
    private BigDecimal price;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getCarId() { return carId; }
    public void setCarId(Long carId) { this.carId = carId; }
    public LocalDate getBizDate() { return bizDate; }
    public void setBizDate(LocalDate bizDate) { this.bizDate = bizDate; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
}
