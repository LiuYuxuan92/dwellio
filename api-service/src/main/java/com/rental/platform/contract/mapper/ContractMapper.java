package com.rental.platform.contract.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.contract.entity.Contract;
import org.apache.ibatis.annotations.Mapper;

/**
 * 合同 Mapper。访问以 {@code #{}} 参数化语句执行（需求 26.7）。
 */
@Mapper
public interface ContractMapper extends BaseMapper<Contract> {
}
