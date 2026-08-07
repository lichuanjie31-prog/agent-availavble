package com.youkeda.assistant.infrastructure.mcp.browser.runtime;

import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.URL;
import java.util.Locale;

@Component
public final class BrowserSecurityPolicy {

    public URI validateNavigationUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank() || rawUrl.length() > 2_048) {
            throw new IllegalArgumentException("网页地址为空或过长");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("网页地址格式无效", exception);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new IllegalArgumentException("只允许访问 HTTP 或 HTTPS 网页");
        }
        validatePublicUri(uri);
        return uri;
    }

    public URI validateObservedUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank() || rawUrl.length() > 2_048) {
            throw new IllegalArgumentException("当前网页地址为空或过长");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException exception) {
            uri = encodeObservedUrl(rawUrl.trim(), exception);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if ("http".equals(scheme) || "https".equals(scheme)) {
            validatePublicUri(uri);
            return uri;
        }
        if ("about".equals(scheme) || "chrome-error".equals(scheme)) {
            return uri;
        }
        throw new IllegalArgumentException("不支持读取当前页面类型: " + scheme);
    }

    @SuppressWarnings("deprecation")
    private static URI encodeObservedUrl(String rawUrl, IllegalArgumentException original) {
        try {
            URL url = new URL(rawUrl);
            return new URI(url.getProtocol(), url.getUserInfo(), url.getHost(), url.getPort(),
                    url.getPath(), url.getQuery(), url.getRef());
        } catch (Exception exception) {
            original.addSuppressed(exception);
            throw new IllegalArgumentException("当前网页地址格式无效", original);
        }
    }

    private void validateAddresses(String host) {
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (address.isAnyLocalAddress() || address.isLoopbackAddress()
                        || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {
                    throw new IllegalArgumentException("不允许访问本机或内网地址");
                }
            }
        } catch (java.net.UnknownHostException exception) {
            throw new IllegalArgumentException("无法解析网页域名", exception);
        }
    }

    private void validatePublicUri(URI uri) {
        if (uri.getHost() == null || uri.getHost().isBlank() || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("网页地址缺少有效域名");
        }
        validateAddresses(uri.getHost());
    }
}
