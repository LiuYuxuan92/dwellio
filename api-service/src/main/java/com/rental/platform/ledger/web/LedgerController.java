package com.rental.platform.ledger.web;

import java.time.LocalDateTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.ledger.LedgerService;
import com.rental.platform.ledger.LedgerSummary;
import com.rental.platform.ledger.entity.LedgerEntry;

/**
 * 总账控制器（需求 14），暴露以下端点：
 *
 * <table border="1">
 *   <caption>总账端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>GET</td><td>{@code /admin/ledger}</td><td>区间分页查询（≤100/页，时间升序）</td><td>14.3/14.6</td></tr>
 *   <tr><td>GET</td><td>{@code /admin/ledger/summary}</td><td>区间收入/支出/净额合计</td><td>14.3/14.7</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/ledger/{id}/reverse}</td><td>冲正分录</td><td>14.5/14.8</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/admin/ledger")
public class LedgerController {

    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    /** 区间分页查询（需求 14.3/14.6）。 */
    @GetMapping
    public ApiResponse<PageResult<LedgerEntry>> query(
            @RequestParam(value = "start", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(value = "end", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(ledgerService.query(start, end, page, size));
    }

    /** 区间合计（需求 14.3/14.7）。 */
    @GetMapping("/summary")
    public ApiResponse<LedgerSummary> summary(
            @RequestParam(value = "start", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(value = "end", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ApiResponse.success(ledgerService.summarize(start, end));
    }

    /** 冲正分录（需求 14.5/14.8）。 */
    @PostMapping("/{id}/reverse")
    public ApiResponse<LedgerEntry> reverse(@PathVariable("id") Long id) {
        return ApiResponse.success(ledgerService.reverse(id));
    }
}
