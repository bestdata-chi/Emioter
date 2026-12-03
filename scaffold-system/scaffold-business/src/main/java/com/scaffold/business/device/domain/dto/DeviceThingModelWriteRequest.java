package com.scaffold.business.device.domain.dto;

import java.util.List;

/** 设备关联物模型保存请求；thingModelIds 为顶级物模型 ID 列表。 */
public record DeviceThingModelWriteRequest(List<Long> thingModelIds) {
}
