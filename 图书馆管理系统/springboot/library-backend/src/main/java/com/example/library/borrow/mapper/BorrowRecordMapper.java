package com.example.library.borrow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.library.borrow.entity.BorrowRecord;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface BorrowRecordMapper extends BaseMapper<BorrowRecord> {
}

