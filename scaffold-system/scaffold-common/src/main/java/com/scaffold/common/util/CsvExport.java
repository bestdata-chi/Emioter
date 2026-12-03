package com.scaffold.common.util;

import java.util.List;

public final class CsvExport {
    private CsvExport() {
    }

    public static String render(List<String> headers, List<List<Object>> rows) {
        StringBuilder sb = new StringBuilder(String.join(",", headers)).append('\n');
        for (List<Object> row : rows) {
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(cell(row.get(i)));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static String cell(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        if (text.contains("\"")) text = text.replace("\"", "\"\"");
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text + "\"";
        }
        return text;
    }
}
