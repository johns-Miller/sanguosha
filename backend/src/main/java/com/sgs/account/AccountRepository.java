package com.sgs.account;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 账号 / 欢乐豆 / 战绩的 SQLite 存取（JdbcTemplate，无 JPA） */
@Repository
public class AccountRepository {

    private static final RowMapper<Account> ROW = (rs, i) -> {
        Account a = new Account();
        a.setId(rs.getLong("id"));
        a.setUsername(rs.getString("username"));
        a.setNickname(rs.getString("nickname"));
        a.setBeans(rs.getLong("beans"));
        a.setWins(rs.getInt("wins"));
        a.setLosses(rs.getInt("losses"));
        a.setCreatedAt(rs.getString("created_at"));
        a.setLastReliefDate(rs.getString("last_relief_date"));
        return a;
    };

    private final JdbcTemplate jdbc;

    public AccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Account> findByUsername(String username) {
        List<Account> list = jdbc.query(
                "SELECT * FROM users WHERE username = ? COLLATE NOCASE", ROW, username);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public Optional<Account> findById(long id) {
        List<Account> list = jdbc.query("SELECT * FROM users WHERE id = ?", ROW, id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    /** 新建账号，返回自增 id */
    public long insert(String username, String passwordHash, String nickname, long beans, String now) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO users(username, password_hash, nickname, beans, wins, losses, created_at)"
                            + " VALUES(?,?,?,?,0,0,?)", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, username);
            ps.setString(2, passwordHash);
            ps.setString(3, nickname);
            ps.setLong(4, beans);
            ps.setString(5, now);
            return ps;
        }, kh);
        Number key = kh.getKey();
        return key == null ? 0 : key.longValue();
    }

    public String passwordHash(long userId) {
        List<String> list = jdbc.queryForList(
                "SELECT password_hash FROM users WHERE id = ?", String.class, userId);
        return list.isEmpty() ? null : list.get(0);
    }

    public long beans(long userId) {
        List<Long> list = jdbc.queryForList(
                "SELECT beans FROM users WHERE id = ?", Long.class, userId);
        return list.isEmpty() ? 0L : list.get(0);
    }

    public void setBeans(long userId, long beans) {
        jdbc.update("UPDATE users SET beans = ? WHERE id = ?", beans, userId);
    }

    public void setReliefDate(long userId, String date) {
        jdbc.update("UPDATE users SET last_relief_date = ? WHERE id = ?", date, userId);
    }

    public void addResult(long userId, boolean win) {
        jdbc.update("UPDATE users SET " + (win ? "wins = wins + 1" : "losses = losses + 1")
                + " WHERE id = ?", userId);
    }

    public void logBeans(long userId, long delta, long balanceAfter, String reason,
                         String roomId, String now) {
        jdbc.update("INSERT INTO bean_log(user_id, delta, balance_after, reason, room_id, created_at)"
                + " VALUES(?,?,?,?,?,?)", userId, delta, balanceAfter, reason, roomId, now);
    }

    public void logMatch(String roomId, long userId, int seat, String role, String result,
                         int baseScore, long delta, String now) {
        jdbc.update("INSERT INTO match_record(room_id, user_id, seat, role, result, base_score, delta, created_at)"
                        + " VALUES(?,?,?,?,?,?,?,?)",
                roomId, userId, seat, role, result, baseScore, delta, now);
    }

    public List<Map<String, Object>> recentMatches(long userId, int limit) {
        return jdbc.queryForList(
                "SELECT room_id, seat, role, result, base_score, delta, created_at"
                        + " FROM match_record WHERE user_id = ? ORDER BY id DESC LIMIT ?",
                userId, limit);
    }

    public List<Map<String, Object>> recentBeanLogs(long userId, int limit) {
        return jdbc.queryForList(
                "SELECT delta, balance_after, reason, room_id, created_at"
                        + " FROM bean_log WHERE user_id = ? ORDER BY id DESC LIMIT ?",
                userId, limit);
    }
}