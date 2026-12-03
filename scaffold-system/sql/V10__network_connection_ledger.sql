ALTER TABLE czy_network
    ADD COLUMN connection_status TINYINT NOT NULL DEFAULT 0 COMMENT '连接状态：0 未连接，1 已连接';

CREATE TABLE czy_network_connection (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '连接记录 ID',
    network_id BIGINT NOT NULL COMMENT '网络组件 ID',
    transport_type VARCHAR(8) NOT NULL COMMENT '连接类型：tcp、mqtt',
    remote_ip VARCHAR(64) DEFAULT NULL COMMENT 'TCP 客户端 IP',
    username VARCHAR(100) DEFAULT NULL COMMENT 'MQTT 用户名',
    client_id VARCHAR(128) DEFAULT NULL COMMENT 'MQTT Client ID',
    connected_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '连接时间',
    disconnected_at DATETIME DEFAULT NULL COMMENT '断开时间；NULL 表示仍连接',
    create_by VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    update_by VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_network_connection_active (network_id, disconnected_at),
    KEY idx_network_connection_history (network_id, connected_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='网络组件长连接记录表';
