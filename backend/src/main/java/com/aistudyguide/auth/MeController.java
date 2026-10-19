package com.aistudyguide.auth;

import com.aistudyguide.attachment.AttachmentRepository;
import com.aistudyguide.auth.AuthDtos.DeleteAccountRequest;
import com.aistudyguide.storage.StorageCleanup;
import java.util.List;
import com.aistudyguide.auth.AuthDtos.UpdateProfileRequest;
import com.aistudyguide.auth.AuthDtos.UserResponse;
import com.aistudyguide.common.ApiException;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.security.SecurityConfig;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final UserRepository users;
    private final AuthService authService;
    private final AttachmentRepository attachments;
    private final StorageCleanup storageCleanup;

    public MeController(UserRepository users, AuthService authService, AttachmentRepository attachments,
                        StorageCleanup storageCleanup) {
        this.users = users;
        this.authService = authService;
        this.attachments = attachments;
        this.storageCleanup = storageCleanup;
    }

    @GetMapping
    public UserResponse me(@AuthenticationPrincipal AppUserPrincipal principal) {
        return UserResponse.from(load(principal));
    }

    @PatchMapping
    @Transactional
    public UserResponse update(@AuthenticationPrincipal AppUserPrincipal principal,
                               @Valid @RequestBody UpdateProfileRequest request) {
        User user = load(principal);
        if (request.displayName() != null) {
            if (!StringUtils.hasText(request.displayName())) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Bút danh không được để trống.");
            }
            user.setDisplayName(request.displayName().trim());
        }
        if (request.grade() != null) {
            user.setGrade(request.grade());
        }
        return UserResponse.from(users.save(user));
    }

    /**
     * Xoá tài khoản và toàn bộ dữ liệu học tập liên quan (cascade ở database). Cần nhập lại mật khẩu.
     */
    @DeleteMapping
    @Transactional
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @Valid @RequestBody DeleteAccountRequest request,
                                       HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        User user = load(principal);
        if (!authService.passwordMatches(user, request.password())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PASSWORD_MISMATCH", "Mật khẩu xác nhận chưa đúng.");
        }
        List<String> fileKeys = attachments.findLiveKeysByUser(user.getId());
        users.delete(user);
        storageCleanup.deleteAfterCommit(fileKeys);

        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        Cookie expired = new Cookie(SecurityConfig.SESSION_COOKIE, "");
        expired.setPath("/");
        expired.setMaxAge(0);
        expired.setHttpOnly(true);
        httpResponse.addCookie(expired);
        return ResponseEntity.noContent().build();
    }

    private User load(AppUserPrincipal principal) {
        // Tài khoản đã bị xoá ở phiên khác -> coi như chưa đăng nhập.
        return users.findById(principal.getId()).orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Em cần đăng nhập để tiếp tục."));
    }
}
