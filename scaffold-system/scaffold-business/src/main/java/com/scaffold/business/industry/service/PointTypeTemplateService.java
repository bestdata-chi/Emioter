package com.scaffold.business.industry.service;

import com.scaffold.business.industry.domain.dto.PointTypeTemplateWriteRequest;
import com.scaffold.business.industry.mapper.PointTypeTemplateMapper;
import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 测点模版：按项目隔离的增删改查，基础模版表只作为新建时的取值来源。 */
@Service
public class PointTypeTemplateService {
    private final PointTypeTemplateMapper mapper;

    public PointTypeTemplateService(PointTypeTemplateMapper mapper) {
        this.mapper = mapper;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String projectId, String keyword) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        return PageResult.of(mapper.selectPage(projectId, keyword, (pageNum - 1) * pageSize, pageSize),
                mapper.count(projectId, keyword), pageNum, pageSize);
    }

    public List<Map<String, Object>> bases() {
        return mapper.selectBases();
    }

    public String export(String projectId, String keyword) {
        List<List<Object>> rows = mapper.selectPage(projectId, keyword, 0, 5000).stream()
                .map(row -> List.of(row.get("pointTypeName"), row.get("pointTypeOldName") == null ? "" : row.get("pointTypeOldName"),
                        row.get("icon") == null ? "" : row.get("icon"),
                        ((Number) row.get("isBaseTemplate")).intValue() == 1 ? "基础" : "自定义"))
                .toList();
        return CsvExport.render(List.of("测点类型名称", "原始名称", "图标编码", "来源"), rows);
    }

    @Transactional
    public String create(String projectId, PointTypeTemplateWriteRequest request) {
        Map<String, Object> row = validated(projectId, request, null);
        row.put("id", generatedId(row, mapper.selectMaxCustomSequence() + 1));
        mapper.insert(row, projectId);
        return (String) row.get("id");
    }

    /** 一次事务内完成基础模版批量生成，校验全部通过才落库，避免半批写入。 */
    @Transactional
    public void createBatch(String projectId, List<PointTypeTemplateWriteRequest> requests) {
        if (requests == null || requests.isEmpty()) throw new BusinessException("请至少选择一个基础模版");
        List<Map<String, Object>> rows = requests.stream().map(request -> validated(projectId, request, null)).toList();
        long uniqueNames = rows.stream().map(row -> (String) row.get("pointTypeName")).distinct().count();
        if (uniqueNames != rows.size()) throw new BusinessException("本次新增的测点类型名称不能重复");
        long nextCustom = mapper.selectMaxCustomSequence() + 1;
        for (Map<String, Object> row : rows) {
            row.put("id", generatedId(row, nextCustom));
            if (row.get("baseTemplateId") == null) nextCustom += 1;
            mapper.insert(row, projectId);
        }
    }

    @Transactional
    public void update(String projectId, String id, PointTypeTemplateWriteRequest request) {
        if (mapper.selectById(id, projectId) == null) throw new BusinessException("测点模版不存在");
        Map<String, Object> row = validated(projectId, request, id);
        if (mapper.update(id, projectId, row) == 0) throw new BusinessException("测点模版不存在");
    }

    @Transactional
    public void delete(String projectId, String id) {
        if (mapper.delete(id, projectId) == 0) throw new BusinessException("测点模版不存在");
    }

    /** 服务端定来源：指定基础模版时只认基础表里的名称，忽略前端传来的原始名称。 */
    private Map<String, Object> validated(String projectId, PointTypeTemplateWriteRequest request, String excludeId) {
        if (projectId == null || projectId.isBlank()) throw new BusinessException("项目 ID 不能为空");
        if (request == null) throw new BusinessException("测点模版信息不能为空");
        Map<String, Object> row = new LinkedHashMap<>();

        String icon = trimToNull(request.icon());
        if (icon != null && icon.length() > 255) throw new BusinessException("图标编码不能超过255个字符");
        String baseIcon = null;
        String baseId = request.baseTemplateId() == null ? null : request.baseTemplateId().trim();
        if (baseId != null && !baseId.isEmpty()) {
            Map<String, Object> base = mapper.selectBaseById(baseId);
            if (base == null) throw new BusinessException("基础模版不存在");
            row.put("pointTypeOldName", base.get("pointTypeName"));
            row.put("isBaseTemplate", 1);
            row.put("baseTemplateId", baseId);
            baseIcon = (String) base.get("icon");
        } else {
            String oldName = request.pointTypeOldName() == null ? null : request.pointTypeOldName().trim();
            row.put("pointTypeOldName", oldName == null || oldName.isEmpty() ? null : oldName);
            row.put("isBaseTemplate", 0);
        }

        String name = request.pointTypeName() == null ? null : request.pointTypeName().trim();
        if (name == null || name.isEmpty()) throw new BusinessException("测点类型名称不能为空");
        if (name.length() > 255) throw new BusinessException("测点类型名称不能超过255个字符");
        row.put("pointTypeName", name);
        if (mapper.countName(projectId, name, excludeId) > 0) throw new BusinessException("该测点类型名称已存在");

        // 右侧可改写图标；未改写时沿用基础模版自带的图标
        row.put("icon", icon != null ? icon : trimToNull(baseIcon));
        return row;
    }

    /** 基础模版沿用 base 表 id（B 开头），自定义用 D + 自增数字。 */
    private static String generatedId(Map<String, Object> row, long customSequence) {
        Object baseId = row.get("baseTemplateId");
        return baseId == null ? "D" + customSequence : (String) baseId;
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
