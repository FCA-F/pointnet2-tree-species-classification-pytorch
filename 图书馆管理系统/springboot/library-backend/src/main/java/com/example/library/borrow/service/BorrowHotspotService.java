package com.example.library.borrow.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BorrowHotspotService {

    private final StringRedisTemplate redisTemplate;

    //KEYS为第二个列表参数，ARGV为第三个及以后的参数
    private static final DefaultRedisScript<Long> SCRIPT =
            new DefaultRedisScript<>("""
                    -- 给计数器 key 执行自增 +1，把自增后的结果存到 count 变量里
                    local count = redis.call('INCR', KEYS[1])
                    --如果是第一次自增，就给计数器 key 设置过期时间
                    if count == 1 then
                        redis.call('EXPIRE', KEYS[1], ARGV[1])
                    end
                    --如果计数达到阈值，就设置热点标记 key。给 key 设置一个值，同时设置过期时间
                    if count >= tonumber(ARGV[2]) then
                        redis.call('SET', KEYS[2], '1', 'EX', ARGV[3])
                    end
                    --返回热点标记是否存在
                    return redis.call('EXISTS', KEYS[2])
                    """, Long.class);

    public BorrowHotspotService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public boolean recordRequestAndIsHot(Long bookId) {
        String countKey = "library:hot:borrow:{" + bookId + "}:count";//`countKey`：计数器，记录当前窗口内这本书的请求次数，10 秒后自动过期清零
        String hotKey = "library:hot:borrow:{" + bookId + "}:flag";//热点标记，只要这个 key 存在，就代表这本书是热点，60 秒后自动过期

        Long result = redisTemplate.execute(//execute把写好的Lua脚本，发给 Redis 服务端，在 Redis 内部原子执行这一整段 Lua，并且把脚本的返回值包装成 Java 对象返回
                SCRIPT,//脚本
                List.of(countKey, hotKey),
                "10",  // 统计窗口：10 秒
                "80",  // 达到 80 次请求，标记为热点
                "60"   // 热点标记保留 60 秒
        );

        return Long.valueOf(1L).equals(result);
    }
}