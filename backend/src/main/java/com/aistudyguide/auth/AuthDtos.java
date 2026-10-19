package com.aistudyguide.auth;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Em cần nhập tên đăng nhập.")
            @Pattern(regexp = "[A-Za-z0-9_.]{3,32}", message = "Tên đăng nhập gồm 3–32 ký tự: chữ không dấu, số, dấu chấm hoặc gạch dưới.")
            String username,
            @NotBlank(message = "Em cần nhập bút danh.")
            @Size(max = 50, message = "Bút danh tối đa 50 ký tự.")
            String displayName,
            @NotBlank(message = "Em cần nhập mật khẩu.")
            @Size(min = 8, max = 72, message = "Mật khẩu cần từ 8 đến 72 ký tự.")
            String password,
            @NotNull(message = "Em hãy chọn lớp.")
            @Min(value = 6, message = "Lớp phải từ 6 đến 9.")
            @Max(value = 9, message = "Lớp phải từ 6 đến 9.")
            Integer grade,
            @Email(message = "Email chưa đúng định dạng.")
            @Size(max = 254, message = "Email quá dài.")
            String email,
            @AssertTrue(message = "Em cần xác nhận đã đọc thông báo quyền riêng tư cùng bố mẹ hoặc người giám hộ.")
            boolean guardianAcknowledged) {
    }

    public record LoginRequest(
            @NotBlank(message = "Em cần nhập tên đăng nhập.") String username,
            @NotBlank(message = "Em cần nhập mật khẩu.") String password) {
    }

    public record UpdateProfileRequest(
            @Size(min = 1, max = 50, message = "Bút danh cần từ 1 đến 50 ký tự.")
            String displayName,
            @Min(value = 6, message = "Lớp phải từ 6 đến 9.")
            @Max(value = 9, message = "Lớp phải từ 6 đến 9.")
            Integer grade) {
    }

    public record DeleteAccountRequest(
            @NotBlank(message = "Em cần nhập mật khẩu để xác nhận.") String password) {
    }

    public record UserResponse(UUID id, String username, String displayName, Integer grade, boolean hasEmail,
                               Instant createdAt) {
        public static UserResponse from(User user) {
            return new UserResponse(user.getId(), user.getUsername(), user.getDisplayName(), user.getGrade(),
                    user.getEmail() != null, user.getCreatedAt());
        }
    }
}
