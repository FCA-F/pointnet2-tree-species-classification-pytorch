package com.example.library.common.util;

import com.example.library.user.entity.SysUser;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

@Component
public class JwtUtil {//防篡改
    private final SecretKey secretKey;
    private final long expireHours;

    public JwtUtil(
            @Value("${jwt.secret-key}") String secretKey,
            @Value("${jwt.expire-hour:2}") long expireHours
    ){
        this.secretKey=Keys.hmacShaKeyFor(Decoders.BASE64.decode(secretKey));
        this.expireHours=expireHours;
    }

    public String generateToken(SysUser user){
        Instant now=Instant.now();//获取当前时间

        return Jwts.builder()
                .subject(user.getUsername())//标识字段
                .claim("userId",user.getId())//添加字段
                .claim("role",user.getRole())
                .issuedAt(Date.from(now))//起始时间
                .expiration(Date.from(now.plus(Duration.ofHours(expireHours))))//过期时间
                .signWith(secretKey)//签名（盖章防伪）
                .compact();//出厂
    }
    //通过Token获取username
    public String getUsername(String token){
        try{
            return Jwts.parser()//开始解析
                    .verifyWith(secretKey)//验证有没有被篡改
                    .build()//开始干活
                    .parseSignedClaims(token)//解析，三段
                    .getPayload()//取出内容
                    .getSubject();//取出subject，及注入的用户名
        }
        catch (JwtException|IllegalArgumentException e){
            return null;
        }
    }

    public boolean isValid(String token){
        return getUsername(token)!=null;
    }

    public String getRole(String token){
        try{
             return Jwts.parser()
                    .verifyWith(secretKey)
                     .build()
                     .parseSignedClaims(token)
                     .getPayload()
                     .get("role",String.class);
        }catch (JwtException|IllegalArgumentException e){
            return null;
        }
    }

    public Long getUserId(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload()
                    .get("userId", Long.class);
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }
}
