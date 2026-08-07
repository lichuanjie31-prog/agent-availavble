package com.youkeda.assistant.channel.wechat.account;

import com.youkeda.assistant.channel.wechat.account.dto.CreateWeChatSessionRequest;
import com.youkeda.assistant.channel.wechat.account.dto.WeChatSessionResponse;
import com.youkeda.assistant.channel.wechat.client.WeChatClientManager;
import com.youkeda.assistant.channel.wechat.session.QrCodeService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping({"/api/wechat/sessions", "/api/wechat/accounts"})
public class WeChatSessionController {
    private final WeChatClientManager manager;
    private final WeChatAccountAdminService adminService;
    private final QrCodeService qrCodeService;

    public WeChatSessionController(WeChatClientManager manager,
                                   WeChatAccountAdminService adminService,
                                   QrCodeService qrCodeService) {
        this.manager = manager;
        this.adminService = adminService;
        this.qrCodeService = qrCodeService;
    }

    @PostMapping
    public ResponseEntity<WeChatSessionResponse> create(
            @RequestBody(required = false) CreateWeChatSessionRequest request) {
        try {
            String name = request == null ? null : request.displayName();
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(manager.createLoginSession(name));
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage(), e);
        }
    }

    @PostMapping("/batch")
    public ResponseEntity<List<WeChatSessionResponse>> createBatch(
            @RequestBody BatchCreateAccountRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(adminService.createBatch(request.displayNamePrefix(), request.count()));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage(), e);
        }
    }

    @GetMapping
    public List<WeChatSessionResponse> list() {
        return manager.list();
    }

    @GetMapping("/{accountId}")
    public WeChatSessionResponse get(@PathVariable String accountId) {
        try {
            return manager.get(accountId);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        }
    }

    @PatchMapping("/{accountId}")
    public WeChatSessionResponse rename(@PathVariable String accountId,
                                        @RequestBody RenameAccountRequest request) {
        try {
            return adminService.rename(accountId, request.displayName());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        }
    }

    @GetMapping(value = "/{accountId}/qrcode", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qrCode(@PathVariable String accountId) {
        try {
            byte[] png = qrCodeService.png(manager.requireQrCode(accountId));
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.PRAGMA, "no-cache")
                    .contentType(MediaType.IMAGE_PNG)
                    .body(png);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.GONE, e.getMessage(), e);
        }
    }

    @PostMapping("/{accountId}/relogin")
    public WeChatSessionResponse relogin(@PathVariable String accountId) {
        try {
            return manager.relogin(accountId);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage(), e);
        }
    }

    /** 停用账号但保留登录记录和历史。 */
    @DeleteMapping("/{accountId}")
    public ResponseEntity<Void> stop(@PathVariable String accountId) {
        try {
            manager.stop(accountId);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        }
    }

    /** 永久删除账号；deleteHistory=true 时一并清理该账号的业务数据。 */
    @DeleteMapping("/{accountId}/permanent")
    public DeleteAccountResponse deletePermanently(
            @PathVariable String accountId,
            @RequestParam(defaultValue = "false") boolean deleteHistory) {
        try {
            return adminService.deletePermanently(accountId, deleteHistory);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage(), e);
        }
    }
}
