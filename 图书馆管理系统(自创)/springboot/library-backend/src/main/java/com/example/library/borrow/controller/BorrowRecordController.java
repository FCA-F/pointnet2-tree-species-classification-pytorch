package com.example.library.borrow.controller;

import com.example.library.annotation.LogOperation;
import com.example.library.annotation.RequireRole;
import com.example.library.common.Result;
import com.example.library.common.util.JwtUtil;
import com.example.library.borrow.entity.BorrowRecord;
import com.example.library.borrow.service.BorrowRecordService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class BorrowRecordController {

    private final BorrowRecordService borrowRecordService;
    private final JwtUtil jwtUtil;

    public BorrowRecordController(
            BorrowRecordService borrowRecordService,
            JwtUtil jwtUtil
    ) {
        this.borrowRecordService = borrowRecordService;
        this.jwtUtil = jwtUtil;
    }

    //查询借阅表内容

    @RequireRole("admin")
    @GetMapping("/borrow-records")
    public Result<List<BorrowRecord>> list() {
        return Result.success(borrowRecordService.list());
    }

    //借书
    @LogOperation("借阅图书")
    @PostMapping("/books/{bookId}/borrow")
    public Result<Void> borrowBook(
            @PathVariable Long bookId,
            HttpServletRequest request
    ) {
        String authorization = request.getHeader("Authorization");
        String token = authorization.substring(7);
        Long userId = jwtUtil.getUserId(token);

        return borrowRecordService.borrowBook(userId, bookId);
    }

    //还书
    @LogOperation("归还图书")
    @PostMapping("/borrow-records/{recordId}/return")
    public Result<Void> returnBook(
            @PathVariable Long recordId,
            HttpServletRequest request
    ) {
        String authorization = request.getHeader("Authorization");
        String token = authorization.substring(7);
        Long userId = jwtUtil.getUserId(token);

        return borrowRecordService.returnBook(userId, recordId);
    }

    //查询我的借阅表
    @GetMapping("/borrow-records/my")
    public Result<List<BorrowRecord>> listMyRecords(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        String token = authorization.substring(7);
        Long userId = jwtUtil.getUserId(token);

        return Result.success(borrowRecordService.listMyRecords(userId));
    }
}

