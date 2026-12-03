package com.scaffold.business.forward.service;

import com.scaffold.business.forward.mapper.ForwardMapper;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.util.CsvExport;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Service
public class ForwardRecordService {
    private final ForwardMapper mapper;

    public ForwardRecordService(ForwardMapper mapper) {
        this.mapper = mapper;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String ruleId, Long targetId, String keyword, Integer status) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        return PageResult.of(mapper.selectRecordPage(ruleId, targetId, keyword, status, (pageNum - 1) * pageSize, pageSize),
                mapper.countRecords(ruleId, targetId, keyword, status), pageNum, pageSize);
    }

    public String export(String ruleId, Long targetId, String keyword, Integer status) {
        List<List<Object>> rows = mapper.selectRecordPage(ruleId, targetId, keyword, status, 0, 5000).stream()
                .map(row -> Arrays.asList(row.get("createTime"), row.get("ruleName"), row.get("ruleCode"),
                        row.get("deviceCode"), row.get("targetName"), String.valueOf(row.get("protocol")).toUpperCase(),
                        row.get("targetAddress"), ((Number) row.get("status")).intValue() == 1 ? "成功" : "失败",
                        row.get("durationMs"), row.get("errorMsg") == null ? "" : row.get("errorMsg"), row.get("payload")))
                .toList();
        return CsvExport.render(List.of("转发时间", "转发名称", "转发编码", "设备编号", "目标名称", "转发方式",
                "目标地址", "转发状态", "耗时毫秒", "失败原因", "转发数据"), rows);
    }
}
