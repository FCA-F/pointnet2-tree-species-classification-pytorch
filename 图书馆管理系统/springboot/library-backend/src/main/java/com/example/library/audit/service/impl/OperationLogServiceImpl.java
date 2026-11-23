package com.example.library.audit.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.library.common.PageResult;
import com.example.library.audit.entity.OperationLog;
import com.example.library.audit.mapper.OperationLogMapper;
import com.example.library.audit.service.OperationLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl implements OperationLogService {

    private final OperationLogMapper operationLogMapper;

    @Override
    public PageResult<OperationLog> pageLogs(
            Long page,
            Long size,
            String username,
            String operation,
            Integer success
    ) {
        Page<OperationLog> pageParam = new Page<>(page, size);

        LambdaQueryWrapper<OperationLog> wrapper = new LambdaQueryWrapper<>();

        wrapper.like(username != null && !username.isBlank(),//条件，要不要加这个语句
                OperationLog::getUsername,//指定字段
                username);//匹配值

        wrapper.like(operation != null && !operation.isBlank(),
                OperationLog::getOperation,
                operation);

        wrapper.eq(success != null,
                OperationLog::getSuccess,
                success);

        wrapper.orderByDesc(OperationLog::getCreateTime);

        IPage<OperationLog> result = operationLogMapper.selectPage(pageParam, wrapper);

        return new PageResult<>(
                result.getTotal(),
                result.getCurrent(),
                result.getSize(),
                result.getRecords()
        );
    }
}

