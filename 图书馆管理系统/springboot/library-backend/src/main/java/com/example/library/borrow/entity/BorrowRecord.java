package com.example.library.borrow.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("borrow_record")
public class BorrowRecord {

    @TableId
    private Long id;

    private Long userId;

    private Long bookId;

    private LocalDateTime borrowTime;

    private LocalDateTime returnTime;

    /**
     * 1 借阅中，2 已归还
     */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

