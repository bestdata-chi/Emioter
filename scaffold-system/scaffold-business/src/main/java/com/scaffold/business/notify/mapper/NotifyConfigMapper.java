package com.scaffold.business.notify.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface NotifyConfigMapper {

    @Select("SELECT config_value FROM sys_config WHERE config_key = #{key}")
    String selectValue(@Param("key") String key);

    @Insert("""
            INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
            VALUES (#{name}, #{key}, #{value}, 'N', 1, #{remark}, #{operator}, #{operator})
            ON DUPLICATE KEY UPDATE config_value = VALUES(config_value), update_by = VALUES(update_by)
            """)
    int upsert(@Param("key") String key, @Param("name") String name, @Param("value") String value,
            @Param("remark") String remark, @Param("operator") String operator);
}
