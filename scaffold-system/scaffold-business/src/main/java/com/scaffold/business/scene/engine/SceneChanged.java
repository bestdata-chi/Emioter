package com.scaffold.business.scene.engine;

/** 场景配置变更事件：事务提交后让引擎重新装配规则缓存。 */
public record SceneChanged(long sceneId) {
}
