package com.scaffold.business.forward.domain.dto;

import java.util.List;

/** 转发目标写入参数；ip/port 用于 TCP/UDP，apiUrl 用于 HTTP，suffix 为 TCP/UDP 报文结尾符。 */
public record ForwardTargetWriteRequest(String name, String organization, String contactPerson,
        String contactPhone, String protocol, String ip, Integer port, String apiUrl, String suffix,
        Integer status, String remark) {
    public record RulesRequest(List<String> ruleIds) { }
}
