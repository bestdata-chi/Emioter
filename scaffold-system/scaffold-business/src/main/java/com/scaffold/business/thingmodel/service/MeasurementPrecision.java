package com.scaffold.business.thingmodel.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 物模型步长与数值精度换算。
 *
 * <p>步长同时表示该测点的最小有效增量：0.01 → 保留 2 位、0.1 → 1 位、1 → 0 位。
 * 入库、读接口与前端展示共用同一套换算，避免同一条数据在不同链路出现不同精度。
 * 未配置步长时沿用历史行为保留 2 位。</p>
 */
public final class MeasurementPrecision {
    /** 未配置步长时的默认小数位，与改造前的入库精度一致。 */
    public static final int DEFAULT_SCALE = 2;
    /** 物模型数值列是 DECIMAL(20,6)，最多支持 6 位小数。 */
    public static final int MAX_SCALE = 6;

    private MeasurementPrecision() {
    }

    /** 由步长推导小数位；空值或非法步长返回默认 2 位。 */
    public static int scaleOf(BigDecimal step) {
        if (step == null || step.signum() <= 0) return DEFAULT_SCALE;
        int scale = step.stripTrailingZeros().scale();
        return Math.min(MAX_SCALE, Math.max(0, scale));
    }

    /** 按步长把数值四舍五入到对应小数位，用于入库与计算。 */
    public static BigDecimal round(BigDecimal value, BigDecimal step) {
        return value == null ? null : value.setScale(scaleOf(step), RoundingMode.HALF_UP);
    }

    public static BigDecimal round(BigDecimal value, int scale) {
        return value == null ? null : value.setScale(clamp(scale), RoundingMode.HALF_UP);
    }

    /**
     * 把时序库读出的数值还原成带指定小数位的 BigDecimal。
     * float 按字符串还原可避免二进制误差被带进 JSON（12.34f → 12.34 而不是 12.340000152587891）。
     */
    public static BigDecimal fromValue(Object value, int scale) {
        if (value == null) return null;
        try {
            if (value instanceof BigDecimal decimal) return round(decimal, scale);
            if (value instanceof Float number) return round(new BigDecimal(Float.toString(number)), scale);
            if (value instanceof Number number) return round(new BigDecimal(number.toString()), scale);
            return round(new BigDecimal(String.valueOf(value)), scale);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static int clamp(int scale) {
        return Math.min(MAX_SCALE, Math.max(0, scale));
    }
}
