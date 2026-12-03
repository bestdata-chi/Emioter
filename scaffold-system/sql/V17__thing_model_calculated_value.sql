-- 在已执行 V16__data_center_menu.sql 后执行。
-- 为数字物模型增加 calculated（计算值）来源及公式；公式只能引用设备上报或固定值数字物模型，不能包含数字常量。

ALTER TABLE czy_thing_model
    ADD COLUMN formula VARCHAR(2000) DEFAULT NULL COMMENT '计算公式；仅来源为 calculated 的数字节点使用，引用格式为 root.child' AFTER fixed_value,
    MODIFY COLUMN source_type VARCHAR(16) NOT NULL DEFAULT 'report' COMMENT '数据来源：report 设备上报、fixed 固定值、calculated 计算值；结构体为 report';
