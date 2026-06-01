package com.rental.platform.common.security;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;

/**
 * 透明加解密类型处理器：在写入数据库时对 {@link String} 明文加密为 {@code VARBINARY} 密文，
 * 读取时将密文解密还原为明文（需求 26.3）。
 *
 * <h2>使用方式（可选）</h2>
 * <p>当前实体（{@code Tenant}/{@code Agent}）的敏感字段以 {@code byte[]} 承载密文，由服务层显式调用
 * {@link FieldCipher#encrypt(String)} / {@link FieldCipher#decrypt(byte[])} 完成加解密。若希望改为
 * 由 MyBatis 透明处理，可将对应实体字段声明为 {@code String} 并标注：</p>
 * <pre>{@code
 * @TableField(value = "phone", typeHandler = EncryptedStringTypeHandler.class)
 * private String phone;
 * }</pre>
 * <p>同时在 {@code @TableName} 上设置 {@code autoResultMap = true}，使写入与读取自动经由本处理器。</p>
 *
 * <h2>密钥来源与无 DB 场景</h2>
 * <p>本处理器由 MyBatis 实例化（非 Spring Bean），通过 {@link FieldCipherHolder} 获取由 Spring 注入的
 * {@link FieldCipher} 单例。若在不存在 Spring 上下文/数据库的纯单元测试中加载本类，仅类加载不会报错；
 * 只有在真正执行加解密（调用数据库读写）时，若 {@link FieldCipher} 尚未初始化，才会抛出明确异常。</p>
 */
@MappedTypes(String.class)
@MappedJdbcTypes(value = {JdbcType.VARBINARY, JdbcType.BLOB, JdbcType.LONGVARBINARY}, includeNullJdbcType = true)
public class EncryptedStringTypeHandler extends BaseTypeHandler<String> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
            throws SQLException {
        byte[] cipher = FieldCipherHolder.require().encrypt(parameter);
        ps.setBytes(i, cipher);
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return decode(rs.getBytes(columnName));
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return decode(rs.getBytes(columnIndex));
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return decode(cs.getBytes(columnIndex));
    }

    /**
     * 将数据库读出的密文字节解密为明文，{@code null} 透传。
     *
     * @param cipher 密文字节，可为 {@code null}
     * @return 明文；入参为 {@code null} 时返回 {@code null}
     */
    private String decode(byte[] cipher) {
        if (cipher == null) {
            return null;
        }
        return FieldCipherHolder.require().decrypt(cipher);
    }
}
