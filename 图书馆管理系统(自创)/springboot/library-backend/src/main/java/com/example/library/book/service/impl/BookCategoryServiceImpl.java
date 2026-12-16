package com.example.library.book.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.library.book.entity.BookCategory;
import com.example.library.book.mapper.BookCategoryMapper;
import com.example.library.book.service.BookCategoryService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;

@Service
public class BookCategoryServiceImpl implements BookCategoryService {

    private static final Logger log =//日志
            LoggerFactory.getLogger(BookCategoryServiceImpl.class);

    private static final String CACHE_KEY =//缓存key标识字符串
            "library:categories:list";

    private final BookCategoryMapper bookCategoryMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;//json与字符串之间转换

    public BookCategoryServiceImpl(
            BookCategoryMapper bookCategoryMapper,
            StringRedisTemplate stringRedisTemplate,
            ObjectMapper objectMapper
    ) {
        this.bookCategoryMapper = bookCategoryMapper;
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<BookCategory> listCategories() {
        // 1. 先查询 Redis
        try {
            String cachedJson =
                    stringRedisTemplate.opsForValue().get(CACHE_KEY);

            if (StringUtils.hasText(cachedJson)) {
                System.out.println("/*******************分类Redis********************/");
                return objectMapper.readValue(
                        cachedJson,
                        new TypeReference<List<BookCategory>>() {
                        }
                );
            }
        } catch (Exception e) {
            // Redis 出问题时，不影响分类查询，继续查 MySQL
            log.warn("读取分类缓存失败", e);
        }

        // 2. Redis 没有数据，再查询 MySQL
        List<BookCategory> categories =
                bookCategoryMapper.selectList(
                        new LambdaQueryWrapper<BookCategory>()
                                .orderByAsc(BookCategory::getSort)
                );

        // 3. 查询成功后写入 Redis
        try {
            String json = objectMapper.writeValueAsString(categories);

            stringRedisTemplate.opsForValue().set(
                    CACHE_KEY,
                    json,
                    Duration.ofMinutes(30)
            );
        } catch (Exception e) {
            log.warn("写入分类缓存失败", e);
        }

        System.out.println("/*******************没有分类Redis********************/");
        return categories;
    }
}

