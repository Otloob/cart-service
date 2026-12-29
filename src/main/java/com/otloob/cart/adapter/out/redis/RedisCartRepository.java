package com.otloob.cart.adapter.out.redis;

import com.otloob.cart.application.port.out.CartRepository;
import com.otloob.cart.domain.Cart;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Stores each cart as a Redis HASH  cart:{userId} = { data: <cart JSON>, version: <n> }  with a TTL.
 * The save is a Lua script so "check version + write" happens as ONE atomic step in Redis.
 */
@Repository
class RedisCartRepository implements CartRepository {

    private static final RedisScript<Long> SAVE_IF_VERSION = new DefaultRedisScript<>("""
            local current = redis.call('HGET', KEYS[1], 'version')
            if not current then current = '0' end
            if current ~= ARGV[1] then return 0 end
            redis.call('HSET', KEYS[1], 'data', ARGV[2], 'version', ARGV[3])
            redis.call('EXPIRE', KEYS[1], ARGV[4])
            return 1
            """, Long.class);

    /** 1 = deleted or already gone, 0 = the cart changed (different version), so it is kept. */
    private static final RedisScript<Long> DELETE_IF_VERSION = new DefaultRedisScript<>("""
            local current = redis.call('HGET', KEYS[1], 'version')
            if not current then return 1 end
            if current ~= ARGV[1] then return 0 end
            redis.call('DEL', KEYS[1])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final Duration ttl;

    RedisCartRepository(StringRedisTemplate redis, JsonMapper json, @Value("${cart.ttl:7d}") Duration ttl) {
        this.redis = redis;
        this.json = json;
        this.ttl = ttl;
    }

    @Override
    public Optional<Cart> find(String userId) {
        Object data = redis.opsForHash().get(key(userId), "data");
        return data == null ? Optional.empty() : Optional.of(json.readValue((String) data, Cart.class));
    }

    @Override
    public Optional<Cart> saveIfVersion(Cart cart, long expectedVersion) {
        Cart next = cart.withVersion(expectedVersion + 1);
        Long ok = redis.execute(SAVE_IF_VERSION, List.of(key(cart.userId())),
                String.valueOf(expectedVersion),
                json.writeValueAsString(next),
                String.valueOf(next.version()),
                String.valueOf(ttl.toSeconds()));
        return Long.valueOf(1).equals(ok) ? Optional.of(next) : Optional.empty();
    }

    @Override
    public void delete(String userId) {
        redis.delete(key(userId));
    }

    @Override
    public boolean deleteIfVersion(String userId, long expectedVersion) {
        Long ok = redis.execute(DELETE_IF_VERSION, List.of(key(userId)), String.valueOf(expectedVersion));
        return Long.valueOf(1).equals(ok);
    }

    private static String key(String userId) {
        return "cart:" + userId;
    }
}
