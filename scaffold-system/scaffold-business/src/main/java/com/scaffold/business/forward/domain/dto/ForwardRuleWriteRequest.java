package com.scaffold.business.forward.domain.dto;

import java.util.List;

/** 转发规则写入参数；deviceIds 设备 ID 数组，targetIds 转发目标 ID 数组。 */
public record ForwardRuleWriteRequest(String name, Integer enabled, String remark,
        List<Long> deviceIds, List<Long> targetIds) {
    public record DevicesRequest(List<Long> deviceIds) { }
}
