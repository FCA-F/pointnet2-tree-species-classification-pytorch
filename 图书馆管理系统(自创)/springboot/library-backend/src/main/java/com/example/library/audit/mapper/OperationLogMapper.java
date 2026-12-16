package com.example.library.audit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.library.audit.entity.OperationLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface OperationLogMapper extends BaseMapper<OperationLog> {
}

