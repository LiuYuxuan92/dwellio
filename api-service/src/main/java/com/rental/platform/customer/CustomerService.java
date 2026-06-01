package com.rental.platform.customer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.customer.entity.Ticket;
import com.rental.platform.customer.mapper.TicketMapper;

/**
 * 客服服务（CustomerService，需求 4.6/4.7）。
 *
 * <p>承载在线咨询会话与投诉工单：</p>
 * <ul>
 *   <li><b>在线咨询</b>（需求 4.6）：创建咨询会话，将消息转发至经纪人/客服（转发由通知服务承载，
 *       此处提供会话语义占位）。</li>
 *   <li><b>投诉工单</b>（需求 4.7）：内容 1–500 字符，生成<b>唯一</b>工单号，初始状态"待处理"。</li>
 * </ul>
 */
@Service
public class CustomerService {

    /** 工单内容最大长度（需求 4.7）。 */
    public static final int CONTENT_MAX_LENGTH = 500;

    /** 工单状态：待处理。 */
    public static final String STATUS_PENDING = "PENDING";

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final TicketMapper ticketMapper;

    public CustomerService(TicketMapper ticketMapper) {
        this.ticketMapper = Objects.requireNonNull(ticketMapper, "ticketMapper 不能为空");
    }

    /**
     * 创建投诉工单：内容 1–500 字符，生成唯一工单号，初始"待处理"（需求 4.7）。
     *
     * @param tenantId 承租人 ID
     * @param content  工单内容（1–500 字符）
     * @return 已创建的工单
     */
    @Transactional
    public Ticket createTicket(Long tenantId, String content) {
        if (tenantId == null) {
            throw new ValidationException("承租人标识不能为空");
        }
        if (content == null || content.trim().isEmpty()) {
            throw new ValidationException("工单内容不能为空");
        }
        if (content.length() > CONTENT_MAX_LENGTH) {
            throw new ValidationException("工单内容长度不得超过 " + CONTENT_MAX_LENGTH + " 字符");
        }

        // 生成唯一工单号；唯一索引 uk_ticket_no 兜底并发冲突，最多重试若干次
        for (int attempt = 0; attempt < 5; attempt++) {
            Ticket ticket = new Ticket();
            ticket.setTenantId(tenantId);
            ticket.setTicketNo(generateTicketNo());
            ticket.setContent(content);
            ticket.setStatus(STATUS_PENDING);
            LocalDateTime now = LocalDateTime.now();
            ticket.setCreatedAt(now);
            ticket.setUpdatedAt(now);
            try {
                ticketMapper.insert(ticket);
                return ticket;
            } catch (DuplicateKeyException e) {
                // 工单号冲突，重试生成
                if (attempt == 4) {
                    throw e;
                }
            }
        }
        throw new IllegalStateException("无法生成唯一工单号");
    }

    /**
     * 创建在线咨询会话（需求 4.6）：返回会话标识，消息转发由通知/IM 通道承载。
     *
     * @param tenantId 承租人 ID
     * @param targetId 目标（经纪人/客服）标识
     * @return 咨询会话标识
     */
    public String openConsultation(Long tenantId, Long targetId) {
        if (tenantId == null || targetId == null) {
            throw new ValidationException("咨询会话双方标识不能为空");
        }
        return "consult-" + tenantId + "-" + targetId + "-" + System.currentTimeMillis();
    }

    /** 生成唯一工单号：时间戳（毫秒）+ 4 位随机后缀。 */
    private static String generateTicketNo() {
        int suffix = ThreadLocalRandom.current().nextInt(1000, 10000);
        return "TK" + LocalDateTime.now().format(NO_FMT) + suffix;
    }
}
