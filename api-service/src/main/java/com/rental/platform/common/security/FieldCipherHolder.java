package com.rental.platform.common.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * {@link FieldCipher} 的静态持有器，为非 Spring 托管对象（如 MyBatis 实例化的
 * {@link EncryptedStringTypeHandler}）提供获取加密组件单例的桥梁。
 *
 * <p>Spring 容器启动时通过构造注入将 {@link FieldCipher} 写入静态引用；不存在 Spring 上下文时
 * （如纯单元测试仅加载类），静态引用保持为 {@code null}，仅在实际调用 {@link #require()} 执行
 * 加解密时才抛出明确异常，从而保证"无 DB/无容器场景下的可编译、可类加载"。</p>
 */
@Component
public class FieldCipherHolder {

    private static volatile FieldCipher instance;

    /**
     * 由 Spring 注入并登记 {@link FieldCipher} 单例。
     *
     * @param fieldCipher 加密组件单例
     */
    @Autowired
    public FieldCipherHolder(FieldCipher fieldCipher) {
        register(fieldCipher);
    }

    /**
     * 登记加密组件单例（包级可见，便于测试直接设置）。
     *
     * @param fieldCipher 加密组件单例
     */
    static void register(FieldCipher fieldCipher) {
        instance = fieldCipher;
    }

    /**
     * 获取已登记的加密组件单例。
     *
     * @return 加密组件单例
     * @throws IllegalStateException 当尚未初始化（无 Spring 上下文或未登记）
     */
    public static FieldCipher require() {
        FieldCipher local = instance;
        if (local == null) {
            throw new IllegalStateException(
                    "FieldCipher 尚未初始化：透明加解密需运行于 Spring 上下文中");
        }
        return local;
    }
}
