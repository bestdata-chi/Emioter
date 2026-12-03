package com.scaffold.business.thingmodel.domain.dto;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 计算值试算请求：formula 为公式，values 为设备上报依赖的试算值（键为点分隔的物模型路径），
 * stepValue 为该计算值节点的步长，用于按最终入库精度回显结果。
 */
public record CalculationValidateRequest(String formula, Map<String, BigDecimal> values, BigDecimal stepValue) {
    public CalculationValidateRequest(String formula, Map<String, BigDecimal> values) {
        this(formula, values, null);
    }
}
