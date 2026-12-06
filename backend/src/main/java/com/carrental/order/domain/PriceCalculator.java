package com.carrental.order.domain;

import java.math.BigDecimal;

/**
 * 价格计算：金额只在服务端算一次，模型/前端传入的金额一律不参与（docs/01 §6.5 铁律 3）。
 */
public final class PriceCalculator {

    private PriceCalculator() {
    }

    public record Quote(int days,
                        BigDecimal rentAmount,
                        BigDecimal insuranceAmount,
                        BigDecimal oneWayFee,
                        BigDecimal discountAmount,
                        BigDecimal totalAmount) {
    }

    public static Quote calc(BigDecimal dayPrice,
                             BigDecimal insurancePerDay,
                             int days,
                             boolean oneWay,
                             BigDecimal oneWayFee,
                             BigDecimal discount) {
        return calcRent(nz(dayPrice).multiply(BigDecimal.valueOf(days)),
                insurancePerDay, days, oneWay, oneWayFee, discount);
    }

    /**
     * 租金已按天累加后的计价：日历里设置过单日价的日期按单日价计，其余日期按日租金计，
     * 与详情页价格日历展示给租客的金额保持一致。
     */
    public static Quote calcRent(BigDecimal rent,
                                 BigDecimal insurancePerDay,
                                 int days,
                                 boolean oneWay,
                                 BigDecimal oneWayFee,
                                 BigDecimal discount) {
        if (days <= 0) {
            throw new IllegalArgumentException("租期至少 1 天");
        }
        BigDecimal insurance = nz(insurancePerDay).multiply(BigDecimal.valueOf(days));
        BigDecimal fee = oneWay ? nz(oneWayFee) : BigDecimal.ZERO;
        BigDecimal disc = nz(discount);

        BigDecimal total = nz(rent).add(insurance).add(fee).subtract(disc);
        if (total.signum() < 0) {
            total = BigDecimal.ZERO;
        }
        return new Quote(days, nz(rent), insurance, fee, disc, total);
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
