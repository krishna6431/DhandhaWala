package com.dhandhawala.auth;

import com.dhandhawala.persistence.OtpCodeEntity;
import com.dhandhawala.persistence.OtpCodeRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Email one-time codes for login and email verification.
 *
 * Real codes only: a 6-digit code is generated, hashed, stored with a
 * 10-minute expiry and a 5-attempt cap, and emailed through the SMTP
 * account Krishna configures (SMTP_HOST/USERNAME/PASSWORD, MAIL_FROM).
 * Until every SMTP setting exists the feature reports itself disabled
 * instead of pretending a code was sent.
 *
 * A code proves ownership of the email, so it works for signup too:
 * an existing account gets a session, a new email gets a pending
 * signup token (see {@link PendingSignupService}) and finishes by
 * creating its shop, exactly like a new Google user. Requesting a
 * code answers the same way either way, so nothing reveals whether
 * the email already has an account.
 */
@Service
public class OtpService {

    static final Duration CODE_TTL = Duration.ofMinutes(10);
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    static final int MAX_ATTEMPTS = 5;

    public static class OtpNotConfiguredException extends RuntimeException {
        public OtpNotConfiguredException() {
            super("Email OTP is not configured yet. Add SMTP settings on the server to enable it.");
        }
    }

    /** SMTP is configured but the mail could not be handed over. */
    public static class OtpDeliveryException extends RuntimeException {
        public OtpDeliveryException() {
            super("Could not send the code right now. Try again in a minute.");
        }
    }

    /**
     * Outcome of a correct code: exactly one of a session (existing
     * account) or a pending signup token (new email, shop not created
     * yet) is set.
     */
    public record VerificationResult(AuthService.Session session, String pendingToken) {
    }

    public static class InvalidOtpException extends RuntimeException {
        public InvalidOtpException() {
            super("That code is wrong or has expired. Request a new one.");
        }
    }

    private record StoredCode(String codeHash, Instant expiresAt, Instant createdAt, int attempts) {
    }

    private final AuthService authService;
    private final PendingSignupService pendingSignupService;
    private final JavaMailSender mailSender;
    private final OtpCodeRepository otpRepository;
    private final String smtpHost;
    private final String smtpUsername;
    private final String smtpPassword;
    private final String mailFrom;
    private final Map<String, StoredCode> codesByEmail = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();
    private final Clock clock;

    @Autowired
    public OtpService(AuthService authService,
                      PendingSignupService pendingSignupService,
                      ObjectProvider<JavaMailSender> mailSender,
                      ObjectProvider<OtpCodeRepository> otpRepository,
                      @Value("${SMTP_HOST:}") String smtpHost,
                      @Value("${SMTP_USERNAME:}") String smtpUsername,
                      @Value("${SMTP_PASSWORD:}") String smtpPassword,
                      @Value("${MAIL_FROM:}") String mailFrom) {
        this(authService, pendingSignupService, mailSender.getIfAvailable(),
                otpRepository.getIfAvailable(), smtpHost, smtpUsername, smtpPassword,
                mailFrom, Clock.systemUTC());
    }

    OtpService(AuthService authService, PendingSignupService pendingSignupService,
               JavaMailSender mailSender, OtpCodeRepository otpRepository,
               String smtpHost, String smtpUsername, String smtpPassword,
               String mailFrom, Clock clock) {
        this.authService = authService;
        this.pendingSignupService = pendingSignupService;
        this.mailSender = mailSender;
        this.otpRepository = otpRepository;
        this.smtpHost = smtpHost;
        this.smtpUsername = smtpUsername;
        this.smtpPassword = smtpPassword;
        this.mailFrom = mailFrom;
        this.clock = clock;
    }

    /**
     * Enabled only when the whole SMTP set exists. A host without
     * credentials would report OTP as on and then fail every send,
     * which is worse than honestly reporting it off.
     */
    public boolean isEnabled() {
        return mailSender != null
                && isSet(smtpHost) && isSet(smtpUsername)
                && isSet(smtpPassword) && isSet(mailFrom);
    }

    private static boolean isSet(String value) {
        return value != null && !value.isBlank();
    }

    /**
     * Sends a code to the email whether or not it has an account yet:
     * login for existing users, signup proof for new ones. The caller
     * returns the same response either way (no account probing).
     */
    public void requestCode(String email) {
        if (!isEnabled()) {
            throw new OtpNotConfiguredException();
        }
        String normalized = AuthService.normalize(email);
        Instant now = clock.instant();
        Optional<Instant> lastSent = lastCreatedAt(normalized);
        if (lastSent.isPresent() && now.isBefore(lastSent.get().plus(RESEND_COOLDOWN))) {
            return;
        }
        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        store(normalized, hashCode(normalized, code), now);
        SimpleMailMessage message = new SimpleMailMessage();
        if (mailFrom != null && !mailFrom.isBlank()) {
            message.setFrom(mailFrom.trim());
        }
        message.setTo(normalized);
        message.setSubject("Your DhandhaWala login code");
        message.setText("Your DhandhaWala code is " + code
                + ". It expires in 10 minutes. If you did not request it, ignore this email.");
        try {
            mailSender.send(message);
        } catch (MailException failure) {
            // Do not leave a live code behind for a mail that never
            // arrived, and tell the user plainly instead of a 500.
            clear(normalized);
            throw new OtpDeliveryException();
        }
    }

    /**
     * Verifies a code. Existing account: email marked verified and a
     * session issued. New email: a pending signup token, so onboarding
     * can create the shop first and then finish the account.
     */
    public VerificationResult verifyCode(String email, String code) {
        String normalized = AuthService.normalize(email);
        StoredCode stored = load(normalized).orElseThrow(InvalidOtpException::new);
        if (clock.instant().isAfter(stored.expiresAt()) || stored.attempts() >= MAX_ATTEMPTS) {
            clear(normalized);
            throw new InvalidOtpException();
        }
        boolean matches = MessageDigest.isEqual(
                hashCode(normalized, code.trim()).getBytes(StandardCharsets.UTF_8),
                stored.codeHash().getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            recordFailedAttempt(normalized, stored);
            throw new InvalidOtpException();
        }
        clear(normalized);
        Optional<AuthService.UserAccount> existing = authService.findByEmail(normalized);
        if (existing.isEmpty()) {
            return new VerificationResult(null,
                    pendingSignupService.issue(normalized, "EMAIL_OTP", null));
        }
        authService.markEmailVerified(normalized);
        AuthService.UserAccount user =
                authService.findByEmail(normalized).orElse(existing.get());
        return new VerificationResult(authService.createSession(user), null);
    }

    private Optional<Instant> lastCreatedAt(String email) {
        return load(email).map(StoredCode::createdAt);
    }

    private void store(String email, String codeHash, Instant now) {
        if (otpRepository != null) {
            otpRepository.deleteByEmail(email);
            otpRepository.save(new OtpCodeEntity(
                    UUID.randomUUID(), email, codeHash, now.plus(CODE_TTL), now));
        } else {
            codesByEmail.put(email, new StoredCode(codeHash, now.plus(CODE_TTL), now, 0));
        }
    }

    private Optional<StoredCode> load(String email) {
        if (otpRepository != null) {
            return otpRepository.findFirstByEmailOrderByCreatedAtDesc(email)
                    .map(entity -> new StoredCode(entity.getCodeHash(), entity.getExpiresAt(),
                            entity.getCreatedAt(), entity.getAttempts()));
        }
        return Optional.ofNullable(codesByEmail.get(email));
    }

    private void recordFailedAttempt(String email, StoredCode stored) {
        if (otpRepository != null) {
            otpRepository.findFirstByEmailOrderByCreatedAtDesc(email).ifPresent(entity -> {
                entity.incrementAttempts();
                otpRepository.save(entity);
            });
        } else {
            codesByEmail.put(email, new StoredCode(stored.codeHash(), stored.expiresAt(),
                    stored.createdAt(), stored.attempts() + 1));
        }
    }

    private void clear(String email) {
        if (otpRepository != null) {
            otpRepository.deleteByEmail(email);
        } else {
            codesByEmail.remove(email);
        }
    }

    static String hashCode(String email, String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((email + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
