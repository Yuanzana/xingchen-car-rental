package com.carrental.car.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("car")
public class Car {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long merchantId;
    private Long storeId;
    private String cityCode;
    private String title;
    private Long brandId;
    private Long seriesId;
    private Integer category;
    private String plateNo;
    private Integer seatNum;
    private Integer gearbox;
    private Integer energy;
    private String displacement;
    private BigDecimal dayPrice;
    private BigDecimal deposit;
    private Integer mileage;
    private String coverImg;
    private String description;
    private String tags;
    private BigDecimal score;
    private Integer rentCount;
    private Integer status;
    private Integer auditStatus;
    private String auditRemark;
    private java.time.LocalDate registerDate;
    private java.time.LocalDate insuranceExpire;
    private java.time.LocalDate inspectExpire;
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMerchantId() { return merchantId; }
    public void setMerchantId(Long merchantId) { this.merchantId = merchantId; }
    public Long getStoreId() { return storeId; }
    public void setStoreId(Long storeId) { this.storeId = storeId; }
    public String getCityCode() { return cityCode; }
    public void setCityCode(String cityCode) { this.cityCode = cityCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Long getBrandId() { return brandId; }
    public void setBrandId(Long brandId) { this.brandId = brandId; }
    public Long getSeriesId() { return seriesId; }
    public void setSeriesId(Long seriesId) { this.seriesId = seriesId; }
    public String getPlateNo() { return plateNo; }
    public void setPlateNo(String plateNo) { this.plateNo = plateNo; }
    public Integer getCategory() { return category; }
    public void setCategory(Integer category) { this.category = category; }
    public Integer getSeatNum() { return seatNum; }
    public void setSeatNum(Integer seatNum) { this.seatNum = seatNum; }
    public Integer getGearbox() { return gearbox; }
    public void setGearbox(Integer gearbox) { this.gearbox = gearbox; }
    public Integer getEnergy() { return energy; }
    public void setEnergy(Integer energy) { this.energy = energy; }
    public String getDisplacement() { return displacement; }
    public void setDisplacement(String displacement) { this.displacement = displacement; }
    public BigDecimal getDayPrice() { return dayPrice; }
    public void setDayPrice(BigDecimal dayPrice) { this.dayPrice = dayPrice; }
    public BigDecimal getDeposit() { return deposit; }
    public void setDeposit(BigDecimal deposit) { this.deposit = deposit; }
    public Integer getMileage() { return mileage; }
    public void setMileage(Integer mileage) { this.mileage = mileage; }
    public String getCoverImg() { return coverImg; }
    public void setCoverImg(String coverImg) { this.coverImg = coverImg; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public BigDecimal getScore() { return score; }
    public void setScore(BigDecimal score) { this.score = score; }
    public Integer getRentCount() { return rentCount; }
    public void setRentCount(Integer rentCount) { this.rentCount = rentCount; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Integer getAuditStatus() { return auditStatus; }
    public void setAuditStatus(Integer auditStatus) { this.auditStatus = auditStatus; }
    public String getAuditRemark() { return auditRemark; }
    public void setAuditRemark(String auditRemark) { this.auditRemark = auditRemark; }
    public java.time.LocalDate getRegisterDate() { return registerDate; }
    public void setRegisterDate(java.time.LocalDate registerDate) { this.registerDate = registerDate; }
    public java.time.LocalDate getInsuranceExpire() { return insuranceExpire; }
    public void setInsuranceExpire(java.time.LocalDate insuranceExpire) { this.insuranceExpire = insuranceExpire; }
    public java.time.LocalDate getInspectExpire() { return inspectExpire; }
    public void setInspectExpire(java.time.LocalDate inspectExpire) { this.inspectExpire = inspectExpire; }
    public Integer getDeleted() { return deleted; }
    public void setDeleted(Integer deleted) { this.deleted = deleted; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
}
