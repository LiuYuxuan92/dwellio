/**
 * 审计（audit）子包：只追加（append-only）审计组件。
 *
 * <p>职责：为账户状态变更（需求 9.8）、权限变更（需求 13.5）与订单状态流转（需求 21.7）等事件
 * 提供统一、可复用的审计写入与查询能力。审计记录包含操作人标识、操作时间（精确到秒）、
 * 变更前状态与变更后状态四要素。</p>
 *
 * <h2>append-only 契约</h2>
 * <p>本组件在 API 层<b>仅暴露追加（append/insert）与查询（read/query）</b>方法，
 * <b>不暴露任何修改（UPDATE）或删除（DELETE）</b>操作；审计记录一经写入即不可被修改或删除。
 * 运行时无法在无数据库的情况下证明"DB 层不存在物理删除"，故该不变量在 API 层以"无修改/删除方法"
 * 强制约束，并约定在部署阶段通过数据库触发器/账号权限（撤销 UPDATE/DELETE 授权）予以加固。</p>
 *
 * @see com.rental.platform.common.audit.AuditService
 * @see com.rental.platform.common.audit.AuditAction
 */
package com.rental.platform.common.audit;
