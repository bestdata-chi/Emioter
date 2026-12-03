package com.scaffold.common.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CsvExportTest {
    @Test
    void quotesCommasQuotesAndLineBreaks() {
        String csv = CsvExport.render(List.of("名称", "备注"), List.of(List.of("设备,一号", "甲\"乙\n丙")));
        assertThat(csv).isEqualTo("名称,备注\n\"设备,一号\",\"甲\"\"乙\n丙\"\n");
    }
}
