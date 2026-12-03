package com.scaffold.business.thingmodel.service;

import com.scaffold.common.domain.PageQuery;
import com.scaffold.common.domain.PageResult;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.common.util.CsvExport;
import com.scaffold.business.thingmodel.domain.dto.CalculationValidateRequest;
import com.scaffold.business.thingmodel.domain.dto.ThingModelWriteRequest;
import com.scaffold.business.thingmodel.service.ThingModelFormula.Formula;
import com.scaffold.system.domain.vo.IdResponse;
import com.scaffold.business.thingmodel.mapper.ThingModelMapper;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.ingest.DeviceMetadataChanged;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ThingModelService {
    private static final int MAX_DEPTH = 8;
    private static final int MAX_NODES = 500;
    private final ThingModelMapper mapper;
    private final DeviceThingModelMapper deviceThingModelMapper;
    private final ApplicationEventPublisher events;
    private final ThingModelFormula formulas;

    public ThingModelService(ThingModelMapper mapper, DeviceThingModelMapper deviceThingModelMapper,
            ApplicationEventPublisher events, ThingModelFormula formulas) {
        this.mapper = mapper;
        this.deviceThingModelMapper = deviceThingModelMapper;
        this.events = events;
        this.formulas = formulas;
    }

    public PageResult<Map<String, Object>> list(PageQuery query, String keyword, String dataType) {
        PageQuery page = query == null ? new PageQuery(null, null, null, null) : query;
        int pageNum = page.normalizedPageNum();
        int pageSize = page.normalizedPageSize();
        return PageResult.of(mapper.selectRoots(keyword, dataType, (pageNum - 1) * pageSize, pageSize),
                mapper.countRoots(keyword, dataType), pageNum, pageSize);
    }

    public Map<String, Object> detail(Long id) {
        requireRoot(id);
        List<Map<String, Object>> rows = mapper.selectTreeRows(id);
        Map<Long, Map<String, Object>> nodes = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> node = new LinkedHashMap<>(row);
            node.put("children", new ArrayList<Map<String, Object>>());
            nodes.put(((Number) row.get("id")).longValue(), node);
        }
        for (Map<String, Object> node : nodes.values()) {
            long parentId = ((Number) node.get("parentId")).longValue();
            if (parentId == 0) continue;
            Map<String, Object> parent = nodes.get(parentId);
            if (parent == null) throw new BusinessException("物模型层级数据不完整");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> children = (List<Map<String, Object>>) parent.get("children");
            children.add(node);
        }
        Map<String, Object> root = nodes.get(id);
        if (root == null) throw new BusinessException("物模型不存在");
        return root;
    }

    /** 可参与计算的数字叶子节点；计算值不能再引用计算值，从源头避免循环依赖。 */
    public List<Map<String, Object>> calculationOptions() {
        List<Map<String, Object>> rows = mapper.selectCalculationRows();
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) byId.put(((Number) row.get("id")).longValue(), row);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (!"number".equals(row.get("dataType"))
                    || !Set.of("report", "fixed").contains((String) row.get("sourceType"))) continue;
            List<String> codes = new ArrayList<>();
            List<String> names = new ArrayList<>();
            Map<String, Object> current = row;
            while (current != null) {
                codes.add(0, (String) current.get("code"));
                names.add(0, (String) current.get("name"));
                long parentId = ((Number) current.get("parentId")).longValue();
                current = parentId == 0 ? null : byId.get(parentId);
            }
            Map<String, Object> option = new LinkedHashMap<>();
            option.put("key", String.join(".", codes));
            option.put("sensorCode", String.join("_", codes));
            option.put("pathName", String.join(" / ", names));
            option.put("rootId", row.get("rootId"));
            option.put("sourceType", row.get("sourceType"));
            option.put("fixedValue", row.get("fixedValue"));
            option.put("unit", row.get("unit"));
            option.put("minValue", row.get("minValue"));
            option.put("maxValue", row.get("maxValue"));
            option.put("stepValue", row.get("stepValue"));
            result.add(option);
        }
        return result;
    }

    public Map<String, Object> validateCalculation(CalculationValidateRequest request) {
        if (request == null) throw new BusinessException("试算参数不能为空");
        Formula formula = formulas.parse(request.formula());
        Map<String, Map<String, Object>> options = calculationOptionMap();
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        List<Map<String, Object>> dependencies = new ArrayList<>();
        for (String key : formula.dependencies()) {
            Map<String, Object> option = requireCalculationOption(options, key);
            dependencies.add(option);
            BigDecimal value = "fixed".equals(option.get("sourceType"))
                    ? (BigDecimal) option.get("fixedValue")
                    : request.values() == null ? null : request.values().get(key);
            if (value == null) throw new BusinessException("请填写设备上报物模型「" + option.get("pathName") + "」的试算值");
            values.put(key, value);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("formula", formula.expression());
        result.put("result", MeasurementPrecision.round(formulas.evaluate(formula, values), request.stepValue()));
        result.put("dependencies", dependencies);
        return result;
    }

    public String export(String keyword, String dataType) {
        List<List<Object>> data = mapper.selectRoots(keyword, dataType, 0, 5000).stream()
                .map(row -> Arrays.asList(row.get("code"), row.get("name"), typeText(row.get("dataType")),
                        row.get("numberType"), sourceText(row.get("sourceType")), row.get("unit"), row.get("childCount"),
                        row.get("createTime")))
                .toList();
        return CsvExport.render(List.of("编码", "名称", "数据类型", "数字类型", "数据来源", "单位", "子节点数", "创建时间"), data);
    }

    @Transactional
    public IdResponse create(ThingModelWriteRequest request) {
        validateTree(request);
        if (mapper.countRootCode(request.code().trim(), null) > 0) throw new BusinessException("顶级物模型编码已存在");
        String operator = operator();
        Map<String, Object> row = row(request);
        mapper.insert(0L, 0L, row, operator);
        Long id = ((Number) row.get("id")).longValue();
        mapper.setRootId(id);
        insertChildren(request.children(), id, id, operator);
        return new IdResponse(id);
    }

    @Transactional
    public void update(Long id, ThingModelWriteRequest request) {
        requireRoot(id);
        List<String> affected = deviceThingModelMapper.selectDeviceCodesByRoot(id);
        validateTree(request);
        if (mapper.countRootCode(request.code().trim(), id) > 0) throw new BusinessException("顶级物模型编码已存在");
        String operator = operator();
        if (mapper.updateRoot(id, row(request), operator) == 0) throw new BusinessException("物模型不存在");
        mapper.deleteDescendants(id);
        insertChildren(request.children(), id, id, operator);
        events.publishEvent(new DeviceMetadataChanged(affected));
    }

    @Transactional
    public void delete(Long id) {
        requireRoot(id);
        List<String> affected = deviceThingModelMapper.selectDeviceCodesByRoot(id);
        deviceThingModelMapper.deleteByThingModel(id);
        mapper.deleteDescendants(id);
        if (mapper.deleteRoot(id) == 0) throw new BusinessException("物模型不存在");
        events.publishEvent(new DeviceMetadataChanged(affected));
    }

    private void insertChildren(List<ThingModelWriteRequest> children, Long rootId, Long parentId, String operator) {
        if (children == null) return;
        for (ThingModelWriteRequest child : children) {
            Map<String, Object> row = row(child);
            mapper.insert(rootId, parentId, row, operator);
            insertChildren(child.children(), rootId, ((Number) row.get("id")).longValue(), operator);
        }
    }

    private void validateTree(ThingModelWriteRequest root) {
        if (root == null) throw new BusinessException("物模型不能为空");
        int[] count = {0};
        validateNode(root, 1, count, calculationOptionMap());
    }

    private void validateNode(ThingModelWriteRequest node, int depth, int[] count,
            Map<String, Map<String, Object>> calculationOptions) {
        if (node == null) throw new BusinessException("物模型节点不能为空");
        if (depth > MAX_DEPTH) throw new BusinessException("物模型层级不能超过" + MAX_DEPTH + "层");
        if (++count[0] > MAX_NODES) throw new BusinessException("物模型节点不能超过" + MAX_NODES + "个");
        String code = required(node.code(), "编码", 50);
        if (!code.matches("[A-Za-z][A-Za-z0-9_]*")) throw new BusinessException("编码须以字母开头，只能包含字母、数字和下划线");
        if (Set.of("set", "get", "post", "property", "event", "time", "value")
                .contains(code.toLowerCase(java.util.Locale.ROOT))) throw new BusinessException("编码是物模型保留字");
        required(node.name(), "名称", 100);
        optional(node.remark(), "说明", 500);
        String mode = node.accessMode() == null ? "r" : node.accessMode();
        if (!Set.of("r", "rw").contains(mode)) throw new BusinessException("读写模式无效");
        if (node.sort() != null && node.sort() < 0) throw new BusinessException("排序不能为负数");
        List<ThingModelWriteRequest> children = node.children() == null ? List.of() : node.children();
        if ("struct".equals(node.dataType())) {
            if (children.isEmpty()) throw new BusinessException("结构体「" + node.name() + "」至少需要一个数字叶子节点");
            if (node.numberType() != null || node.fixedValue() != null || node.formula() != null
                    || node.minValue() != null || node.maxValue() != null || node.stepValue() != null
                    || node.unit() != null || node.unitName() != null
                    || (node.sourceType() != null && !"report".equals(node.sourceType()))) {
                throw new BusinessException("结构体不能配置数字规格、单位、固定值或公式");
            }
        } else if ("number".equals(node.dataType())) {
            if (!children.isEmpty()) throw new BusinessException("数字节点不能包含子节点");
            if (node.numberType() == null || !Set.of("int32", "float", "double").contains(node.numberType())) throw new BusinessException("请选择有效的数字类型");
            String source = node.sourceType() == null ? "report" : node.sourceType();
            if (!Set.of("report", "fixed", "calculated").contains(source)) throw new BusinessException("数据来源无效");
            optional(node.formula(), "计算公式", 2000);
            optional(node.unit(), "单位符号", 32);
            optional(node.unitName(), "单位名称", 64);
            checkDecimal(node.minValue(), "最小值");
            checkDecimal(node.maxValue(), "最大值");
            checkDecimal(node.stepValue(), "步长");
            checkDecimal(node.fixedValue(), "固定值");
            if (node.minValue() != null && node.maxValue() != null && node.minValue().compareTo(node.maxValue()) > 0)
                throw new BusinessException("最小值不能大于最大值");
            if (node.stepValue() != null && node.stepValue().signum() <= 0) throw new BusinessException("步长必须大于零");
            if ("fixed".equals(source) && node.fixedValue() == null) throw new BusinessException("固定值来源必须填写固定值");
            if (!"fixed".equals(source) && node.fixedValue() != null) throw new BusinessException("只有固定值来源可以填写固定值");
            if (!"calculated".equals(source) && node.formula() != null) throw new BusinessException("只有计算值来源可以填写公式");
            if ("calculated".equals(source)) {
                Formula formula = formulas.parse(node.formula());
                for (String key : formula.dependencies()) requireCalculationOption(calculationOptions, key);
            }
            if (node.fixedValue() != null && ((node.minValue() != null && node.fixedValue().compareTo(node.minValue()) < 0)
                    || (node.maxValue() != null && node.fixedValue().compareTo(node.maxValue()) > 0)))
                throw new BusinessException("固定值超出取值范围");
            if ("int32".equals(node.numberType()) && !integersWithinInt32(node)) throw new BusinessException("int32 数值规格须为 32 位整数");
        } else {
            throw new BusinessException("数据类型仅支持数字或结构体");
        }
        Set<String> siblingCodes = new HashSet<>();
        for (ThingModelWriteRequest child : children) {
            validateNode(child, depth + 1, count, calculationOptions);
            if (!siblingCodes.add(child.code().trim().toLowerCase(java.util.Locale.ROOT)))
                throw new BusinessException("同级编码重复：" + child.code());
        }
    }

    private boolean integersWithinInt32(ThingModelWriteRequest node) {
        return Arrays.asList(node.minValue(), node.maxValue(), node.stepValue(), node.fixedValue()).stream()
                .filter(value -> value != null)
                .allMatch(value -> value.stripTrailingZeros().scale() <= 0
                        && value.compareTo(BigDecimal.valueOf(Integer.MIN_VALUE)) >= 0
                        && value.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0);
    }

    private void checkDecimal(BigDecimal value, String label) {
        if (value != null && (value.precision() - value.scale() > 14 || value.scale() > 6))
            throw new BusinessException(label + "最多支持 14 位整数和 6 位小数");
    }

    private Map<String, Object> row(ThingModelWriteRequest node) {
        boolean numeric = "number".equals(node.dataType());
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", node.code().trim());
        row.put("name", node.name().trim());
        row.put("dataType", node.dataType());
        row.put("numberType", numeric ? node.numberType() : null);
        row.put("sourceType", numeric && node.sourceType() != null ? node.sourceType() : "report");
        row.put("fixedValue", numeric ? node.fixedValue() : null);
        row.put("formula", numeric && "calculated".equals(node.sourceType()) ? trim(node.formula()) : null);
        row.put("unit", numeric ? trim(node.unit()) : null);
        row.put("unitName", numeric ? trim(node.unitName()) : null);
        row.put("minValue", numeric ? node.minValue() : null);
        row.put("maxValue", numeric ? node.maxValue() : null);
        row.put("stepValue", numeric ? node.stepValue() : null);
        row.put("accessMode", node.accessMode() == null ? "r" : node.accessMode());
        row.put("required", Boolean.TRUE.equals(node.required()) ? 1 : 0);
        row.put("sort", node.sort() == null ? 0 : node.sort());
        row.put("remark", trim(node.remark()));
        return row;
    }

    private void requireRoot(Long id) {
        if (id == null || mapper.selectRootId(id) == null) throw new BusinessException("物模型不存在");
    }

    private String required(String value, String label, int max) {
        String text = optional(value, label, max);
        if (text == null) throw new BusinessException(label + "不能为空");
        return text;
    }

    private String optional(String value, String label, int max) {
        String text = trim(value);
        if (text != null && text.length() > max) throw new BusinessException(label + "不能超过" + max + "个字符");
        return text;
    }

    private String trim(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private Map<String, Map<String, Object>> calculationOptionMap() {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Map<String, Object> option : calculationOptions()) result.put((String) option.get("key"), option);
        return result;
    }

    private Map<String, Object> requireCalculationOption(Map<String, Map<String, Object>> options, String key) {
        Map<String, Object> option = options.get(key);
        if (option == null) throw new BusinessException("公式引用不存在或不是设备上报/固定值数字物模型：" + key);
        return option;
    }

    private String sourceText(Object value) {
        if ("fixed".equals(value)) return "固定值";
        if ("calculated".equals(value)) return "计算值";
        return "设备上报";
    }

    private String typeText(Object value) {
        return "struct".equals(value) ? "结构体" : "数字";
    }

    private String operator() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? "system" : String.valueOf(auth.getPrincipal());
    }
}
