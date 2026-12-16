package com.example.library.book.service;

import com.example.library.book.entity.Book;
import com.example.library.common.PageResult;

import java.util.List;

public interface BookService {

    List<Book> listBooks();//查询
    boolean addBook(Book book);//添加
    boolean updateBook(Book book);//更新
    boolean deleteBook(Long id);//删除
    PageResult<Book> pageBooks(Long page,Long size,String keyword,Long categoryId);
}

