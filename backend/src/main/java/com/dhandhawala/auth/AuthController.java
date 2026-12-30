package com.dhandhawala.auth;

import com.dhandhawala.shop.ShopNotFoundException;
import com.dhandhawala.shop.ShopService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * All login methods: password, Google OAuth, and email OTP. Every method
 * ends in the same session token. /api/auth/config tells the frontend
 * which methods are actually configured on this server, so buttons for
 * unconfigured methods stay hidden instead of failing.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public record RegisterRequest(
            @Email @NotBlank String email,
            @NotBlank @Size(min = 8, message = "Password must be at least 8 characters") String password,
            @NotBlank String shopSlug,
            @NotNull StaffRole role) {
    }

    public record LoginRequest(@Email @NotBlank String email, @NotBlank String password) {
    }

    public record OtpRequest(@Email @NotBlank String email) {
    }

    public record OtpVerifyRequest(
            @Email @NotBlank String email,
            @NotBlank @Pattern(regexp = "\\d{6}", message = "Code must be 6 digits") String code) {
    }

    /** Exchanges a pending signup token (Google or email OTP) + new shop. */
    public record SignupCompleteRequest(@NotBlank String pendingToken, @NotBlank String shopSlug) {
    }

    public record CreateStaffRequest(
            @Email @NotBlank String email,
            @NotBlank @Size(min = 8, message = "Password must be at least 8 characters") String password,
            @NotNull StaffRole role) {
    }

    public record UserResponse(UUID id, String email, String shopSlug, StaffRole role,
                               boolean emailVerified, String authProvider) {
        static UserResponse from(AuthService.UserAccount user) {
            return new UserResponse(user.id(), user.email(), user.shopSlug(), user.role(),
                    user.emailVerified(), user.authProvider());
        }
    }

    public record LoginResponse(String token, Instant expiresAt, UserResponse user) {
        static LoginResponse from(AuthService.Session session) {
            return new LoginResponse(session.token(), session.expiresAt(),
                    UserResponse.from(session.user()));
        }
    }

    /** Which login methods and storage this deployment actually has. */
    public record AuthConfigResponse(boolean passwordLogin, boolean googleLogin,
                                     boolean emailOtpLogin, boolean databasePersistence) {
    }

    public record MessageResponse(String message) {
    }

    /**
     * OTP verify outcome: token+user for an existing account, or a
     * pendingToken for a new email that still has to create its shop.
     */
    public record OtpVerifyResponse(String token, Instant expiresAt, UserResponse user,
                                    String pendingToken) {
        static OtpVerifyResponse from(OtpService.VerificationResult result) {
            if (result.session() == null) {
                return new OtpVerifyResponse(null, null, null, result.pendingToken());
            }
            AuthService.Session session = result.session();
            return new OtpVerifyResponse(session.token(), session.expiresAt(),
                    UserResponse.from(session.user()), null);
        }
    }

    private final AuthService authService;
    private final OtpService otpService;
    private final GoogleOAuthService googleOAuthService;
    private final PendingSignupService pendingSignupService;
    private final ShopService shopService;

    public AuthController(AuthService authService, OtpService otpService,
                          GoogleOAuthService googleOAuthService,
                          PendingSignupService pendingSignupService,
                          ShopService shopService) {
        this.authService = authService;
        this.otpService = otpService;
        this.googleOAuthService = googleOAuthService;
        this.pendingSignupService = pendingSignupService;
        this.shopService = shopService;
    }

    @GetMapping("/config")
    public AuthConfigResponse config() {
        return new AuthConfigResponse(true, googleOAuthService.isEnabled(),
                otpService.isEnabled(), shopService.isPersistent());
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthService.UserAccount user = authService.register(
                request.email(), request.password(), request.shopSlug(), request.role());
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(user));
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return LoginResponse.from(authService.login(request.email(), request.password()));
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        return authService.authenticate(AuthInterceptor.bearerToken(authorization))
                .map(user -> ResponseEntity.ok(UserResponse.from(user)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }

    /** Revokes the session token server-side; safe to call twice. */
    @PostMapping("/logout")
    public MessageResponse logout(HttpServletRequest request) {
        authService.logout(AuthInterceptor.bearerToken(request));
        return new MessageResponse("Logged out");
    }

    /**
     * Owner adds a manager/staff login to their own shop. The shop is
     * taken from the owner's token by the interceptor, so the request
     * body cannot point at another shop.
     */
    @RequirePermission(Permission.MANAGE_STAFF)
    @PostMapping("/staff")
    public ResponseEntity<UserResponse> createStaff(
            @Valid @RequestBody CreateStaffRequest request, HttpServletRequest httpRequest) {
        AuthService.UserAccount owner = AuthInterceptor.currentUser(httpRequest);
        AuthService.UserAccount staff = authService.createStaff(
                request.email(), request.password(), owner.shopSlug(), request.role());
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(staff));
    }

    // ---- Email OTP login / verification ----

    @PostMapping("/otp/request")
    public MessageResponse requestOtp(@Valid @RequestBody OtpRequest request) {
        otpService.requestCode(request.email());
        // Same answer for login and signup, so nothing reveals whether
        // the email already has an account.
        return new MessageResponse("A 6-digit code is on its way to that email.");
    }

    @PostMapping("/otp/verify")
    public OtpVerifyResponse verifyOtp(@Valid @RequestBody OtpVerifyRequest request) {
        return OtpVerifyResponse.from(otpService.verifyCode(request.email(), request.code()));
    }

    // ---- Google OAuth ----

    @GetMapping("/oauth/google")
    public ResponseEntity<Void> startGoogleLogin() {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(googleOAuthService.authorizationUrl()))
                .build();
    }

    @GetMapping("/oauth/google/callback")
    public ResponseEntity<Void> googleCallback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error) {
        String frontend = googleOAuthService.frontendUrl();
        if (error != null || code == null) {
            return redirect(frontend + "/login?error=" + encode("Google login was cancelled."));
        }
        try {
            GoogleOAuthService.CallbackResult result =
                    googleOAuthService.handleCallback(code, state);
            if (result.session() != null) {
                AuthService.Session session = result.session();
                // Token travels in the URL fragment, which browsers never
                // send to servers or write into server logs.
                return redirect(frontend + "/auth/callback#token=" + encode(session.token())
                        + "&email=" + encode(session.user().email())
                        + "&shopSlug=" + encode(session.user().shopSlug())
                        + "&role=" + encode(session.user().role().name())
                        + "&id=" + encode(session.user().id().toString()));
            }
            return redirect(frontend + "/onboarding#pendingToken=" + encode(result.pendingToken()));
        } catch (GoogleOAuthService.OAuthFailedException failure) {
            return redirect(frontend + "/login?error=" + encode(failure.getMessage()));
        }
    }

    /**
     * Finishes signup for any verified-email provider (Google or email
     * OTP) once onboarding has created the shop. The older
     * /oauth/complete path stays as an alias for the same exchange.
     */
    @PostMapping({"/signup/complete", "/oauth/complete"})
    public LoginResponse completeSignup(@Valid @RequestBody SignupCompleteRequest request) {
        return LoginResponse.from(
                pendingSignupService.complete(request.pendingToken(), request.shopSlug()));
    }

    private ResponseEntity<Void> redirect(String url) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @ExceptionHandler(AuthService.RegistrationClosedException.class)
    public ResponseEntity<String> handleRegistrationClosed(
            AuthService.RegistrationClosedException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }

    @ExceptionHandler(PendingSignupService.PendingSignupExpiredException.class)
    public ResponseEntity<String> handlePendingExpired(
            PendingSignupService.PendingSignupExpiredException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(exception.getMessage());
    }

    @ExceptionHandler(AuthService.DuplicateEmailException.class)
    public ResponseEntity<String> handleDuplicateEmail(AuthService.DuplicateEmailException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }

    @ExceptionHandler(ShopNotFoundException.class)
    public ResponseEntity<String> handleShopNotFound(ShopNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(exception.getMessage());
    }

    @ExceptionHandler(AuthService.InvalidCredentialsException.class)
    public ResponseEntity<String> handleInvalidCredentials(AuthService.InvalidCredentialsException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(exception.getMessage());
    }

    @ExceptionHandler(OtpService.InvalidOtpException.class)
    public ResponseEntity<String> handleInvalidOtp(OtpService.InvalidOtpException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(exception.getMessage());
    }

    @ExceptionHandler({OtpService.OtpNotConfiguredException.class,
            OtpService.OtpDeliveryException.class,
            GoogleOAuthService.OAuthNotConfiguredException.class})
    public ResponseEntity<String> handleNotConfigured(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(exception.getMessage());
    }

    @ExceptionHandler(GoogleOAuthService.OAuthFailedException.class)
    public ResponseEntity<String> handleOAuthFailed(GoogleOAuthService.OAuthFailedException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(exception.getMessage());
    }
}
