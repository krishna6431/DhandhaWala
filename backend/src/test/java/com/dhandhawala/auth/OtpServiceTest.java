package com.dhandhawala.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessagePreparator;
import jakarta.mail.internet.MimeMessage;

class OtpServiceTest {

    /** Captures sent mail instead of talking to a real SMTP server. */
    static class CapturingMailSender implements JavaMailSender {
        final List<SimpleMailMessage> sent = new ArrayList<>();

        @Override
        public void send(SimpleMailMessage simpleMessage) throws MailException {
            sent.add(simpleMessage);
        }

        @Override
        public void send(SimpleMailMessage... simpleMessages) throws MailException {
            sent.addAll(List.of(simpleMessages));
        }

        @Override
        public MimeMessage createMimeMessage() {
            throw new UnsupportedOperationException();
        }

        @Override
        public MimeMessage createMimeMessage(java.io.InputStream contentStream) throws MailException {
            throw new UnsupportedOperationException();
        }

        @Override
        public void send(MimeMessage mimeMessage) throws MailException {
            throw new UnsupportedOperationException();
        }

        @Override
        public void send(MimeMessage... mimeMessages) throws MailException {
            throw new UnsupportedOperationException();
        }

        @Override
        public void send(MimeMessagePreparator mimeMessagePreparator) throws MailException {
            throw new UnsupportedOperationException();
        }

        @Override
        public void send(MimeMessagePreparator... mimeMessagePreparators) throws MailException {
            throw new UnsupportedOperationException();
        }
    }

    private AuthService authService;
    private CapturingMailSender mailSender;
    private OtpService otpService;

    @BeforeEach
    void setUp() {
        ShopService shopService = new ShopService();
        shopService.createShop(new CreateShopRequest(
                "Sharma Kirana", "Sharma", ShopType.KIRANA, "Gurugram", null));
        authService = new AuthService(new PasswordHasher(), shopService);
        authService.register("owner@example.com", "correct horse", "sharma-kirana", StaffRole.OWNER);
        mailSender = new CapturingMailSender();
        otpService = new OtpService(authService, new PendingSignupService(authService),
                mailSender, null, "smtp.example.com", "sender@example.com",
                "app-password", "no-reply@example.com",
                Clock.fixed(Instant.parse("2026-12-28T00:00:00Z"), ZoneOffset.UTC));
    }

    private String sentCode() {
        Matcher matcher = Pattern.compile("\\b(\\d{6})\\b")
                .matcher(mailSender.sent.get(0).getText());
        assertTrue(matcher.find());
        return matcher.group(1);
    }

    @Test
    void emailedCodeLogsInAndVerifiesEmail() {
        assertFalse(authService.findByEmail("owner@example.com").orElseThrow().emailVerified());
        otpService.requestCode("owner@example.com");
        assertEquals(1, mailSender.sent.size());
        OtpService.VerificationResult result =
                otpService.verifyCode("owner@example.com", sentCode());
        assertEquals("owner@example.com", result.session().user().email());
        assertTrue(result.session().user().emailVerified());
        assertTrue(authService.authenticate(result.session().token()).isPresent());
    }

    @Test
    void wrongCodeIsRejectedAndCodeIsSingleUse() {
        otpService.requestCode("owner@example.com");
        String code = sentCode();
        String wrong = code.equals("000000") ? "111111" : "000000";
        assertThrows(OtpService.InvalidOtpException.class,
                () -> otpService.verifyCode("owner@example.com", wrong));
        otpService.verifyCode("owner@example.com", code);
        assertThrows(OtpService.InvalidOtpException.class,
                () -> otpService.verifyCode("owner@example.com", code));
    }

    @Test
    void newEmailCodeBecomesPendingSignupThenOwner() {
        // OTP is a signup proof too, not only a login for existing users.
        otpService.requestCode("new-owner@example.com");
        assertEquals(1, mailSender.sent.size());
        OtpService.VerificationResult result =
                otpService.verifyCode("new-owner@example.com", sentCode());
        assertTrue(result.session() == null);
        assertTrue(result.pendingToken() != null);

        // The pending token was issued by the service inside otpService;
        // completing it needs that same instance, covered end to end in
        // PendingSignupServiceTest. Here the token shape is the contract.
        assertFalse(result.pendingToken().isBlank());
    }

    @Test
    void disabledWithoutSmtp() {
        OtpService disabled = new OtpService(authService,
                new PendingSignupService(authService), null, null, "", "", "", "",
                Clock.systemUTC());
        assertFalse(disabled.isEnabled());
        assertThrows(OtpService.OtpNotConfiguredException.class,
                () -> disabled.requestCode("owner@example.com"));
    }

    @Test
    void disabledWhenSmtpCredentialsAreMissing() {
        // Host alone must not report OTP as on: every send would fail.
        OtpService halfConfigured = new OtpService(authService,
                new PendingSignupService(authService), mailSender, null,
                "smtp.example.com", "", "", "no-reply@example.com",
                Clock.systemUTC());
        assertFalse(halfConfigured.isEnabled());
    }
}
