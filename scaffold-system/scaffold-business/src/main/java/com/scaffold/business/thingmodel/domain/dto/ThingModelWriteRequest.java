package com.scaffold.business.thingmodel.domain.dto;

import java.math.BigDecimal;
import java.util.List;

public record ThingModelWriteRequest(
        String code,
        String name,
        String dataType,
        String numberType,
        String sourceType,
        BigDecimal fixedValue,
        String formula,
        String unit,
        String unitName,
        BigDecimal minValue,
        BigDecimal maxValue,
        BigDecimal stepValue,
        String accessMode,
        Boolean required,
        Integer sort,
        String remark,
        List<ThingModelWriteRequest> children
) {
}
