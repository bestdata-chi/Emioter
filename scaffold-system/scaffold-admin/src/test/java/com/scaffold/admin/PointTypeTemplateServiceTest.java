package com.scaffold.admin;

import com.scaffold.business.industry.domain.dto.PointTypeTemplateWriteRequest;
import com.scaffold.business.industry.mapper.PointTypeTemplateMapper;
import com.scaffold.business.industry.service.PointTypeTemplateService;
import com.scaffold.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PointTypeTemplateServiceTest {
    private static final String PROJECT = "A2001012100001";
    private final PointTypeTemplateMapper mapper = mock(PointTypeTemplateMapper.class);
    private final PointTypeTemplateService service = new PointTypeTemplateService(mapper);

    @Test
    void rejectsBlankProjectId() {
        assertThatThrownBy(() -> service.create("  ", new PointTypeTemplateWriteRequest("水位", null, null, null)))
                .isInstanceOf(BusinessException.class).hasMessage("项目 ID 不能为空");
        verify(mapper, never()).insert(any(), any());
    }

    @Test
    void rejectsDuplicateNameWithinProject() {
        when(mapper.countName(PROJECT, "水位", null)).thenReturn(1L);

        assertThatThrownBy(() -> service.create(PROJECT, new PointTypeTemplateWriteRequest("水位", null, null, null)))
                .isInstanceOf(BusinessException.class).hasMessage("该测点类型名称已存在");
        verify(mapper, never()).insert(any(), any());
    }

    @Test
    void derivesOldNameFromBaseAndUsesBaseId() {
        when(mapper.selectBaseById("B1")).thenReturn(Map.of("id", "B1", "pointTypeName", "水位", "icon", "layers"));
        doAnswer(invocation -> 1).when(mapper).insert(any(), eq(PROJECT));

        String id = service.create(PROJECT, new PointTypeTemplateWriteRequest("水位", "伪造原始名", "layers", "B1"));

        ArgumentCaptor<Map<String, Object>> row = ArgumentCaptor.forClass(Map.class);
        verify(mapper).insert(row.capture(), eq(PROJECT));
        assertThat(id).isEqualTo("B1");
        assertThat(row.getValue().get("pointTypeOldName")).isEqualTo("水位");
        assertThat(row.getValue().get("isBaseTemplate")).isEqualTo(1);
        assertThat(row.getValue().get("icon")).isEqualTo("layers");
    }

    @Test
    void editedIconOverridesBaseIcon() {
        when(mapper.selectBaseById("B1")).thenReturn(Map.of("id", "B1", "pointTypeName", "水位", "icon", "layers"));
        doAnswer(invocation -> 1).when(mapper).insert(any(), eq(PROJECT));

        service.create(PROJECT, new PointTypeTemplateWriteRequest("水位", null, "activity", "B1"));

        ArgumentCaptor<Map<String, Object>> row = ArgumentCaptor.forClass(Map.class);
        verify(mapper).insert(row.capture(), eq(PROJECT));
        assertThat(row.getValue().get("icon")).isEqualTo("activity");
    }

    @Test
    void batchCreateInsertsAllRowsAsBaseTemplates() {
        when(mapper.selectBaseById("B1")).thenReturn(Map.of("id", "B1", "pointTypeName", "水位", "icon", "layers"));
        when(mapper.selectBaseById("B2")).thenReturn(Map.of("id", "B2", "pointTypeName", "内部位移"));
        doAnswer(invocation -> 1).when(mapper).insert(any(), eq(PROJECT));

        service.createBatch(PROJECT, List.of(
                new PointTypeTemplateWriteRequest("水位", null, null, "B1"),
                new PointTypeTemplateWriteRequest("内部位移", null, null, "B2")));

        ArgumentCaptor<Map<String, Object>> rows = ArgumentCaptor.forClass(Map.class);
        verify(mapper, times(2)).insert(rows.capture(), eq(PROJECT));
        assertThat(rows.getAllValues()).allSatisfy(row -> assertThat(row.get("isBaseTemplate")).isEqualTo(1));
        assertThat(rows.getAllValues().get(0).get("id")).isEqualTo("B1");
        assertThat(rows.getAllValues().get(1).get("id")).isEqualTo("B2");
        assertThat(rows.getAllValues().get(0).get("icon")).isEqualTo("layers");
        assertThat(rows.getAllValues().get(1).get("icon")).isNull();
    }

    @Test
    void batchCreateRejectsDuplicateNamesBeforeAnyInsert() {
        when(mapper.selectBaseById("B1")).thenReturn(Map.of("id", "B1", "pointTypeName", "水位"));

        assertThatThrownBy(() -> service.createBatch(PROJECT, List.of(
                new PointTypeTemplateWriteRequest("水位", null, null, "B1"),
                new PointTypeTemplateWriteRequest("水位", null, null, "B1"))))
                .isInstanceOf(BusinessException.class).hasMessage("本次新增的测点类型名称不能重复");
        verify(mapper, never()).insert(any(), any());
    }

    @Test
    void customTemplateUsesIncrementalDId() {
        when(mapper.selectMaxCustomSequence()).thenReturn(7L);
        doAnswer(invocation -> 1).when(mapper).insert(any(), eq(PROJECT));

        service.create(PROJECT, new PointTypeTemplateWriteRequest("闸站", null, null, null));

        ArgumentCaptor<Map<String, Object>> row = ArgumentCaptor.forClass(Map.class);
        verify(mapper).insert(row.capture(), eq(PROJECT));
        assertThat(row.getValue().get("id")).isEqualTo("D8");
        assertThat(row.getValue().get("pointTypeOldName")).isNull();
        assertThat(row.getValue().get("isBaseTemplate")).isEqualTo(0);
    }

    @Test
    void mixedBatchAssignsBaseIdAndSequentialCustomIds() {
        when(mapper.selectBaseById("B1")).thenReturn(Map.of("id", "B1", "pointTypeName", "水位"));
        when(mapper.selectMaxCustomSequence()).thenReturn(3L);
        doAnswer(invocation -> 1).when(mapper).insert(any(), eq(PROJECT));

        service.createBatch(PROJECT, List.of(
                new PointTypeTemplateWriteRequest("水位", null, null, "B1"),
                new PointTypeTemplateWriteRequest("流速", null, null, null),
                new PointTypeTemplateWriteRequest("流量", null, null, null)));

        ArgumentCaptor<Map<String, Object>> rows = ArgumentCaptor.forClass(Map.class);
        verify(mapper, times(3)).insert(rows.capture(), eq(PROJECT));
        assertThat(rows.getAllValues().get(0).get("id")).isEqualTo("B1");
        assertThat(rows.getAllValues().get(1).get("id")).isEqualTo("D4");
        assertThat(rows.getAllValues().get(2).get("id")).isEqualTo("D5");
    }

    @Test
    void deleteIsScopedToProject() {
        when(mapper.delete("T1", PROJECT)).thenReturn(0);
        assertThatThrownBy(() -> service.delete(PROJECT, "T1"))
                .isInstanceOf(BusinessException.class).hasMessage("测点模版不存在");
    }
}
