package com.youkeda.assistant.infrastructure.mcp.recruitment;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** 将浏览器访问范围限制到猎聘公开搜索页和职位详情页。 */
final class LiepinUrlPolicy {

    private static final String HOST = "www.liepin.com";

    String searchUrl(String keyword, String city) {
        String query = city == null || city.isBlank() ? keyword : keyword + " " + city;
        return "https://" + HOST + "/zhaopin/?city=000&dq=000&key="
                + URLEncoder.encode(query, StandardCharsets.UTF_8) + "&currentPage=0";
    }

    String requireJobDetailUrl(String rawUrl) {
        try {
            URI uri = URI.create(rawUrl.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath();
            boolean validPath = path.startsWith("/job/") || path.startsWith("/a/");
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !HOST.equals(host) || !validPath
                    || uri.getUserInfo() != null) {
                throw new IllegalArgumentException("只允许读取 https://www.liepin.com 的职位详情链接");
            }
            return uri.toASCIIString();
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("无效的猎聘职位详情 URL", error);
        }
    }
}
