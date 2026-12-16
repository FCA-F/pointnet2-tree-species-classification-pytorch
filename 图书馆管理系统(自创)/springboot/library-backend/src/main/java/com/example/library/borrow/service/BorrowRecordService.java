package com.example.library.borrow.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.example.library.common.Result;
import com.example.library.borrow.entity.BorrowRecord;

import java.util.List;

public interface BorrowRecordService extends IService<BorrowRecord> {

    Result<Void> borrowBook(Long userId, Long bookId);
    Result<Void> returnBook(Long userId, Long recordId);
    List<BorrowRecord> listMyRecords(Long userId);
}

