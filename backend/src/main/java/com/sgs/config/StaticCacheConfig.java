package com.sgs.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 静态资源缓存策略。
 *
 * <p>前端产物是 Vite 打出来的 hash 文件名（assets/index-xxxx.js），内容变了文件名就变，
 * 所以这类文件可以放心长缓存；而 index.html 必须每次回源校验，否则升级后浏览器还在用旧
 * 的 index.html，加载的是旧 JS，会出现「新后端 + 旧前端」的对不上（例如新增的技能询问面板
 * 不弹、误走通用响应接口）。
 */
@Configuration
public class StaticCacheConfig {

    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> staticCacheFilter() {
        OncePerRequestFilter filter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request,
                                            HttpServletResponse response,
                                            FilterChain chain) throws ServletException, IOException {
                String path = request.getRequestURI();
                if (path != null && path.contains("/assets/") && looksLikeAsset(path)) {
                    response.setHeader("Cache-Control", "public, max-age=31536000, immutable");
                } else if (path == null || "/".equals(path) || path.endsWith(".html")) {
                    response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
                    response.setHeader("Pragma", "no-cache");
                    response.setDateHeader("Expires", 0);
                }
                chain.doFilter(request, response);
            }

            private boolean looksLikeAsset(String path) {
                return path.endsWith(".js") || path.endsWith(".css")
                        || path.endsWith(".woff2") || path.endsWith(".png")
                        || path.endsWith(".svg") || path.endsWith(".ico");
            }
        };
        FilterRegistrationBean<OncePerRequestFilter> bean = new FilterRegistrationBean<>(filter);
        bean.addUrlPatterns("/*");
        bean.setName("staticCacheFilter");
        bean.setOrder(1);
        return bean;
    }
}
