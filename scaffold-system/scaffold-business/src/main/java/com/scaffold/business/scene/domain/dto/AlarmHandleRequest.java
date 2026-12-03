package com.scaffold.business.scene.domain.dto;

/** 告警处理：处理方法 + 处理意见。 */
public record AlarmHandleRequest(String handleMethod, String handleRemark) {
}
