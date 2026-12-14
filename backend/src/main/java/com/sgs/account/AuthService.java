package com.sgs.account;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Optional;

/**
 * 账号注册 / 登录与令牌校验。
 * 密码：PBKDF2-HMAC-SHA256（JDK 自带，无额外依赖）；令牌：HMAC-SHA256 签名的 uid.exp.sig。
 */
@Service
public class AuthService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int ITERATIONS = 120_000;
    private static final int KEY_BITS = 256;
    private static final SecureRandom RND = new SecureRandom();

    private final AccountRepository repo;
    private final String secret;
    private final long ttlSeconds;
    /** 注册赠送的欢乐豆 */
    public static final int INITIAL_BEANS = 10_000;
    /** 每局底注（叫分 1 分 = 1000 豆） */
    public static final int BASE_STAKE = 1_000;
    /** 破产救济金额 */
    public static final int RELIEF_BEANS = 1_000;

    public AuthService(AccountRepository repo,
                       @Value("${game.auth.secret:sgs-local-dev-secret}") String secret,
                       @Value("${game.auth.ttl-hours:168}") long ttlHours) {
        this.repo = repo;
        this.secret = secret == null || secret.isBlank() ? "sgs-local-dev-secret" : secret;
        this.ttlSeconds = Math.max(1, ttlHours) * 3600;
    }

    // ==================== 注册 / 登录 ====================

    public Account register(String username, String password, String nickname) {
        String name = username == null ? "" : username.trim();
        if (!name.matches("[A-Za-z0-9_\\u4e00-\\u9fa5]{3,20}")) {
            throw new IllegalArgumentException("用户名需为 3-20 位中文、字母、数字或下划线");
        }
        if (password == null || password.length() < 6 || password.length() > 64) {
            throw new IllegalArgumentException("密码长度需为 6-64 位");
        }
        if (repo.findByUsername(name).isPresent()) {
            throw new IllegalArgumentException("用户名已被注册");
        }
        String nick = nickname == null ? "" : nickname.trim();
        if (nick.isBlank()) nick = name;
        if (nick.length() > 12) nick = nick.substring(0, 12);

        String now = LocalDateTime.now().format(TS);
        long id = repo.insert(name, hash(password), nick, INITIAL_BEANS, now);
        if (id <= 0) throw new IllegalStateException("注册失败，请稍后重试");
        repo.logBeans(id, INITIAL_BEANS, INITIAL_BEANS, "注册赠送", null, now);
        return repo.findById(id).orElseThrow(() -> new IllegalStateException("注册失败"));
    }

    public Account login(String username, String password) {
        String name = username == null ? "" : username.trim();
        Account a = repo.findByUsername(name)
                .orElseThrow(() -> new IllegalArgumentException("用户名或密码错误"));
        String hash = repo.passwordHash(a.getId());
        if (hash == null || password == null || !verify(password, hash)) {
            throw new IllegalArgumentException("用户名或密码错误");
        }
        return repo.findById(a.getId()).orElse(a);
    }

    /** 解析令牌，返回账号；无效 / 过期返回 empty */
    public Optional<Account> resolve(String token) {
        Long uid = parseToken(token);
        return uid == null ? Optional.empty() : repo.findById(uid);
    }

    public Account require(String token) {
        return resolve(token).orElseThrow(() -> new IllegalArgumentException("登录已失效，请重新登录"));
    }

    // ==================== 口令哈希 ====================

    String hash(String password) {
        byte[] salt = new byte[16];
        RND.nextBytes(salt);
        byte[] key = pbkdf2(password, salt, ITERATIONS);
        Base64.Encoder b64 = Base64.getEncoder();
        return "pbkdf2$" + ITERATIONS + "$" + b64.encodeToString(salt) + "$" + b64.encodeToString(key);
    }

    boolean verify(String password, String stored) {
        try {
            String[] parts = stored.split("\\$");
            if (parts.length != 4) return false;
            int iter = Integer.parseInt(parts[1]);
            byte[] salt = Base64.getDecoder().decode(parts[2]);
            byte[] expect = Base64.getDecoder().decode(parts[3]);
            byte[] actual = pbkdf2(password, salt, iter);
            return MessageDigest.isEqual(expect, actual);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static byte[] pbkdf2(String password, byte[] salt, int iterations) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } catch (Exception ex) {
            throw new IllegalStateException("密码加密失败", ex);
        }
    }

    // ==================== 令牌 ====================

    public String issueToken(long userId) {
        long exp = System.currentTimeMillis() / 1000 + ttlSeconds;
        String payload = userId + "." + exp;
        return payload + "." + sign(payload);
    }

    /** 解析并验签；失败返回 null */
    public Long parseToken(String token) {
        if (token == null || token.isBlank()) return null;
        String raw = token.trim();
        if (raw.startsWith("Bearer ")) raw = raw.substring(7).trim();
        String[] parts = raw.split("\\.");
        if (parts.length != 3) return null;
        String payload = parts[0] + "." + parts[1];
        if (!MessageDigest.isEqual(sign(payload).getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        try {
            long uid = Long.parseLong(parts[0]);
            long exp = Long.parseLong(parts[1]);
            if (exp < System.currentTimeMillis() / 1000) return null;
            return uid;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("令牌签名失败", ex);
        }
    }
}