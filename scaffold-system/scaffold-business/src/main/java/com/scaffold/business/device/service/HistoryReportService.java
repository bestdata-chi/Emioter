package com.scaffold.business.device.service;

import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.thingmodel.service.MeasurementPrecision;
import com.scaffold.common.exception.BusinessException;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 历史报表：按设备测点做日/月汇总（最大/最小/均值），导出异步执行并生成带样式的 Excel。
 *
 * <p>汇总口径：上报值与计算值都写时序库、格式一致，二者都参与日/月汇总，来源列区分。
 * 计算值依赖缺失时该条不入库，因而也无汇总行。导出任务表在进程内，单实例部署下重启即清空。</p>
 */
@Service
public class HistoryReportService {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter EXPORT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final int MAX_POINTS = 500_000;
    private static final List<String> HEADERS = List.of("统计周期", "设备名称", "测点编码", "物模型名称", "单位", "最大值", "最小值", "平均值", "来源");
    private static final int[] COLUMN_WIDTHS = {14, 18, 18, 18, 8, 12, 12, 12, 12};

    // 报表配色：石板蓝标题、青蓝表头、琥珀标示计算值、浅灰蓝隔行、墨灰正文。
    private static final XSSFColor C_TITLE_BG = color("1E3A5F");
    private static final XSSFColor C_HEADER_BG = color("2E7D8F");
    private static final XSSFColor C_STRIPE_BG = color("F4F7FA");
    private static final XSSFColor C_META_BG = color("EEF2F6");
    private static final XSSFColor C_INK = color("1F2933");
    private static final XSSFColor C_WHITE = color("FFFFFF");
    private static final XSSFColor C_CALC = color("B07219");
    private static final XSSFColor C_REPORT = color("2E7D8F");
    private static final XSSFColor C_CALC_BG = color("FDF5E8");

    private final DeviceService deviceService;
    private final DeviceThingModelMapper thingModelMapper;
    // shortcut: 进程内单线程池 + 内存任务表，重启丢任务；多实例部署时需换共享任务表与队列。
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "history-report-export");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, ExportTask> tasks = new ConcurrentHashMap<>();

    public HistoryReportService(DeviceService deviceService, DeviceThingModelMapper thingModelMapper) {
        this.deviceService = deviceService;
        this.thingModelMapper = thingModelMapper;
    }

    /** 查询汇总；deviceId 为 null 表示全部设备；granularity 仅接受 day / month，其它值按 day。 */
    public Map<String, Object> query(Long deviceId, long startTime, long endTime, String granularity) {
        validate(deviceId, startTime, endTime);
        String gran = "month".equals(granularity) ? "month" : "day";
        Map<String, Aggregation> groups = new LinkedHashMap<>();
        List<Map<String, Object>> calculated = new ArrayList<>();
        int totalPoints = 0;
        for (DeviceRef device : devices(deviceId)) {
            List<Map<String, Object>> points = deviceService.history(device.id(), null, startTime, endTime);
            if (points == null || points.isEmpty()) continue;
            totalPoints += points.size();
            if (totalPoints > MAX_POINTS) throw new BusinessException("时间范围内数据量过大，请缩小查询区间");

            Map<String, Field> fields = fields(device.id());
            for (Map<String, Object> point : points) {
                String code = (String) point.get("code");
                Field field = fields.get(code);
                if (field == null || field.scale == null) continue;
                if (!(point.get("value") instanceof BigDecimal value)) continue;
                String period = period(((Number) point.get("time")).longValue(), gran);
                String key = device.id() + "\u0000" + code + "\u0000" + period;
                groups.computeIfAbsent(key, k -> new Aggregation(device, code, period, field)).add(value);
            }
            fields.values().stream().filter(f -> f.calculated)
                    .map(f -> f.toRow(device))
                    .forEach(calculated::add);
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Aggregation group : groups.values()) rows.add(group.toRow());
        rows.sort((a, b) -> {
            int c = ((String) a.get("deviceName")).compareTo((String) b.get("deviceName"));
            if (c != 0) return c;
            c = ((String) a.get("period")).compareTo((String) b.get("period"));
            return c != 0 ? c : ((String) a.get("code")).compareTo((String) b.get("code"));
        });
        return result(deviceId, gran, rows, calculated);
    }

    /** 设备集合：指定设备时只取一台，未指定时取全部未删除设备（时序库查询需逐台设备 ID）。 */
    private List<DeviceRef> devices(Long deviceId) {
        if (deviceId != null) {
            Map<String, Object> row = thingModelMapper.selectDevice(deviceId);
            if (row == null) throw new BusinessException("设备不存在或已删除");
            return List.of(new DeviceRef(deviceId, text(row.get("deviceName")), text(row.get("deviceCode"))));
        }
        return thingModelMapper.selectAllDevices().stream()
                .map(row -> new DeviceRef(((Number) row.get("id")).longValue(),
                        text(row.get("deviceName")), text(row.get("deviceCode"))))
                .toList();
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /** 提交异步导出，立即返回任务号；实际汇总与 Excel 生成在后台线程执行。 */
    public Map<String, Object> submitExport(Long deviceId, long startTime, long endTime, String granularity) {
        validate(deviceId, startTime, endTime);
        String gran = "month".equals(granularity) ? "month" : "day";
        String taskId = UUID.randomUUID().toString().replace("-", "");
        ExportTask task = new ExportTask();
        tasks.put(taskId, task);
        executor.execute(() -> {
            try {
                task.status = "RUNNING";
                Map<String, Object> report = query(deviceId, startTime, endTime, gran);
                task.xlsx = renderXlsx(report, meta(deviceId, startTime, endTime, gran));
                task.status = "DONE";
            } catch (RuntimeException ex) {
                task.status = "FAILED";
                task.error = ex.getMessage() == null ? "导出失败" : ex.getMessage();
            }
        });
        return Map.of("taskId", taskId, "status", task.status);
    }

    public Map<String, Object> exportStatus(String taskId) {
        ExportTask task = task(taskId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("taskId", taskId);
        out.put("status", task.status);
        if ("DONE".equals(task.status)) out.put("downloadUrl", "/api/data-monitor/report/export/" + taskId + "/download");
        if ("FAILED".equals(task.status)) out.put("error", task.error);
        return out;
    }

    public byte[] exportXlsx(String taskId) {
        ExportTask task = task(taskId);
        if (!"DONE".equals(task.status)) throw new BusinessException("报表尚未生成完成");
        return task.xlsx;
    }

    private ExportMeta meta(Long deviceId, long startTime, long endTime, String gran) {
        String name = "全部设备";
        String code = "";
        if (deviceId != null) {
            Map<String, Object> device = thingModelMapper.selectDevice(deviceId);
            name = device == null || device.get("deviceName") == null ? "" : String.valueOf(device.get("deviceName"));
            code = device == null || device.get("deviceCode") == null ? "" : String.valueOf(device.get("deviceCode"));
        }
        return new ExportMeta(name, code, startTime, endTime,
                "month".equals(gran) ? "按月汇总" : "按日汇总",
                LocalDateTime.now(ZONE).format(EXPORT_TIME));
    }

    private ExportTask task(String taskId) {
        if (taskId == null || taskId.isBlank()) throw new BusinessException("任务号不能为空");
        ExportTask task = tasks.get(taskId);
        if (task == null) throw new BusinessException("导出任务不存在或已过期");
        return task;
    }

    private void validate(Long deviceId, long startTime, long endTime) {
        if (deviceId != null && deviceId <= 0) throw new BusinessException("设备参数无效");
        if (startTime <= 0 || endTime <= startTime) throw new BusinessException("查询时间范围无效");
    }

    /** 扁平编码 → 字段元信息；拼接规则与实时/历史接口一致（层级用下划线连接）。 */
    private Map<String, Field> fields(Long deviceId) {
        List<Map<String, Object>> rows = thingModelMapper.selectPublicFields(deviceId);
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) byId.put(((Number) row.get("id")).longValue(), row);
        Map<String, Field> fields = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            List<String> codes = new ArrayList<>();
            Map<String, Object> node = row;
            while (node != null) {
                codes.add(0, (String) node.get("code"));
                Number parentId = (Number) node.get("parentId");
                node = parentId == null || parentId.longValue() == 0 ? null : byId.get(parentId.longValue());
            }
            String code = String.join("_", codes);
            String type = (String) row.get("dataType");
            if (!"number".equals(type)) continue;
            fields.put(code, new Field(code, (String) row.get("name"), (String) row.get("unit"),
                    "calculated".equals(row.get("sourceType")),
                    MeasurementPrecision.scaleOf((BigDecimal) row.get("stepValue"))));
        }
        return fields;
    }

    private String period(long time, String gran) {
        LocalDate date = Instant.ofEpochMilli(time).atZone(ZONE).toLocalDate();
        return gran.equals("month") ? date.format(MONTH) : date.format(DAY);
    }

    private Map<String, Object> result(Long deviceId, String gran, List<Map<String, Object>> rows,
            List<Map<String, Object>> calculated) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("deviceId", deviceId);
        out.put("granularity", gran);
        out.put("rows", rows);
        out.put("calculated", calculated);
        return out;
    }

    /**
     * 生成带样式的 Excel：标题行 → 元信息行（设备/区间/粒度/生成时间）→ 表头 → 数据行。
     * 冻结前三行、自动筛选、隔行底色，来源列区分设备上报与计算值。
     */
    private static byte[] renderXlsx(Map<String, Object> report, ExportMeta meta) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = wb.createSheet("历史报表");
            for (int i = 0; i < COLUMN_WIDTHS.length; i++) sheet.setColumnWidth(i, COLUMN_WIDTHS[i] * 256);

            CellStyle titleStyle = baseStyle(wb, C_TITLE_BG, C_WHITE, 15, true, HorizontalAlignment.CENTER);
            CellStyle metaStyle = baseStyle(wb, C_META_BG, C_INK, 10, false, HorizontalAlignment.CENTER);
            CellStyle headerStyle = baseStyle(wb, C_HEADER_BG, C_WHITE, 11, true, HorizontalAlignment.CENTER);
            CellStyle plainStyle = baseStyle(wb, C_WHITE, C_INK, 10, false, HorizontalAlignment.LEFT);
            CellStyle stripeStyle = baseStyle(wb, C_STRIPE_BG, C_INK, 10, false, HorizontalAlignment.LEFT);
            CellStyle plainNum = baseStyle(wb, C_WHITE, C_INK, 10, false, HorizontalAlignment.RIGHT);
            CellStyle stripeNum = baseStyle(wb, C_STRIPE_BG, C_INK, 10, false, HorizontalAlignment.RIGHT);
            CellStyle plainCalc = baseStyle(wb, C_WHITE, C_CALC, 10, true, HorizontalAlignment.CENTER);
            CellStyle stripeCalc = baseStyle(wb, C_CALC_BG, C_CALC, 10, true, HorizontalAlignment.CENTER);
            CellStyle plainSource = baseStyle(wb, C_WHITE, C_REPORT, 10, false, HorizontalAlignment.CENTER);
            CellStyle stripeSource = baseStyle(wb, C_STRIPE_BG, C_REPORT, 10, false, HorizontalAlignment.CENTER);

            Row titleRow = sheet.createRow(0);
            titleRow.setHeightInPoints(34);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("设备历史数据报表");
            titleCell.setCellStyle(titleStyle);
            for (int c = 1; c < HEADERS.size(); c++) titleRow.createCell(c).setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, HEADERS.size() - 1));

            Row metaRow = sheet.createRow(1);
            metaRow.setHeightInPoints(26);
            Cell metaCell = metaRow.createCell(0);
            metaCell.setCellValue(String.format("设备：%s（%s）    统计粒度：%s    查询区间：%s ~ %s    生成时间：%s",
                    meta.deviceName(), meta.deviceCode(), meta.granularity(),
                    Instant.ofEpochMilli(meta.startTime()).atZone(ZONE).format(EXPORT_TIME),
                    Instant.ofEpochMilli(meta.endTime()).atZone(ZONE).format(EXPORT_TIME), meta.generatedAt()));
            metaCell.setCellStyle(metaStyle);
            for (int c = 1; c < HEADERS.size(); c++) metaRow.createCell(c).setCellStyle(metaStyle);
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, HEADERS.size() - 1));

            Row headerRow = sheet.createRow(2);
            headerRow.setHeightInPoints(26);
            for (int c = 0; c < HEADERS.size(); c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(HEADERS.get(c));
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 3;
            for (Object item : (List<?>) report.get("rows")) {
                @SuppressWarnings("unchecked") Map<String, Object> row = (Map<String, Object>) item;
                Row dataRow = sheet.createRow(rowIndex++);
                dataRow.setHeightInPoints(22);
                boolean stripe = (rowIndex & 1) == 0;
                boolean calculated = "计算值".equals(row.get("source"));
                CellStyle text = stripe ? stripeStyle : plainStyle;
                CellStyle num = stripe ? stripeNum : plainNum;
                setCell(dataRow, 0, row.get("period"), text);
                setCell(dataRow, 1, row.get("deviceName"), text);
                setCell(dataRow, 2, row.get("code"), text);
                setCell(dataRow, 3, row.get("name"), text);
                setCell(dataRow, 4, row.get("unit"), text);
                setNumber(dataRow, 5, row.get("max"), num);
                setNumber(dataRow, 6, row.get("min"), num);
                setNumber(dataRow, 7, row.get("avg"), num);
                Cell sourceCell = dataRow.createCell(8);
                sourceCell.setCellValue(String.valueOf(row.get("source")));
                sourceCell.setCellStyle(calculated ? (stripe ? stripeCalc : plainCalc) : (stripe ? stripeSource : plainSource));
            }

            sheet.createFreezePane(0, 3);
            if (rowIndex > 3) sheet.setAutoFilter(new CellRangeAddress(2, rowIndex - 1, 0, HEADERS.size() - 1));
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new BusinessException("生成 Excel 失败：" + ex.getMessage());
        }
    }

    private static void setCell(Row row, int column, Object value, CellStyle style) {
        Cell cell = row.createCell(column);
        if (value != null) cell.setCellValue(String.valueOf(value));
        cell.setCellStyle(style);
    }

    private static void setNumber(Row row, int column, Object value, CellStyle style) {
        Cell cell = row.createCell(column);
        if (value instanceof BigDecimal decimal) cell.setCellValue(decimal.doubleValue());
        cell.setCellStyle(style);
    }

    private static CellStyle baseStyle(XSSFWorkbook wb, XSSFColor bg, XSSFColor fg, int size, boolean bold,
            HorizontalAlignment align) {
        XSSFCellStyle style = wb.createCellStyle();
        style.setFillForegroundColor(bg);
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(align);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        XSSFFont font = wb.createFont();
        font.setFontName("微软雅黑");
        font.setFontHeightInPoints((short) size);
        font.setBold(bold);
        font.setColor(fg);
        style.setFont(font);
        return style;
    }

    private static XSSFColor color(String hex) {
        return new XSSFColor(new byte[]{(byte) Integer.parseInt(hex.substring(0, 2), 16),
                (byte) Integer.parseInt(hex.substring(2, 4), 16),
                (byte) Integer.parseInt(hex.substring(4, 6), 16)}, null);
    }

    private record ExportMeta(String deviceName, String deviceCode, long startTime, long endTime,
                              String granularity, String generatedAt) {
    }

    private record DeviceRef(Long id, String name, String code) {
    }

    private record Field(String code, String name, String unit, boolean calculated, Integer scale) {
        Map<String, Object> toRow(DeviceRef device) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("deviceId", device.id());
            row.put("deviceName", device.name());
            row.put("code", code);
            row.put("name", name);
            row.put("unit", unit);
            return row;
        }
    }

    private static final class Aggregation {
        private final DeviceRef device;
        private final String code;
        private final String period;
        private final Field field;
        private BigDecimal max;
        private BigDecimal min;
        private BigDecimal sum = BigDecimal.ZERO;
        private int count;

        private Aggregation(DeviceRef device, String code, String period, Field field) {
            this.device = device;
            this.code = code;
            this.period = period;
            this.field = field;
        }

        private void add(BigDecimal value) {
            max = max == null || value.compareTo(max) > 0 ? value : max;
            min = min == null || value.compareTo(min) < 0 ? value : min;
            sum = sum.add(value);
            count++;
        }

        private Map<String, Object> toRow() {
            BigDecimal avg = sum.divide(BigDecimal.valueOf(count), field.scale(), RoundingMode.HALF_UP)
                    .setScale(field.scale(), RoundingMode.HALF_UP);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("period", period);
            row.put("deviceId", device.id());
            row.put("deviceName", device.name());
            row.put("code", code);
            row.put("name", field.name());
            row.put("unit", field.unit());
            row.put("max", max.setScale(field.scale(), RoundingMode.HALF_UP));
            row.put("min", min.setScale(field.scale(), RoundingMode.HALF_UP));
            row.put("avg", avg);
            row.put("source", field.calculated() ? "计算值" : "设备上报");
            return row;
        }
    }

    private static final class ExportTask {
        private volatile String status = "PENDING";
        private volatile byte[] xlsx;
        private volatile String error;
    }
}
