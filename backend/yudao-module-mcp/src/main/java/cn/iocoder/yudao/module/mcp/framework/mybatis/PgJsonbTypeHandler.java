package cn.iocoder.yudao.module.mcp.framework.mybatis;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.baomidou.mybatisplus.extension.handlers.AbstractJsonTypeHandler;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.postgresql.util.PGobject;

import java.lang.reflect.Field;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

/**
 * PostgreSQL JSONB 通用 MyBatis-Plus TypeHandler
 *
 * 读取时按字段泛型反序列化 JSON，写入时使用 {@link PGobject} (type = "jsonb") 避免 PG 类型不匹配异常。
 */
@MappedJdbcTypes(JdbcType.OTHER)
public class PgJsonbTypeHandler<T> extends AbstractJsonTypeHandler<T> {

    public PgJsonbTypeHandler(Class<?> type) {
        super(type);
    }

    public PgJsonbTypeHandler(Class<?> type, Field field) {
        super(type, field);
    }

    @Override
    public void setParameter(PreparedStatement ps, int i, T parameter, JdbcType jdbcType) throws SQLException {
        if (parameter == null) {
            ps.setNull(i, Types.OTHER);
            return;
        }
        setNonNullParameter(ps, i, parameter, jdbcType);
    }

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, T parameter, JdbcType jdbcType) throws SQLException {
        PGobject pgObject = new PGobject();
        pgObject.setType("jsonb");
        pgObject.setValue(toJson(parameter));
        ps.setObject(i, pgObject);
    }

    @Override
    public T parse(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            ObjectMapper objectMapper = JsonUtils.getObjectMapper();
            JavaType javaType = objectMapper.getTypeFactory().constructType(getFieldType());
            return objectMapper.readValue(json, javaType);
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to deserialize JSONB column: " + json, e);
        }
    }

    @Override
    public String toJson(T obj) {
        try {
            return JsonUtils.getObjectMapper().writeValueAsString(obj);
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to serialize object to JSONB", e);
        }
    }

}
