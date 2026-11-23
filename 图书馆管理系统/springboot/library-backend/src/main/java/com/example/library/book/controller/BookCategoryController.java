package com.example.library.book.controller;

import com.example.library.common.Result;
import com.example.library.book.entity.BookCategory;
import com.example.library.book.service.BookCategoryService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Validated
public class BookCategoryController {
    private final BookCategoryService bookCategoryService;

    public BookCategoryController(BookCategoryService bookCategoryService){
        this.bookCategoryService=bookCategoryService;
    }

    @GetMapping("/categories")
    public Result<List<BookCategory>> list(){
        return Result.success(bookCategoryService.listCategories());
    }
}


