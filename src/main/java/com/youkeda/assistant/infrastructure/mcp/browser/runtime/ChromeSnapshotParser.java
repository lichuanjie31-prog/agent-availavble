package com.youkeda.assistant.infrastructure.mcp.browser.runtime;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ChromeSnapshotParser {
    private static final Set<String> FORM_ROLES = Set.of(
            "textbox", "searchbox", "combobox", "checkbox", "radio", "switch");
    private static final Set<String> GENERIC_FORM_LABELS = Set.of(
            "搜索", "搜索框", "输入", "输入框", "文本框", "当前输入框");
    private static final Set<String> INTERACTIVE_ROLES = Set.of(
            "button", "link", "textbox", "searchbox", "combobox", "checkbox",
            "radio", "switch", "tab", "menuitem", "option");
    private static final Pattern NODE = Pattern.compile(
            "uid=([^\\s]+)\\s+([^\\s]+)(?:\\s+\"((?:\\\\.|[^\"])*)\")?");
    private static final Pattern ROOT = Pattern.compile(
            "uid=[^\\s]+\\s+RootWebArea(?:\\s+\"((?:\\\\.|[^\"])*)\")?.*?url=\"((?:\\\\.|[^\"])*)\"");

    String uidByName(String snapshot, String name, int occurrence) {
        List<Node> matches = nodes(snapshot).stream()
                .filter(node -> INTERACTIVE_ROLES.contains(node.role()))
                .filter(node -> name.equals(node.name()))
                .toList();
        if (matches.size() < occurrence) {
            throw new IllegalArgumentException(
                    "没有找到第 " + occurrence + " 个匹配文本的可交互元素");
        }
        return matches.get(occurrence - 1).uid();
    }

    String formUid(String snapshot, String label) {
        List<Node> formNodes = nodes(snapshot).stream()
                .filter(node -> FORM_ROLES.contains(node.role()))
                .toList();
        String exactUid = formNodes.stream()
                .filter(node -> label.equals(node.name()))
                .findFirst()
                .map(Node::uid)
                .orElse(null);
        if (exactUid != null) {
            return exactUid;
        }
        if (GENERIC_FORM_LABELS.contains(label) && formNodes.size() == 1) {
            return formNodes.getFirst().uid();
        }
        String availableLabels = formNodes.stream()
                .map(Node::name)
                .filter(name -> !name.isBlank())
                .distinct()
                .limit(10)
                .reduce((left, right) -> left + "、" + right)
                .orElse("无");
        throw new IllegalArgumentException(
                "页面中没有找到标签为“" + label + "”的唯一可填写元素，可用标签：" + availableLabels);
    }

    BrowserPage page(String snapshot, int maxText) {
        Matcher root = ROOT.matcher(snapshot);
        if (!root.find()) {
            throw new IllegalStateException("Chrome DevTools MCP 页面快照缺少根页面信息");
        }
        String text = snapshot;
        if (text.length() > maxText) {
            text = text.substring(0, maxText) + "\n[页面文本已截断]";
        }
        return new BrowserPage(unescape(root.group(2)), unescape(root.group(1)), text);
    }

    private static List<Node> nodes(String snapshot) {
        List<Node> nodes = new ArrayList<>();
        Matcher matcher = NODE.matcher(snapshot);
        while (matcher.find()) {
            nodes.add(new Node(matcher.group(1), matcher.group(2), unescape(matcher.group(3))));
        }
        return nodes;
    }

    private static String unescape(String value) {
        if (value == null) return "";
        return value.replace("\\\"", "\"").replace("\\n", "\n").replace("\\\\", "\\");
    }

    record BrowserPage(String url, String title, String text) {
    }

    private record Node(String uid, String role, String name) {
    }
}
