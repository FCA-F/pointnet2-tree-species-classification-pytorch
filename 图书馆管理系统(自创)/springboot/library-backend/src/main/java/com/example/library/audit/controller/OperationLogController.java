package com.example.library.audit.controller;

import com.example.library.annotation.RequireRole;
import com.example.library.common.PageResult;
import com.example.library.common.Result;
import com.example.library.audit.entity.OperationLog;
import com.example.library.audit.service.OperationLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class OperationLogController {

    private final OperationLogService operationLogService;

    @RequireRole("admin")
    @GetMapping("/operation-logs/page")
    public Result<PageResult<OperationLog>> page(
            @RequestParam(defaultValue = "1") Long page,
            @RequestParam(defaultValue = "10") Long size,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String operation,
            @RequestParam(required = false) Integer success
    ) {
        return Result.success(operationLogService.pageLogs(
                page,
                size,
                username,
                operation,
                success
        ));
    }
}

