package com.example.library.audit.service;

import com.example.library.common.PageResult;
import com.example.library.audit.entity.OperationLog;

public interface OperationLogService {

    PageResult<OperationLog> pageLogs(
            Long page,
            Long size,
            String username,
            String operation,
            Integer success
    );
}

