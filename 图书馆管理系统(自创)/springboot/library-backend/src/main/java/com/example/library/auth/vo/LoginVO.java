package com.example.library.auth.vo;

import lombok.Data;

@Data
public class LoginVO {

    private Long id;

    private String username;

    private String nickname;

    private String role;

    private String token;
}

