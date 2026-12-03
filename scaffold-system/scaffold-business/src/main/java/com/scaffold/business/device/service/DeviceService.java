package com.scaffold.business.device.service;

import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import com.bestdata.em.tsoss.api.DataPoint;
import com.bestdata.em.tsoss.api.TimeSeriesClient;
import com.scaffold.business.device.domain.dto.DeviceWriteRequest;
import com.scaffold.system.domain.vo.IdResponse;
import com.scaffold.business.device.mapper.DeviceGroupMapper;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.ingest.DeviceMetadataChanged;
import com.scaffold.business.forward.service.ForwardRuleService;
import com.scaffold.business.network.mapper.NetworkMapper;
import com.scaffold.business.thingmodel.service.MeasurementPrecision;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DeviceService {
    private final DeviceMapper mapper;
    private final DeviceThingModelMapper thingModelMapper;
    private final NetworkMapper networkMapper;
    private final DeviceGroupMapper groupMapper;
    private final ForwardRuleService forwardRules;
    private final ApplicationEventPublisher events;
    private final TimeSeriesClient timeSeriesClient;

    public DeviceService(DeviceMapper mapper, DeviceThingModelMapper thingModelMapper, NetworkMapper networkMapper,
            DeviceGroupMapper groupMapper, ForwardRuleService forwardRules, ApplicationEventPublisher events,
            TimeSeriesClient timeSeriesClient) {
        this.mapper = mapper;
        this.thingModelMapper = thingModelMapper;
        this.networkMapper = networkMapper;
        this.groupMapper = groupMapper;
        this.forwardRules = forwardRules;
        this.events = events;
        this.timeSeriesClient = timeSeriesClient;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String keyword, String category, Integer status, Long groupId) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        long total = mapper.count(keyword, category, status, groupId);
        return PageResult.of(mapper.selectPage(keyword, category, status, groupId, (pageNum - 1) * pageSize, pageSize),
                total, pageNum, pageSize);
    }

    public String export(String keyword, String category, Integer status, Long groupId) {
        List<List<Object>> rows = mapper.selectPage(keyword, category, status, groupId, 0, 5000).stream()
                .map(row -> Arrays.asList(row.get("deviceCode"), row.get("deviceName"), row.get("category"),
                        row.get("model"), row.get("manufacturer"), row.get("serialNumber"), row.get("location"),
                        row.get("groupName"), row.get("installDate"), ((Number) row.get("status")).intValue() == 1 ? "正常" : "停用",
                        communicationStatusLabel(row), row.get("remark"), row.get("createTime")))
                .toList();
        return CsvExport.render(List.of("设备编号", "设备名称", "设备类型", "型号", "厂商", "序列号", "安装位置", "分组", "安装日期", "状态", "通信状态", "备注", "创建时间"), rows);
    }

    private String communicationStatusLabel(Map<String, Object> row) {
        if (!"tcp".equals(row.get("networkType"))) return "";
        return switch (((Number) row.get("communicationStatus")).intValue()) {
            case 1 -> "已连接";
            case 2 -> "未连接";
            default -> "未激活";
        };
    }

    public Map<String, Object> publicDetail(String token) {
        Map<String, Object> row = new LinkedHashMap<>(publicDevice(token));
        Long deviceId = ((Number) row.remove("id")).longValue();
        List<Map<String, Object>> fields = thingModelMapper.selectPublicFields(deviceId);
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        fields.forEach(field -> byId.put(((Number) field.get("id")).longValue(), field));
        row.put("thingModels", fields.stream().map(field -> {
            List<String> codes = new java.util.ArrayList<>();
            Map<String, Object> node = field;
            while (node != null) {
                codes.add(0, (String) node.get("code"));
                Number parentId = (Number) node.get("parentId");
                node = parentId == null ? null : byId.get(parentId.longValue());
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", field.get("name"));
            item.put("code", field.get("code"));
            item.put("sensorCode", String.join("_", codes));
            item.put("dataType", field.get("dataType"));
            item.put("sourceType", field.get("sourceType"));
            item.put("formula", field.get("formula") == null ? "" : field.get("formula"));
            item.put("unit", field.get("unit") == null ? "" : field.get("unit"));
            item.put("stepValue", field.get("stepValue"));
            return item;
        }).toList());
        return row;
    }

    public Map<String, Map<String, Object>> publicRealTimeData(String token) {
        Map<String, Object> detail = publicDetail(token);
        Long deviceId = ((Number) publicDevice(token).get("id")).longValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> models = (List<Map<String, Object>>) detail.get("thingModels");
        Map<String, Map<String, Object>> latest = getThingModelNowData(deviceId);
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Map<String, Object> model : models) {
            String code = (String) model.get("sensorCode");
            if (latest.containsKey(code)) result.put(code, latest.get(code));
        }
        return result;
    }

    private Map<String, Object> publicDevice(String token) {
        if (token == null || !token.matches("[0-9a-fA-F-]{36}")) throw new BusinessException("设备不存在");
        Map<String, Object> row = mapper.selectPublic(token);
        if (row == null) throw new BusinessException("设备不存在");
        return row;
    }

    @Transactional
    public IdResponse create(DeviceWriteRequest request) {
        Map<String, Object> row = validated(request);
        validateNetwork(row);
        validateGroup(row);
        if (mapper.countCode((String) row.get("deviceCode"), null) > 0) throw new BusinessException("设备编号已存在");
        row.put("qrToken", UUID.randomUUID().toString());
        mapper.insert(row, operator());
        events.publishEvent(new DeviceMetadataChanged(List.of((String) row.get("deviceCode"))));
        return new IdResponse(((Number) row.get("id")).longValue());
    }

    @Transactional
    public void update(Long id, DeviceWriteRequest request) {
        String oldCode = mapper.selectCodeById(id);
        Map<String, Object> row = validated(request);
        validateNetwork(row);
        validateGroup(row);
        if (mapper.countCode((String) row.get("deviceCode"), id) > 0) throw new BusinessException("设备编号已存在");
        if (mapper.update(id, row, operator()) == 0) throw new BusinessException("设备不存在或已删除");
        events.publishEvent(new DeviceMetadataChanged(java.util.Arrays.asList(oldCode, (String) row.get("deviceCode"))));
    }

    @Transactional
    public void delete(Long id) {
        String oldCode = mapper.selectCodeById(id);
        if (mapper.softDelete(id, operator()) == 0) throw new BusinessException("设备不存在或已删除");
        thingModelMapper.deleteByDevice(id);
        forwardRules.removeDevice(id);
        events.publishEvent(new DeviceMetadataChanged(List.of(oldCode)));
    }

    private Map<String, Object> validated(DeviceWriteRequest request) {
        if (request == null) throw new BusinessException("设备信息不能为空");
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("deviceCode", required(request.deviceCode(), "设备编号", 64));
        row.put("deviceName", required(request.deviceName(), "设备名称", 100));
        row.put("category", required(request.category(), "设备类型", 64));
        row.put("model", optional(request.model(), "设备型号", 100));
        row.put("manufacturer", optional(request.manufacturer(), "生产厂商", 100));
        row.put("serialNumber", optional(request.serialNumber(), "出厂序列号", 100));
        row.put("location", optional(request.location(), "安装位置", 200));
        row.put("installDate", request.installDate());
        if (request.status() != null && request.status() != 0 && request.status() != 1) throw new BusinessException("设备状态无效");
        row.put("status", request.status() == null ? 1 : request.status());
        row.put("remark", optional(request.remark(), "备注", 500));
        row.put("networkId", request.networkId());
        row.put("groupId", request.groupId());
        return row;
    }

    private void validateNetwork(Map<String, Object> row) {
        Object networkId = row.get("networkId");
        if (!(networkId instanceof Number id)) throw new BusinessException("请选择网络组件");
        if (networkMapper.selectOption(id.longValue()) == null) throw new BusinessException("网络组件不存在或已停用");
    }

    private void validateGroup(Map<String, Object> row) {
        Object groupId = row.get("groupId");
        if (groupId == null) return;
        if (!(groupId instanceof Number id)) throw new BusinessException("设备分组无效");
        if (groupMapper.selectById(id.longValue()) == null) throw new BusinessException("设备分组不存在");
    }

    private String required(String value, String label, int max) {
        String trimmed = optional(value, label, max);
        if (trimmed == null) throw new BusinessException(label + "不能为空");
        return trimmed;
    }

    private String optional(String value, String label, int max) {
        if (value == null || value.trim().isEmpty()) return null;
        String trimmed = value.trim();
        if (trimmed.length() > max) throw new BusinessException(label + "不能超过" + max + "个字符");
        return trimmed;
    }

    private String operator() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? "system" : String.valueOf(authentication.getPrincipal());
    }

    public Map<String, Map<String, Object>> getThingModelNowData(Long deviceId) {
        if (thingModelMapper.selectDevice(deviceId) == null) throw new BusinessException("设备不存在或已删除");
        Map<String, Integer> scales = precisionScales(deviceId);
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        List<DataPoint> realTimeData = timeSeriesClient.queryRealTime(String.valueOf(deviceId), null);
        if (realTimeData == null) return result;
        for (DataPoint point : realTimeData) {
            if (point.getSid() == null) continue;
            Map<String, Object> value = result.get(point.getSid());
            if (value == null || point.getTm() > ((Number) value.get("time")).longValue()) {
                result.put(point.getSid(), Map.of("value", valueOf(point.getValue(), scales, point.getSid()),
                        "time", point.getTm()));
            }
        }
        return result;
    }

    public List<Map<String, Object>> history(Long deviceId, String sensorId, long startTime, long endTime) {
        if (thingModelMapper.selectDevice(deviceId) == null) throw new BusinessException("设备不存在或已删除");
        if (startTime <= 0 || endTime <= startTime) throw new BusinessException("查询时间范围无效");
        if (sensorId != null && !sensorId.matches("[A-Za-z0-9_]{1,256}")) throw new BusinessException("物模型编码无效");
        Map<String, Integer> scales = precisionScales(deviceId);
        List<DataPoint> points = timeSeriesClient.query(String.valueOf(deviceId), sensorId, startTime, endTime);
        if (points == null) return List.of();
        return points.stream().filter(point -> point.getSid() != null)
                .map(point -> Map.<String, Object>of("code", point.getSid(),
                        "value", valueOf(point.getValue(), scales, point.getSid()), "time", point.getTm()))
                .toList();
    }

    /** 时序库只存 float，读出时按物模型步长还原小数位，否则 624.00 会变成 624.0、0.3 会带出二进制误差。 */
    private Object valueOf(Object value, Map<String, Integer> scales, String sensorCode) {
        BigDecimal decimal = MeasurementPrecision.fromValue(value,
                scales.getOrDefault(sensorCode, MeasurementPrecision.DEFAULT_SCALE));
        return decimal == null ? value : decimal;
    }

    /** 设备已绑定物模型的“扁平编码 → 小数位”映射，键与入库时的 sensorCode 一致（层级用下划线连接）。 */
    private Map<String, Integer> precisionScales(Long deviceId) {
        List<Map<String, Object>> rows = thingModelMapper.selectInboundFields(deviceId);
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) byId.put(((Number) row.get("id")).longValue(), row);
        Map<String, Integer> scales = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            List<String> codes = new java.util.ArrayList<>();
            Map<String, Object> node = row;
            while (node != null) {
                codes.add(0, (String) node.get("code"));
                Number parentId = (Number) node.get("parentId");
                node = parentId == null || parentId.longValue() == 0 ? null : byId.get(parentId.longValue());
            }
            scales.put(String.join("_", codes),
                    MeasurementPrecision.scaleOf((BigDecimal) row.get("stepValue")));
        }
        return scales;
    }
}
