package com.scaffold.business.device.service;

import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import com.scaffold.business.device.domain.dto.DeviceGroupWriteRequest;
import com.scaffold.business.device.mapper.DeviceGroupMapper;
import com.scaffold.system.domain.vo.IdResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DeviceGroupService {
    private final DeviceGroupMapper mapper;

    public DeviceGroupService(DeviceGroupMapper mapper) {
        this.mapper = mapper;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String keyword, Integer status) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        return PageResult.of(mapper.selectPage(keyword, status, (pageNum - 1) * pageSize, pageSize),
                mapper.count(keyword, status), pageNum, pageSize);
    }

    public List<Map<String, Object>> options() {
        return mapper.selectOptions();
    }

    public String export(String keyword, Integer status) {
        List<List<Object>> rows = mapper.selectPage(keyword, status, 0, 5000).stream()
                .map(row -> List.of(row.get("name"), ((Number) row.get("status")).intValue() == 1 ? "启用" : "停用",
                        row.get("remark"), row.get("createTime")))
                .toList();
        return CsvExport.render(List.of("分组名称", "状态", "备注", "创建时间"), rows);
    }

    @Transactional
    public IdResponse create(DeviceGroupWriteRequest request) {
        Map<String, Object> row = validated(request);
        if (mapper.countName((String) row.get("name"), null) > 0) throw new BusinessException("分组名称已存在");
        mapper.insert(row, operator());
        return new IdResponse(((Number) row.get("id")).longValue());
    }

    @Transactional
    public void update(Long id, DeviceGroupWriteRequest request) {
        if (!exists(id)) throw new BusinessException("分组不存在");
        Map<String, Object> row = validated(request);
        if (mapper.countName((String) row.get("name"), id) > 0) throw new BusinessException("分组名称已存在");
        if (mapper.update(id, row, operator()) == 0) throw new BusinessException("分组不存在");
    }

    @Transactional
    public void delete(Long id) {
        if (!exists(id)) throw new BusinessException("分组不存在");
        if (mapper.countDevices(id) > 0) throw new BusinessException("分组下仍有设备，请先调整设备归属");
        if (mapper.delete(id) == 0) throw new BusinessException("分组不存在");
    }

    private boolean exists(Long id) {
        return id != null && mapper.selectById(id) != null;
    }

    private Map<String, Object> validated(DeviceGroupWriteRequest request) {
        if (request == null) throw new BusinessException("分组信息不能为空");
        Map<String, Object> row = new LinkedHashMap<>();
        String name = request.name() == null ? null : request.name().trim();
        if (name == null || name.isEmpty()) throw new BusinessException("分组名称不能为空");
        if (name.length() > 100) throw new BusinessException("分组名称不能超过100个字符");
        row.put("name", name);
        if (request.status() != null && request.status() != 0 && request.status() != 1) throw new BusinessException("分组状态无效");
        row.put("status", request.status() == null ? 1 : request.status());
        String remark = request.remark() == null ? null : request.remark().trim();
        if (remark != null && remark.length() > 500) throw new BusinessException("备注不能超过500个字符");
        row.put("remark", remark == null || remark.isEmpty() ? null : remark);
        return row;
    }

    private String operator() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? "system" : String.valueOf(authentication.getPrincipal());
    }
}
