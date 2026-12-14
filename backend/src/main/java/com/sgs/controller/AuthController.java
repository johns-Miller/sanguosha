package com.sgs.controller;

import com.sgs.account.Account;
import com.sgs.account.AuthService;
import com.sgs.account.BeanService;
import com.sgs.common.ApiResult;
import com.sgs.dto.Requests;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 账号 / 欢乐豆 / 战绩接口（斗地主模式需要先登录） */
@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthService auth;
    private final BeanService beans;

    public AuthController(AuthService auth, BeanService beans) {
        this.auth = auth;
        this.beans = beans;
    }

    @PostMapping("/auth/register")
    public ApiResult<Map<String, Object>> register(@RequestBody Requests.Auth req) {
        Account a = auth.register(req.getUsername(), req.getPassword(), req.getNickname());
        return ApiResult.ok(payload(a, auth.issueToken(a.getId())));
    }

    @PostMapping("/auth/login")
    public ApiResult<Map<String, Object>> login(@RequestBody Requests.Auth req) {
        Account a = auth.login(req.getUsername(), req.getPassword());
        return ApiResult.ok(payload(a, auth.issueToken(a.getId())));
    }

    @GetMapping("/auth/me")
    public ApiResult<Account> me(@RequestHeader(value = "X-Sgs-Token", required = false) String token) {
        return ApiResult.ok(auth.require(token));
    }

    /** 破产救济：欢乐豆低于一手底注时，每天可领 1000 */
    @PostMapping("/user/relief")
    public ApiResult<Account> relief(@RequestHeader(value = "X-Sgs-Token", required = false) String token) {
        Account a = auth.require(token);
        return ApiResult.ok(beans.relief(a.getId()));
    }

    /** 斗地主战绩（最近 N 局） */
    @GetMapping("/user/records")
    public ApiResult<List<Map<String, Object>>> records(
            @RequestHeader(value = "X-Sgs-Token", required = false) String token,
            @RequestParam(defaultValue = "20") int limit) {
        Account a = auth.require(token);
        return ApiResult.ok(beans.matches(a.getId(), limit));
    }

    /** 欢乐豆流水 */
    @GetMapping("/user/bean-logs")
    public ApiResult<List<Map<String, Object>>> beanLogs(
            @RequestHeader(value = "X-Sgs-Token", required = false) String token,
            @RequestParam(defaultValue = "30") int limit) {
        Account a = auth.require(token);
        return ApiResult.ok(beans.beanLogs(a.getId(), limit));
    }

    private Map<String, Object> payload(Account a, String token) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("token", token);
        m.put("user", a);
        return m;
    }
}