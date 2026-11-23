package com.example.library.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.library.user.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
}

