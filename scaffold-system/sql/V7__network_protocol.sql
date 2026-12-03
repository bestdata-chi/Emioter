-- Apply after V6__network_components.sql.
-- protocol: 应用层协议标识；json_passthrough 表示 JSON 透传。
-- Existing rows receive json_passthrough as the default value.
ALTER TABLE czy_network
    ADD COLUMN protocol VARCHAR(32) NOT NULL DEFAULT 'json_passthrough' COMMENT '应用层协议：json_passthrough=JSON透传'
    AFTER type;
