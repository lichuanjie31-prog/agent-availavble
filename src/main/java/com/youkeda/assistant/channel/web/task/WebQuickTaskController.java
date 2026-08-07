package com.youkeda.assistant.channel.web.task;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 快捷任务配置端点。 */
@RestController
@RequestMapping("/api/web/quick-tasks")
public class WebQuickTaskController {

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<WebQuickTask>> list() {
        return ResponseEntity.ok(WebQuickTask.all());
    }

    @GetMapping(value = "/featured", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<WebQuickTask>> featured() {
        return ResponseEntity.ok(WebQuickTask.featured());
    }
}
