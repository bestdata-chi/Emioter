package com.scaffold.business.device.domain.dto;

/** 分组写入参数：名称、状态（1 启用、0 停用）与备注。 */
public record DeviceGroupWriteRequest(
        String name,
        Integer status,
        String remark
) {
}
