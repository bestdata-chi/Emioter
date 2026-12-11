-- 基础测点模版增加图标编码，供「从基础模版生成」时预填到右侧可编辑列表。
-- 幂等：icon 列已存在时跳过。

SET @sql = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE czy_point_type_template_base ADD COLUMN icon VARCHAR(255) DEFAULT NULL COMMENT ''图标编码'' AFTER point_type_name',
        'DO 0')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'czy_point_type_template_base'
      AND COLUMN_NAME = 'icon'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
