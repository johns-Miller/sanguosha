package com.sgs.account;

import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 启动时建表（SQLite 单文件库，数据库文件随进程首次运行自动创建） */
@Component
public class DbInitializer {

    private final JdbcTemplate jdbc;

    public DbInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    public void init() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS users (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  username TEXT NOT NULL UNIQUE COLLATE NOCASE,
                  password_hash TEXT NOT NULL,
                  nickname TEXT NOT NULL,
                  beans INTEGER NOT NULL DEFAULT 10000,
                  wins INTEGER NOT NULL DEFAULT 0,
                  losses INTEGER NOT NULL DEFAULT 0,
                  created_at TEXT NOT NULL,
                  last_relief_date TEXT
                )
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS bean_log (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  user_id INTEGER NOT NULL,
                  delta INTEGER NOT NULL,
                  balance_after INTEGER NOT NULL,
                  reason TEXT NOT NULL,
                  room_id TEXT,
                  created_at TEXT NOT NULL
                )
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS match_record (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  room_id TEXT NOT NULL,
                  user_id INTEGER NOT NULL,
                  seat INTEGER NOT NULL,
                  role TEXT NOT NULL,
                  result TEXT NOT NULL,
                  base_score INTEGER NOT NULL,
                  delta INTEGER NOT NULL,
                  created_at TEXT NOT NULL
                )
                """);
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_match_user ON match_record(user_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_bean_user ON bean_log(user_id)");
    }
}