package com.example.library.book.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("book_category")
public class BookCategory {
    private long id;
    private String name;
    private Integer sort;
}


