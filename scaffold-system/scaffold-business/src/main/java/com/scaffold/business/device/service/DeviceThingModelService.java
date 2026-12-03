package com.scaffold.business.device.service;

import com.scaffold.common.exception.BusinessException;
import com.scaffold.business.device.domain.dto.DeviceThingModelWriteRequest;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.ingest.DeviceMetadataChanged;
import com.scaffold.business.thingmodel.mapper.ThingModelMapper;
import com.scaffold.business.thingmodel.service.ThingModelFormula;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;

@Service
public class DeviceThingModelService {
    private static final int MAX_MODELS = 1000;
    private final DeviceThingModelMapper mapper;
    private final ThingModelMapper thingModelMapper;
    private final ApplicationEventPublisher events;
    private final ThingModelFormula formulas;

    public DeviceThingModelService(DeviceThingModelMapper mapper, ThingModelMapper thingModelMapper,
            ApplicationEventPublisher events, ThingModelFormula formulas) {
        this.mapper = mapper;
        this.thingModelMapper = thingModelMapper;
        this.events = events;
        this.formulas = formulas;
    }

    public Map<String, Object> configuration(Long deviceId) {
        Map<String, Object> device = requireDevice(deviceId);
        List<Map<String, Object>> bound = mapper.selectBound(deviceId);
        List<Map<String, Object>> pool = thingModelMapper.selectConfigPool().stream()
                .map(row -> (Map<String, Object>) new LinkedHashMap<String, Object>(row))
                .toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("device", device);
        result.put("bound", bound);
        result.put("pool", pool);
        return result;
    }

    public List<Map<String, Object>> deviceModelGraph() {
        Map<Long, Map<String, Object>> devices = new LinkedHashMap<>();
        for (Map<String, Object> row : mapper.selectDeviceModelGraph()) {
            Long deviceId = ((Number) row.get("deviceId")).longValue();
            Map<String, Object> device = devices.computeIfAbsent(deviceId, id -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", id);
                item.put("deviceCode", row.get("deviceCode"));
                item.put("deviceName", row.get("deviceName"));
                item.put("category", row.get("category"));
                item.put("model", row.get("model"));
                item.put("manufacturer", row.get("manufacturer"));
                item.put("serialNumber", row.get("serialNumber"));
                item.put("location", row.get("location"));
                item.put("installDate", row.get("installDate"));
                item.put("status", row.get("deviceStatus"));
                item.put("communicationStatus", row.get("communicationStatus"));
                item.put("remark", row.get("remark"));
                item.put("networkId", row.get("networkId"));
                item.put("networkName", row.get("networkName"));
                item.put("networkType", row.get("networkType"));
                item.put("thingModels", new ArrayList<Map<String, Object>>());
                return item;
            });
            if (row.get("modelId") != null) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> models = (List<Map<String, Object>>) device.get("thingModels");
                Map<String, Object> model = new LinkedHashMap<>();
                model.put("id", row.get("modelId"));
                model.put("code", row.get("modelCode"));
                model.put("name", row.get("modelName"));
                model.put("dataType", row.get("dataType"));
                model.put("sourceType", row.get("sourceType"));
                model.put("formula", row.get("formula"));
                model.put("unit", row.get("unit"));
                model.put("stepValue", row.get("stepValue"));
                model.put("childCount", row.get("childCount"));
                model.put("children", modelTree(((Number) row.get("modelId")).longValue()));
                models.add(model);
            }
        }
        return List.copyOf(devices.values());
    }

    private List<Map<String, Object>> modelTree(Long rootId) {
        Map<Long, Map<String, Object>> nodes = new LinkedHashMap<>();
        List<Map<String, Object>> rows = thingModelMapper.selectTreeRows(rootId);
        for (Map<String, Object> row : rows) {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("id", row.get("id"));
            node.put("code", row.get("code"));
            node.put("name", row.get("name"));
            node.put("dataType", row.get("dataType"));
            node.put("sourceType", row.get("sourceType"));
            node.put("formula", row.get("formula"));
            node.put("unit", row.get("unit"));
            node.put("stepValue", row.get("stepValue"));
            node.put("children", new ArrayList<Map<String, Object>>());
            nodes.put(((Number) row.get("id")).longValue(), node);
        }
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get("id")).longValue();
            long parentId = ((Number) row.get("parentId")).longValue();
            Map<String, Object> node = nodes.get(id);
            if (parentId == 0) {
                roots.add(node);
            } else {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> children = (List<Map<String, Object>>) nodes.get(parentId).get("children");
                children.add(node);
            }
        }
        return roots;
    }

    @Transactional
    public void save(Long deviceId, DeviceThingModelWriteRequest request) {
        Map<String, Object> device = requireDevice(deviceId);
        if (request == null || request.thingModelIds() == null) throw new BusinessException("物模型配置不能为空");
        List<Long> ids = request.thingModelIds();
        if (ids.size() > MAX_MODELS) throw new BusinessException("单台设备最多配置" + MAX_MODELS + "个物模型");
        Set<Long> unique = new HashSet<>();
        for (Long id : ids) {
            if (id == null || !unique.add(id)) throw new BusinessException("物模型为空或重复，请检查配置");
            if (thingModelMapper.selectRootId(id) == null) throw new BusinessException("只能绑定已存在的顶级物模型：" + id);
        }
        String operator = operator();
        mapper.deleteByDevice(deviceId);
        for (int i = 0; i < ids.size(); i++) mapper.insert(deviceId, ids.get(i), i, operator);
        validateCalculatedDependencies(deviceId);
        events.publishEvent(new DeviceMetadataChanged(List.of((String) device.get("deviceCode"))));
    }

    /** 计算值只会在依赖已绑定且本次报文齐全时执行，保存时提前拦截“永远缺依赖”的配置。 */
    private void validateCalculatedDependencies(Long deviceId) {
        List<Map<String, Object>> rows = mapper.selectInboundFields(deviceId);
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) byId.put(((Number) row.get("id")).longValue(), row);
        Set<String> available = new HashSet<>();
        List<Map<String, Object>> calculated = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (!"number".equals(row.get("dataType"))) continue;
            List<String> codes = new ArrayList<>();
            Map<String, Object> current = row;
            while (current != null) {
                codes.add(0, (String) current.get("code"));
                long parentId = ((Number) current.get("parentId")).longValue();
                current = parentId == 0 ? null : byId.get(parentId);
            }
            if ("calculated".equals(row.get("sourceType"))) calculated.add(Map.of("path", String.join(".", codes),
                    "name", row.get("name"), "formula", row.get("formula") == null ? "" : row.get("formula")));
            else available.add(String.join(".", codes));
        }
        for (Map<String, Object> node : calculated) {
            for (String dependency : formulas.parse((String) node.get("formula")).dependencies()) {
                if (!available.contains(dependency)) throw new BusinessException("计算值「" + node.get("name")
                        + "」依赖的物模型「" + dependency + "」也需绑定到当前设备");
            }
        }
    }

    private Map<String, Object> requireDevice(Long id) {
        if (id == null) throw new BusinessException("设备不存在或已删除");
        Map<String, Object> device = mapper.selectDevice(id);
        if (device == null) throw new BusinessException("设备不存在或已删除");
        return device;
    }

    private String operator() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? "system" : String.valueOf(authentication.getPrincipal());
    }
}
