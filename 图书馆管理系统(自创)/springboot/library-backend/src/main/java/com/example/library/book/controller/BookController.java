package com.example.library.book.controller;

import com.example.library.annotation.LogOperation;
import com.example.library.common.Result;//结果格式
import com.example.library.common.PageResult;
import com.example.library.book.entity.Book;//书实体
import com.example.library.book.service.BookService;//服务
import com.example.library.annotation.RequireRole;

import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;//验证
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;

@RestController
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping("/books")//查询
    public Result<List<Book>> list() {
        return Result.success(bookService.listBooks());
    }

    @LogOperation("新增图书")
    @RequireRole("admin")
    @PostMapping("/books")//插入
    public Result<Void> add(@Valid @RequestBody Book book){
        return bookService.addBook(book)?
                Result.success():Result.error(500,"新增失败");
    }

    @LogOperation("修改图书")
    @RequireRole("admin")
    @PutMapping("/books/{id}")//修改
    public  Result<Void> update(@PathVariable Long id,@Valid @RequestBody Book book){
        book.setId(id);
        return bookService.updateBook(book)?
                Result.success():Result.error(500,"更新失败");
    }

    @LogOperation("删除图书")
    @RequireRole("admin")
    @DeleteMapping("/books/{id}")//删除
    public  Result<Void> delete(@PathVariable Long id){
        return bookService.deleteBook(id)?
                Result.success():Result.error(500,"删除失败");
    }

    @GetMapping("/books/page")//分页查询，参数按名字匹配
    public Result<PageResult<Book>> page(
            @RequestParam(defaultValue = "1")
            @Min(value=1,message = "页码不能小于1")
            Long page,

            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "每页条数不能小于 1")
            @Max(value = 50, message = "每页条数不能大于 50")
            Long size,

            @RequestParam(required = false)
            @Size(max = 50, message = "搜索关键字不能超过 50 个字符")
            String keyword,

            @RequestParam(required = false)
            @Min(value = 1, message = "分类ID不能小于 1")
            Long categoryId
    ){
        return Result.success(bookService.pageBooks(page,size,keyword,categoryId));
    }
}

