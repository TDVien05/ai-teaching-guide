package com.aistudyguide.services.auth;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.request.UpdateProfileRequest;
import com.aistudyguide.dto.response.UserResponse;
import com.aistudyguide.entity.auth.User;
import com.aistudyguide.repo.attachment.AttachmentRepository;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.services.storage.StorageCleanup;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Profile and account deletion for the signed-in user. */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final UserRepository users;
    private final AuthService authService;
    private final AttachmentRepository attachments;
    private final StorageCleanup storageCleanup;

    public AccountService(UserRepository users, AuthService authService, AttachmentRepository attachments,
                          StorageCleanup storageCleanup) {
        this.users = users;
        this.authService = authService;
        this.attachments = attachments;
        this.storageCleanup = storageCleanup;
    }

    public UserResponse profile(UUID userId) {
        return UserResponse.from(load(userId));
    }

    @Transactional
    public UserResponse update(UUID userId, UpdateProfileRequest request) {
        User user = load(userId);
        if (request.displayName() != null) {
            if (!StringUtils.hasText(request.displayName())) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Bút danh không được để trống.");
            }
            user.setDisplayName(request.displayName().trim());
        }
        if (request.grade() != null) {
            user.setGrade(request.grade());
        }
        log.info("Profile updated");
        return UserResponse.from(users.save(user));
    }

    /** Deletes the account and all related learning data (database cascade). The password must be entered again. */
    @Transactional
    public void delete(UUID userId, String password) {
        User user = load(userId);
        if (!authService.passwordMatches(user, password)) {
            log.warn("Account deletion refused: code=PASSWORD_MISMATCH");
            throw new ApiException(HttpStatus.FORBIDDEN, "PASSWORD_MISMATCH", "Mật khẩu xác nhận chưa đúng.");
        }
        List<String> fileKeys = attachments.findLiveKeysByUser(user.getId());
        users.delete(user);
        storageCleanup.deleteAfterCommit(fileKeys);
        log.info("Account deleted: files={}", fileKeys.size());
    }

    private User load(UUID userId) {
        // The account was deleted in another session -> treat the user as signed out.
        return users.findById(userId).orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Em cần đăng nhập để tiếp tục."));
    }
}
