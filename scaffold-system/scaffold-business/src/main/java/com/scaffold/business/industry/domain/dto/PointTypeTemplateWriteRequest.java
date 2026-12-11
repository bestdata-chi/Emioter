package com.scaffold.business.industry.domain.dto;

/**
 * 测点模版写入参数。
 *
 * @param pointTypeName 测点类型名称
 * @param pointTypeOldName 测点类型原始名称（从基础模版生成时回填，可空）
 * @param icon 图标编码（可空，取前端图标表中的键）
 * @param baseTemplateId 基础模版 ID（从基础模版生成时传入，可空）
 */
public record PointTypeTemplateWriteRequest(
        String pointTypeName,
        String pointTypeOldName,
        String icon,
        String baseTemplateId
) {
}
