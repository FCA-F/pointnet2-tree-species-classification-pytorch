package com.example.library.auth.controller;

import com.example.library.common.Result;
import com.example.library.common.util.JwtUtil;

import com.example.library.user.entity.SysUser;
import com.example.library.auth.dto.LoginRequest;
import com.example.library.auth.dto.RegisterRequest;
import com.example.library.auth.vo.LoginVO;

import com.example.library.user.service.SysUserService;


import jakarta.validation.Valid;
import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.web.bind.annotation.*;

@RestController
public class AuthController {

    private final SysUserService sysUserService;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;

    public AuthController(
            SysUserService sysUserService,
            JwtUtil jwtUtil,
            PasswordEncoder passwordEncoder
    ) {
        this.sysUserService = sysUserService;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
    }

    //验证登录信息
    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody LoginRequest request){
        SysUser user=sysUserService.getByUsername(request.getUsername());
        if(user==null){
            return Result.error(400,"用户不存在");
        }
        if (!passwordEncoder.matches(
                request.getPassword(),
                user.getPassword()
        )) {
            return Result.error(400, "密码错误");
        }

        LoginVO loginVO=new LoginVO();
        loginVO.setId(user.getId());
        loginVO.setUsername(user.getUsername());
        loginVO.setNickname(user.getNickname());
        loginVO.setRole(user.getRole());
        loginVO.setToken(jwtUtil.generateToken(user));//生成Token
        return Result.success(loginVO);
    }

    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody RegisterRequest request){
        if(!request.getPassword().equals(request.getConfirmPassword())){
            return Result.error(400,"两次密码不一致");
        }

        boolean exists = sysUserService.lambdaQuery()
                .eq(SysUser::getUsername, request.getUsername())
                .exists();
        if(exists){
            return Result.error(400,"用户名已存在");
        }
        SysUser user=new SysUser();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));

        if(request.getNickname()==null||request.getNickname().isBlank()){
            user.setNickname(request.getUsername());
        }
        else{
            user.setNickname(request.getNickname());
        }

        user.setRole("user");

        boolean saved=sysUserService.save(user);

        if(!saved){
            return Result.error(500,"注册失败");
        }

        return Result.success();
    }
}

