package com.example.library.book.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;
import jakarta.validation.constraints.NotNull;//空
import jakarta.validation.constraints.DecimalMin;//浮点数
import jakarta.validation.constraints.Min;//整数
import jakarta.validation.constraints.NotBlank;//不能为空字符串

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("book")
public class Book {

    @TableId
    private Long id;

    @NotNull(message = "分类不能为空")
    private Long categoryId;

    @NotBlank(message = "书名不能为空")
    private String title;

    @NotBlank(message="作者不能为空")
    private String author;

    private String publisher;

    @NotNull(message = "ISBN不能为空")
    private String isbn;

    @NotNull(message = "价格不能为空")
    @DecimalMin(value = "0",message = "价格不能小于零")
    private BigDecimal price;

    @NotNull(message = "库存不能为空")
    @Min(value = 0,message = "库存不能小于零")
    private Integer stock;

    private Integer status;

    private String description;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

