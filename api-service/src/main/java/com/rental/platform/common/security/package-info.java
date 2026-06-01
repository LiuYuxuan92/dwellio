/**
 * 安全公共组件包：敏感字段可逆加密（{@link com.rental.platform.common.security.FieldCipher}）、
 * 展示脱敏（{@link com.rental.platform.common.security.MaskUtil}）及其 MyBatis 透明加解密类型处理器
 * （{@link com.rental.platform.common.security.EncryptedStringTypeHandler}）。
 *
 * <p>对应需求 26.3（敏感字段加密存储）与 26.4（敏感字段脱敏展示），
 * 校验属性 Property 38（加密往返）与 Property 39（脱敏规则）。</p>
 */
package com.rental.platform.common.security;
