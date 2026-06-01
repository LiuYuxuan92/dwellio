package com.rental.platform.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ForbiddenException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.contract.entity.Contract;
import com.rental.platform.contract.entity.ContractSign;
import com.rental.platform.contract.esign.EContractClient;
import com.rental.platform.contract.mapper.ContractMapper;
import com.rental.platform.contract.mapper.ContractSignMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link ContractService} 行为单元测试（任务 15.1，需求 11/20）。
 */
class ContractServiceTest {

    private ContractMapper contractMapper;
    private ContractSignMapper signMapper;
    private EContractClient eContractClient;
    private ContractService service;

    @BeforeEach
    void setUp() {
        contractMapper = mock(ContractMapper.class);
        signMapper = mock(ContractSignMapper.class);
        eContractClient = mock(EContractClient.class);
        service = new ContractService(contractMapper, signMapper, eContractClient);
    }

    private Contract contract(long id, String status) {
        Contract c = new Contract();
        c.setId(id);
        c.setOrderId(50L);
        c.setStatus(status);
        c.setGenTime(LocalDateTime.now());
        c.setSignDeadline(LocalDateTime.now().plusDays(7));
        c.setFileUrl("https://contract.local/t/50.pdf");
        return c;
    }

    @Test
    void generateDraft_createsPendingSign_withDeadline() {
        when(eContractClient.generateContractFile(anyLong(), anyString()))
                .thenReturn("https://contract.local/t1/50.pdf");
        Contract c = service.generateDraft(50L, "t1");
        assertEquals(ContractStatus.PENDING_SIGN, c.getStatus());
        org.junit.jupiter.api.Assertions.assertNotNull(c.getSignDeadline());
        verify(contractMapper).insert(any(Contract.class));
    }

    @Test
    void generateDraft_esignFailure_noRecord() {
        when(eContractClient.generateContractFile(anyLong(), anyString()))
                .thenThrow(new RuntimeException("签章生成失败"));
        assertThrows(RuntimeException.class, () -> service.generateDraft(50L, "t1"));
        verify(contractMapper, never()).insert(any(Contract.class));
    }

    @Test
    void sign_firstSigner_movesToSigned() {
        Contract c = contract(1L, ContractStatus.PENDING_SIGN);
        when(contractMapper.selectById(1L)).thenReturn(c);
        when(signMapper.selectCount(any())).thenReturn(1L); // 仅 1 人签署
        Contract result = service.sign(1L, 100L, "seal-tenant");
        assertEquals(ContractStatus.SIGNED, result.getStatus());
        verify(signMapper).insert(any(ContractSign.class));
    }

    @Test
    void sign_allParties_movesToArchivedViaEffective() {
        Contract c = contract(1L, ContractStatus.SIGNED);
        when(contractMapper.selectById(1L)).thenReturn(c);
        when(signMapper.selectCount(any())).thenReturn((long) ContractService.REQUIRED_SIGNERS);
        Contract result = service.sign(1L, 200L, "seal-agent");
        assertEquals(ContractStatus.ARCHIVED, result.getStatus());
        org.junit.jupiter.api.Assertions.assertNotNull(result.getArchivedAt());
    }

    @Test
    void sign_expiredContract_rejected() {
        Contract c = contract(1L, ContractStatus.EXPIRED);
        when(contractMapper.selectById(1L)).thenReturn(c);
        assertThrows(BusinessException.class, () -> service.sign(1L, 100L, "seal"));
        verify(signMapper, never()).insert(any(ContractSign.class));
    }

    @Test
    void expireOverdueContracts_movesOverdueToExpired() {
        Contract overdue = contract(1L, ContractStatus.PENDING_SIGN);
        overdue.setSignDeadline(LocalDateTime.now().minusDays(1));
        when(contractMapper.selectList(any())).thenReturn(List.of(overdue));
        int count = service.expireOverdueContracts(LocalDateTime.now());
        assertEquals(1, count);
        assertEquals(ContractStatus.EXPIRED, overdue.getStatus());
    }

    @Test
    void download_archived_returnsUrl() {
        Contract c = contract(1L, ContractStatus.ARCHIVED);
        when(contractMapper.selectById(1L)).thenReturn(c);
        assertEquals("https://contract.local/t/50.pdf", service.download(1L));
    }

    @Test
    void download_notArchived_rejected() {
        Contract c = contract(1L, ContractStatus.SIGNED);
        when(contractMapper.selectById(1L)).thenReturn(c);
        assertThrows(ForbiddenException.class, () -> service.download(1L));
    }

    @Test
    void download_nonExistent_throwsNotFound() {
        when(contractMapper.selectById(404L)).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.download(404L));
    }
}
