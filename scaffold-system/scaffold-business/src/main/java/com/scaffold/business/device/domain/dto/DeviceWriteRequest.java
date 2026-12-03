package com.scaffold.business.device.domain.dto;

import java.time.LocalDate;

public record DeviceWriteRequest(
        String deviceCode,
        String deviceName,
        String category,
        String model,
        String manufacturer,
        String serialNumber,
        String location,
        LocalDate installDate,
        Integer status,
        String remark,
        Long networkId,
        Long groupId
) {
}
