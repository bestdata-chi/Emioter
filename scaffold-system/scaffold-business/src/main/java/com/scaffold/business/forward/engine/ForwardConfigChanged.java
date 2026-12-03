package com.scaffold.business.forward.engine;

import java.util.List;

/** 转发配置变更：事务提交后失效受影响设备的 Redis 路由缓存。 */
public record ForwardConfigChanged(List<Long> deviceIds) {
    public ForwardConfigChanged {
        deviceIds = deviceIds == null ? List.of() : List.copyOf(deviceIds);
    }
}
