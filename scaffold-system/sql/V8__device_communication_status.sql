-- Apply after V7__network_protocol.sql.
-- communication_status: 1=已连接，2=未连接，3=未激活。
-- Existing devices have no reliable connection history and start as 未激活.
ALTER TABLE czy_device
    ADD COLUMN communication_status TINYINT NOT NULL DEFAULT 3
        COMMENT '通信状态：1 已连接，2 未连接，3 未激活'
    AFTER status;
