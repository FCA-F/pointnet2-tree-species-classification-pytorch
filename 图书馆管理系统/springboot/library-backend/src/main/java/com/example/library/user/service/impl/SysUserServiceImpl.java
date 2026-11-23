package com.example.library.user.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.library.user.entity.SysUser;
import com.example.library.user.mapper.SysUserMapper;
import com.example.library.user.service.SysUserService;
import org.springframework.stereotype.Service;

@Service
public class SysUserServiceImpl
        extends ServiceImpl<SysUserMapper, SysUser>
        implements SysUserService {

    @Override
    public SysUser getByUsername(String username) {
        return lambdaQuery()
                .eq(SysUser::getUsername, username)
                .one();
    }
}

