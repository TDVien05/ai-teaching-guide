package com.aistudyguide.services.auth;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.request.LoginRequest;
import com.aistudyguide.dto.request.RegisterRequest;
import com.aistudyguide.entity.auth.ConsentRecord;
import com.aistudyguide.entity.auth.User;
import com.aistudyguide.repo.auth.ConsentRecordRepository;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.security.AppUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final ConsentRecordRepository consents;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public AuthService(UserRepository users, ConsentRecordRepository consents, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       SecurityContextRepository securityContextRepository,
                       CsrfTokenRepository csrfTokenRepository, LoginAttemptLimiter loginAttemptLimiter) {
        this.users = users;
        this.consents = consents;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
        this.loginAttemptLimiter = loginAttemptLimiter;
    }

    @Transactional
    public User register(RegisterRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String username = request.username().trim();
        String email = StringUtils.hasText(request.email()) ? request.email().trim() : null;
        requirePasswordFitsBcrypt(request.password());

        if (users.existsByUsernameIgnoreCase(username)) {
            throw ApiException.conflict("USERNAME_TAKEN", "Tên đăng nhập này đã có người dùng. Em chọn tên khác nhé.");
        }
        if (email != null && users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_UNAVAILABLE", "Không thể dùng email này. Em có thể bỏ trống email.");
        }

        String displayName = StringUtils.hasText(request.displayName()) ? request.displayName().trim() : username;
        User user = users.save(new User(username, displayName, email,
                passwordEncoder.encode(request.password()), request.grade()));
        consents.save(new ConsentRecord(user.getId(), ConsentRecord.TYPE_GUARDIAN_AWARE, ConsentRecord.CURRENT_VERSION));
        consents.save(new ConsentRecord(user.getId(), ConsentRecord.TYPE_THIRD_PARTY_AI, ConsentRecord.CURRENT_VERSION));

        AppUserPrincipal principal = AppUserPrincipal.from(user);
        establishSession(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()),
                httpRequest, httpResponse);
        log.info("Account registered");
        return user;
    }

    @Transactional(readOnly = true)
    public User login(LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String username = request.username().trim();
        if (loginAttemptLimiter.isBlocked(username)) {
            log.warn("Login blocked: too many failed attempts");
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_LOGIN_ATTEMPTS",
                    "Em đã nhập sai nhiều lần. Hãy đợi khoảng 15 phút rồi thử lại nhé.");
        }
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(username, request.password()));
        } catch (AuthenticationException ex) {
            loginAttemptLimiter.recordFailure(username);
            log.info("Login failed: error={}", ex.getClass().getSimpleName());
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                    "Tên đăng nhập hoặc mật khẩu chưa đúng.");
        }
        loginAttemptLimiter.recordSuccess(username);
        log.info("Login succeeded");
        establishSession(authentication, httpRequest, httpResponse);
        AppUserPrincipal principal = (AppUserPrincipal) authentication.getPrincipal();
        return users.findById(principal.getId()).orElseThrow(ApiException::notFound);
    }

    public void requirePasswordFitsBcrypt(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("PASSWORD_TOO_LONG", "Mật khẩu quá dài. Em hãy dùng mật khẩu ngắn hơn nhé.");
        }
    }

    public boolean passwordMatches(User user, String rawPassword) {
        return user.getPasswordHash() != null && passwordEncoder.matches(rawPassword, user.getPasswordHash());
    }

    /** Rotates the session id (against session fixation), saves the SecurityContext and issues a new CSRF token. */
    private void establishSession(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        CsrfToken rotated = csrfTokenRepository.generateToken(request);
        csrfTokenRepository.saveToken(rotated, request, response);
    }
}
