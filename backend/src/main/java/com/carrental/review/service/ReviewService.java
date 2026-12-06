package com.carrental.review.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.carrental.common.BizException;
import com.carrental.common.PageResult;
import com.carrental.order.domain.OrderStateMachine;
import com.carrental.order.entity.RentalOrder;
import com.carrental.order.mapper.OrderMapper;
import com.carrental.review.mapper.ReviewMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@Service
public class ReviewService {

    private final ReviewMapper reviewMapper;
    private final OrderMapper orderMapper;

    public ReviewService(ReviewMapper reviewMapper, OrderMapper orderMapper) {
        this.reviewMapper = reviewMapper;
        this.orderMapper = orderMapper;
    }

    public PageResult<Map<String, Object>> listByCar(Long carId, int page, int size) {
        Page<Map<String, Object>> p = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50));
        IPage<Map<String, Object>> result = reviewMapper.listByCar(p, carId);
        return new PageResult<>(result.getRecords(), result.getTotal(), p.getCurrent(), p.getSize());
    }

    /** 只有已完成订单可评价，且一单一评 */
    @Transactional
    public Map<String, Object> submit(Long userId, String orderNo, Integer score,
                                      String content, String images) {
        if (score == null || score < 1 || score > 5) {
            throw new BizException("评分必须在 1-5 之间");
        }
        RentalOrder order = orderMapper.findByNo(orderNo);
        if (order == null || !order.getUserId().equals(userId)) {
            throw new BizException("订单不存在");
        }
        if (order.getStatus() != OrderStateMachine.FINISHED) {
            throw new BizException("订单完成后才能评价");
        }
        if (reviewMapper.findByOrder(order.getId()) != null) {
            throw new BizException("该订单已评价");
        }
        reviewMapper.insert(order.getId(), order.getCarId(), userId, score,
                content == null ? null : content.trim(), images);
        BigDecimal avg = reviewMapper.avgScore(order.getCarId());
        reviewMapper.updateCarScore(order.getCarId(), avg);
        Map<String, Object> data = new HashMap<>();
        data.put("orderNo", orderNo);
        data.put("score", score);
        data.put("carScore", avg);
        return data;
    }
}
