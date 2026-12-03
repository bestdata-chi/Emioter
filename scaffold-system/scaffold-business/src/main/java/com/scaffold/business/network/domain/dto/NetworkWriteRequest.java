package com.scaffold.business.network.domain.dto;

import com.fasterxml.jackson.databind.JsonNode;

public record NetworkWriteRequest(String name, String type, String protocol, JsonNode config, Integer status, String remark) {
}
