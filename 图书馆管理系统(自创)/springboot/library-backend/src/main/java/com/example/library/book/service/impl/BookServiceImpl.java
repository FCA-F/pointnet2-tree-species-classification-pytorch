package com.example.library.book.service.impl;

import com.example.library.book.entity.Book;
import com.example.library.book.mapper.BookMapper;
import com.example.library.book.service.BookService;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.library.common.PageResult;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class BookServiceImpl implements BookService {

    private final BookMapper bookMapper;

    public BookServiceImpl(BookMapper bookMapper) {
        this.bookMapper = bookMapper;
    }

    @Override//查询
    public List<Book> listBooks() {
        return bookMapper.selectList(null);
    }

    @Override//添加
    public boolean addBook(Book book){
        if(book.getStatus()==null){
            book.setStatus(1);
        }
        book.setCreateTime(LocalDateTime.now());
        book.setUpdateTime(LocalDateTime.now());
        return bookMapper.insert(book)>0;
    }

    @Override//更新
    public boolean updateBook(Book book){
        book.setUpdateTime(LocalDateTime.now());
        return bookMapper.updateById(book)>0;
    }

    @Override//删除
    public boolean deleteBook(Long id){
        return bookMapper.deleteById(id)>0;
    }

    @Override//页
    public PageResult<Book> pageBooks(Long page,Long size,String keyword,Long categoryId){
        Page<Book> bookPage=new Page<>(page,size);
        LambdaQueryWrapper<Book> wrapper=new LambdaQueryWrapper<>();
        if(StringUtils.hasText(keyword)){//有文本
            wrapper.and(item->item
                    .like(Book::getTitle,keyword)
                    .or()
                    .like(Book::getAuthor,keyword)
                    .or()
                    .like(Book::getPublisher,keyword)
                    .or()
                    .like(Book::getIsbn,keyword)
            );
        }

        if(categoryId!=null){
            wrapper.eq(Book::getCategoryId,categoryId);
        }

        wrapper.orderByAsc(Book::getId);

        Page<Book> result=bookMapper.selectPage(
                bookPage,
                wrapper
        );
        return new PageResult<>(
                result.getTotal(),//总条数
                result.getCurrent(),//当前页码
                result.getSize(),//每页条数
                result.getRecords()//当前页的数据列表
        );
    }
}

