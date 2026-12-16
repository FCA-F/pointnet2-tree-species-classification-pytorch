package com.example.library.book.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.library.book.entity.Book;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface BookMapper extends BaseMapper<Book> {

    //原子扣库存，防止并发问题
    @Update("""
            UPDATE book
            SET stock = stock - 1,
                update_time = NOW()
            WHERE id = #{bookId}
              AND stock > 0
            """)
    int decreaseStock(@Param("bookId") Long bookId);

    @Update("""
            UPDATE book
            SET stock = stock + 1,
                update_time = NOW()
            WHERE id = #{bookId}
            """)
    int increaseStock(@Param("bookId") Long bookId);
}

