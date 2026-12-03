package com.scaffold.business.scene.service;

import com.scaffold.business.scene.domain.dto.AlarmHandleRequest;
import com.scaffold.business.scene.mapper.AlarmRecordMapper;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** 告警记录：列表查询、已读标记、处理与删除。 */
@Service
public class AlarmRecordService {
    private static final Map<Integer, String> LEVEL_NAMES = Map.of(1, "提示", 2, "一般", 3, "重要");

    private final AlarmRecordMapper mapper;

    public AlarmRecordService(AlarmRecordMapper mapper) {
        this.mapper = mapper;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String keyword, Integer alarmLevel, Integer status,
            Integer readStatus, String startTime, String endTime) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        String from = startOfDay(startTime);
        String to = endOfDay(endTime);
        long total = mapper.count(trim(keyword), alarmLevel, status, readStatus, from, to);
        List<Map<String, Object>> rows = mapper.selectPage(trim(keyword), alarmLevel, status, readStatus, from, to,
                (pageNum - 1) * pageSize, pageSize);
        return PageResult.of(rows, total, pageNum, pageSize);
    }

    public String export(String keyword, Integer alarmLevel, Integer status, Integer readStatus,
            String startTime, String endTime) {
        List<List<Object>> rows = mapper.selectPage(trim(keyword), alarmLevel, status, readStatus,
                        startOfDay(startTime), endOfDay(endTime), 0, 5000).stream()
                .map(row -> Arrays.asList(
                        LEVEL_NAMES.getOrDefault(number(row.get("alarmLevel")), "一般"),
                        row.get("content"), row.get("sceneName"), row.get("deviceName"), row.get("deviceCode"),
                        readLabel(row.get("readStatus")), statusLabel(row.get("status")),
                        row.get("handleMethod"), row.get("handleRemark"), row.get("handleBy"),
                        row.get("handleTime"), row.get("createTime")))
                .toList();
        return CsvExport.render(List.of("告警等级", "告警内容", "来源场景", "设备名称", "设备编号", "阅读状态",
                "处理状态", "处理方法", "处理意见", "处理人", "处理时间", "告警时间"), rows);
    }

    public long unreadCount() {
        return mapper.countUnread();
    }

    @Transactional
    public void markRead(Long id, Integer readStatus) {
        int target = readStatus == null || readStatus != 0 ? 1 : 0;
        if (mapper.updateRead(id, target) == 0) throw new BusinessException("告警记录不存在或已删除");
    }

    @Transactional
    public int markAllRead() {
        return mapper.markAllRead();
    }

    @Transactional
    public void handle(Long id, AlarmHandleRequest request) {
        if (request == null) throw new BusinessException("处理信息不能为空");
        String method = required(request.handleMethod(), "处理方法", 50);
        String remark = optional(request.handleRemark(), "处理意见", 500);
        if (mapper.selectById(id) == null) throw new BusinessException("告警记录不存在或已删除");
        mapper.handle(id, operator(), method, remark);
    }

    @Transactional
    public void delete(Long id) {
        if (mapper.delete(id) == 0) throw new BusinessException("告警记录不存在或已删除");
    }

    private String readLabel(Object value) {
        return number(value) == 1 ? "已读" : "未读";
    }

    private String statusLabel(Object value) {
        return number(value) == 2 ? "已处理" : "未处理";
    }

    private int number(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    /** 日期筛选：只给日期时补足当天边界，避免当天记录被漏掉。 */
    private String startOfDay(String value) {
        String text = trim(value);
        if (text == null) return null;
        return text.length() == 10 ? text + " 00:00:00" : text;
    }

    private String endOfDay(String value) {
        String text = trim(value);
        if (text == null) return null;
        return text.length() == 10 ? text + " 23:59:59" : text;
    }

    private String required(String value, String label, int max) {
        String trimmed = optional(value, label, max);
        if (trimmed == null) throw new BusinessException(label + "不能为空");
        return trimmed;
    }

    private String optional(String value, String label, int max) {
        String trimmed = trim(value);
        if (trimmed == null) return null;
        if (trimmed.length() > max) throw new BusinessException(label + "不能超过" + max + "个字符");
        return trimmed;
    }

    private String trim(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String operator() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? "system" : String.valueOf(authentication.getPrincipal());
    }
}
