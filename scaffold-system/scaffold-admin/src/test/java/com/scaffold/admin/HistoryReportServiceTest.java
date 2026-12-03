package com.scaffold.admin;

import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.device.service.DeviceService;
import com.scaffold.business.device.service.HistoryReportService;
import com.scaffold.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HistoryReportServiceTest {
    private final DeviceService deviceService = mock(DeviceService.class);
    private final DeviceThingModelMapper mapper = mock(DeviceThingModelMapper.class);
    private final HistoryReportService service = new HistoryReportService(deviceService, mapper);

    private static long time(String date) {
        return LocalDate.parse(date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private void device(long id, String name) {
        when(mapper.selectDevice(id)).thenReturn(Map.of("id", id, "deviceName", name, "deviceCode", "D" + id));
    }

    private void field(String code, String name, String source, String step) {
        // 每个测点一行，parentId=0 表示顶层，扁平编码即 code。
        Map<String, Object> row = new java.util.LinkedHashMap<>();
        row.put("id", (long) code.hashCode() & 0xffff);
        row.put("parentId", 0L);
        row.put("code", code);
        row.put("name", name);
        row.put("dataType", "number");
        row.put("sourceType", source);
        row.put("unit", "℃");
        row.put("stepValue", new BigDecimal(step));
        when(mapper.selectPublicFields(1L)).thenReturn(List.of(row));
    }

    @Test
    void aggregatesDayBucketsWithDisplayPrecision() {
        device(1L, "一号设备");
        field("temp", "温度", "report", "0.1");
        long d1 = time("2026-12-01");
        long d2 = time("2026-12-02");
        when(deviceService.history(1L, null, 1L, 1000L)).thenReturn(List.of(
                point("temp", "20.2", d1), point("temp", "21.1", d1), point("temp", "30.0", d2)));

        Map<String, Object> result = service.query(1L, 1L, 1000L, "day");

        @SuppressWarnings("unchecked") List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
        assertEquals(2, rows.size());
        assertEquals("2026-12-01", rows.get(0).get("period"));
        assertEquals(1, ((BigDecimal) rows.get(0).get("max")).scale());
        assertEquals("21.1", ((BigDecimal) rows.get(0).get("max")).toPlainString());
        assertEquals("20.2", ((BigDecimal) rows.get(0).get("min")).toPlainString());
        assertEquals("20.7", ((BigDecimal) rows.get(0).get("avg")).toPlainString());
        assertEquals("设备上报", rows.get(0).get("source"));
        assertEquals("一号设备", rows.get(0).get("deviceName"));
        assertEquals(1L, rows.get(0).get("deviceId"));
        @SuppressWarnings("unchecked") List<Map<String, Object>> calculated =
                (List<Map<String, Object>>) result.get("calculated");
        assertEquals(0, calculated.size());
    }

    @Test
    void calculatedValuesAggregatedLikeReportedMeasurements() {
        // 上报值与计算值都以相同格式写时序库，报表应一并按周期汇总并在来源列区分。
        device(1L, "一号设备");
        Map<String, Object> report = new java.util.LinkedHashMap<>();
        report.put("id", 1L);
        report.put("parentId", 0L);
        report.put("code", "temp");
        report.put("name", "温度");
        report.put("dataType", "number");
        report.put("sourceType", "report");
        report.put("unit", "℃");
        report.put("stepValue", new BigDecimal("1"));
        Map<String, Object> calc = new java.util.LinkedHashMap<>(report);
        calc.put("id", 2L);
        calc.put("code", "dew");
        calc.put("name", "露点");
        calc.put("sourceType", "calculated");
        when(mapper.selectPublicFields(1L)).thenReturn(List.of(report, calc));
        long day = time("2026-12-01");
        when(deviceService.history(1L, null, 1L, 1000L)).thenReturn(List.of(
                point("temp", "20", day), point("dew", "15", day), point("dew", "17", day)));

        Map<String, Object> result = service.query(1L, 1L, 1000L, "month");

        @SuppressWarnings("unchecked") List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
        assertEquals(2, rows.size());
        assertEquals("dew", rows.get(0).get("code"));
        assertEquals("计算值", rows.get(0).get("source"));
        assertEquals("17", ((BigDecimal) rows.get(0).get("max")).toPlainString());
        assertEquals("16", ((BigDecimal) rows.get(0).get("avg")).toPlainString());
        assertEquals("设备上报", rows.get(1).get("source"));
        @SuppressWarnings("unchecked") List<Map<String, Object>> calculated =
                (List<Map<String, Object>>) result.get("calculated");
        assertEquals(1, calculated.size());
        assertEquals("dew", calculated.get(0).get("code"));
        assertEquals(7, ((String) rows.get(0).get("period")).length());
    }

    @Test
    void exportSucceedsWhenUnitMissing() throws Exception {
        // 测点单位未填时为 null：导出应成功，单位留空，且表头/元信息齐全。
        device(1L, "一号设备");
        Map<String, Object> row = new java.util.LinkedHashMap<>();
        row.put("id", 1L);
        row.put("parentId", 0L);
        row.put("code", "temp");
        row.put("name", "温度");
        row.put("dataType", "number");
        row.put("sourceType", "report");
        row.put("unit", null);
        row.put("stepValue", new BigDecimal("1"));
        when(mapper.selectPublicFields(1L)).thenReturn(List.of(row));
        when(deviceService.history(1L, null, 1L, 1000L))
                .thenReturn(List.of(point("temp", "20", time("2026-12-01"))));

        Map<String, Object> submitted = service.submitExport(1L, 1L, 1000L, "day");
        String taskId = (String) submitted.get("taskId");
        Map<String, Object> status = Map.of("status", "PENDING");
        for (int i = 0; i < 100; i++) {
            Map<String, Object> current = service.exportStatus(taskId);
            status = current;
            if ("DONE".equals(current.get("status")) || "FAILED".equals(current.get("status"))) break;
            Thread.sleep(10);
        }
        final Map<String, Object> finalStatus = status;
        assertEquals("DONE", finalStatus.get("status"), () -> "导出任务状态: " + finalStatus);
        byte[] xlsx = service.exportXlsx(taskId);
        assertTrue(xlsx.length > 0);
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb =
                     new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(xlsx))) {
            org.apache.poi.xssf.usermodel.XSSFSheet sheet = wb.getSheetAt(0);
            assertEquals("设备历史数据报表", sheet.getRow(0).getCell(0).getStringCellValue());
            assertTrue(sheet.getRow(1).getCell(0).getStringCellValue().contains("统计粒度"));
            assertEquals("统计周期", sheet.getRow(2).getCell(0).getStringCellValue());
            assertEquals("设备名称", sheet.getRow(2).getCell(1).getStringCellValue());
            assertEquals("物模型名称", sheet.getRow(2).getCell(3).getStringCellValue());
            org.apache.poi.xssf.usermodel.XSSFRow data = sheet.getRow(3);
            assertEquals("2026-12-01", data.getCell(0).getStringCellValue());
            assertEquals("一号设备", data.getCell(1).getStringCellValue());
            assertEquals("温度", data.getCell(3).getStringCellValue());
            assertEquals("", data.getCell(4).getStringCellValue());
            assertEquals(2, sheet.getNumMergedRegions());
            // 样式落地：标题居中、表头加粗、数值为数字单元格、来源列居中。
            org.apache.poi.xssf.usermodel.XSSFCellStyle titleStyle = sheet.getRow(0).getCell(0).getCellStyle();
            assertEquals(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND, titleStyle.getFillPattern());
            assertEquals(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER, titleStyle.getAlignment());
            assertTrue(sheet.getRow(2).getCell(0).getCellStyle().getFont().getBold());
            assertEquals(org.apache.poi.ss.usermodel.CellType.NUMERIC, data.getCell(5).getCellType());
            assertEquals(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER, data.getCell(8).getCellStyle().getAlignment());
        }
    }

    @Test
    void rejectsInvalidRangeAndMissingDevice() {
        assertThrows(BusinessException.class, () -> service.query(null, 2L, 1L, "day"));
        assertThrows(BusinessException.class, () -> service.query(1L, 100L, 100L, "day"));
        when(mapper.selectDevice(1L)).thenReturn(null);
        assertThrows(BusinessException.class, () -> service.query(1L, 1L, 100L, "day")); // 设备不存在
    }

    @Test
    void allDevicesQueryAggregatesPerDeviceAndMarksName() {
        // 未指定设备：汇总所有设备，各设备同名测点分桶，行带设备名。
        when(mapper.selectAllDevices()).thenReturn(List.of(
                Map.of("id", 1L, "deviceName", "一号", "deviceCode", "D1"),
                Map.of("id", 2L, "deviceName", "二号", "deviceCode", "D2")));
        Map<String, Object> report1 = new java.util.LinkedHashMap<>();
        report1.put("id", 1L); report1.put("parentId", 0L); report1.put("code", "temp");
        report1.put("name", "温度"); report1.put("dataType", "number");
        report1.put("sourceType", "report"); report1.put("unit", "℃");
        report1.put("stepValue", new BigDecimal("1"));
        when(mapper.selectPublicFields(1L)).thenReturn(List.of(report1));
        when(mapper.selectPublicFields(2L)).thenReturn(List.of(report1));
        long day = time("2026-12-01");
        when(deviceService.history(1L, null, 1L, 1000L)).thenReturn(List.of(point("temp", "20", day)));
        when(deviceService.history(2L, null, 1L, 1000L)).thenReturn(List.of(point("temp", "30", day)));

        Map<String, Object> result = service.query(null, 1L, 1000L, "day");

        @SuppressWarnings("unchecked") List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
        assertEquals(2, rows.size());
        assertEquals("一号", rows.get(0).get("deviceName"));
        assertEquals("20", ((BigDecimal) rows.get(0).get("max")).toPlainString());
        assertEquals("二号", rows.get(1).get("deviceName"));
        assertEquals("30", ((BigDecimal) rows.get(1).get("max")).toPlainString());
    }

    private static Map<String, Object> point(String code, String value, long time) {
        return Map.of("code", code, "value", new BigDecimal(value), "time", time);
    }
}
