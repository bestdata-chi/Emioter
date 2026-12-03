package com.scaffold.admin;

import com.scaffold.business.device.domain.dto.DeviceGroupWriteRequest;
import com.scaffold.business.device.mapper.DeviceGroupMapper;
import com.scaffold.business.device.service.DeviceGroupService;
import com.scaffold.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeviceGroupServiceTest {
    private final DeviceGroupMapper mapper = mock(DeviceGroupMapper.class);
    private final DeviceGroupService service = new DeviceGroupService(mapper);

    @Test
    void rejectsDeletingGroupThatStillHasDevices() {
        when(mapper.selectById(1L)).thenReturn(1L);
        when(mapper.countDevices(1L)).thenReturn(3L);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(BusinessException.class)
                .hasMessage("分组下仍有设备，请先调整设备归属");
        verify(mapper, never()).delete(1L);
    }

    @Test
    void rejectsDuplicateName() {
        when(mapper.countName("一号厂房", null)).thenReturn(1L);

        assertThatThrownBy(() -> service.create(new DeviceGroupWriteRequest("一号厂房", 1, null)))
                .isInstanceOf(BusinessException.class).hasMessage("分组名称已存在");
        verify(mapper, never()).insert(any(), eq("system"));
    }

    @Test
    void createsGroupAsEnabledByDefault() {
        doAnswer(invocation -> {
            ((Map<String, Object>) invocation.getArgument(0)).put("id", 7L);
            return 1;
        }).when(mapper).insert(any(), eq("system"));

        assertThat(service.create(new DeviceGroupWriteRequest("一号厂房", null, "  ")).id()).isEqualTo(7L);
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<Map<String, Object>> row = org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(mapper).insert(row.capture(), eq("system"));
        assertThat(row.getValue().get("name")).isEqualTo("一号厂房");
        assertThat(row.getValue().get("status")).isEqualTo(1);
        assertThat(row.getValue().get("remark")).isNull();
    }
}
