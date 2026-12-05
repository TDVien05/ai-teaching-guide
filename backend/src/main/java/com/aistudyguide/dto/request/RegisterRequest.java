package com.aistudyguide.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Em cần nhập tên đăng nhập.")
        @Pattern(regexp = "[A-Za-z0-9_.]{3,32}", message = "Tên đăng nhập gồm 3–32 ký tự: chữ không dấu, số, dấu chấm hoặc gạch dưới.")
        String username,
        // Optional: the nickname defaults to the username and the student completes the profile after signing in.
        @Size(max = 50, message = "Bút danh tối đa 50 ký tự.")
        String displayName,
        @NotBlank(message = "Em cần nhập mật khẩu.")
        @Size(min = 8, max = 72, message = "Mật khẩu cần từ 8 đến 72 ký tự.")
        String password,
        // Optional: a student without a grade is asked for it after signing in (UserResponse.profileComplete).
        @Min(value = 6, message = "Lớp phải từ 6 đến 9.")
        @Max(value = 9, message = "Lớp phải từ 6 đến 9.")
        Integer grade,
        @Email(message = "Email chưa đúng định dạng.")
        @Size(max = 254, message = "Email quá dài.")
        String email,
        @AssertTrue(message = "Em cần xác nhận đã đọc thông báo quyền riêng tư cùng bố mẹ hoặc người giám hộ.")
        boolean guardianAcknowledged) {
}
