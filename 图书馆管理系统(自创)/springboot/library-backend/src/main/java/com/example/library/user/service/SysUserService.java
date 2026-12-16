package com.example.library.user.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.example.library.user.entity.SysUser;

public interface SysUserService extends IService<SysUser> {

    SysUser getByUsername(String username);
}

