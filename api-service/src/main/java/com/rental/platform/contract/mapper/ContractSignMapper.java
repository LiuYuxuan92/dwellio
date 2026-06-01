package com.rental.platform.contract.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.contract.entity.ContractSign;
import org.apache.ibatis.annotations.Mapper;

/**
 * 合同签署记录 Mapper。访问以 {@code #{}} 参数化语句执行（需求 26.7）。
 */
@Mapper
public interface ContractSignMapper extends BaseMapper<ContractSign> {
}
