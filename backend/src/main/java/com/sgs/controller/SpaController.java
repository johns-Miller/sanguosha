package com.sgs.controller;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Controller;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;

import java.io.IOException;
import java.io.InputStream;

/**
 * SPA 入口。前端构建产物放在 resources/static 下，
 * 这里直接读文件返回，避免 forward 在文件缺失时抛 500。
 */
@Controller
public class SpaController {

    @GetMapping({"/", "/room/{roomId}", "/watch/{roomId}"})
    public void index(HttpServletResponse resp) throws IOException {
        Resource r = new ClassPathResource("static/index.html");
        if (!r.exists()) {
            resp.setStatus(503);
            resp.setContentType("text/html;charset=UTF-8");
            resp.getWriter().write("""
                    <!DOCTYPE html><html><head><meta charset="utf-8"><title>前端未构建</title></head>
                    <body style="font-family:sans-serif;background:#0d2512;color:#e8c96a;padding:60px">
                      <h2>前端尚未构建</h2>
                      <p style="color:#cbd5c0">请在 frontend 目录执行：</p>
                      <pre style="background:#000;padding:14px;border-radius:6px;color:#9ccc65">npm install
npm run build</pre>
                      <p style="color:#cbd5c0">然后把 dist 目录下的内容复制到
                      backend/src/main/resources/static/ 后重启后端。</p>
                      <p style="color:#cbd5c0">开发模式请直接访问 Vite 服务：<b>http://localhost:5173</b></p>
                    </body></html>
                    """);
            return;
        }
        resp.setContentType("text/html;charset=UTF-8");
        try (InputStream in = r.getInputStream()) {
            StreamUtils.copy(in, resp.getOutputStream());
        }
    }
}