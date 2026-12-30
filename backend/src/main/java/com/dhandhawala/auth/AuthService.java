package com.dhandhawala.auth;

import com.dhandhawala.persistence.SessionEntity;
import com.dhandhawala.persistence.SessionRepository;
import com.dhandhawala.persistence.UserEntity;
import com.dhandhawala.persistence.UserRepository;
import com.dhandhawala.shop.ShopNotFoundException;
import com.dhandhawala.shop.ShopService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Authentication: proving who you are. Password, Google OAuth and email
 * OTP all end here, issuing the same opaque 12-hour session token, so the
 * rest of the app has exactly one session concept to check.
 *
 * Users and sessions persist to PostgreSQL when DATABASE_URL is
 * configured (only token hashes are stored); before that secret exists
 * the same rules run in memory. Login failures use one generic message
 * so an attacker cannot probe which emails are registered.
 */
@Service
public class AuthService {

    static final Duration SESSION_TTL = Duration.ofHours(12);

    public record UserAccount(UUID id, String email, PasswordHasher.Hash passwordHash,
                              String shopSlug, StaffRole role, boolean emailVerified,
                              String authProvider, String googleSub) {
    }

    public record Session(String token, Instant expiresAt, UserAccount user) {
    }

    public static class DuplicateEmailException extends RuntimeException {
        public DuplicateEmailException() {
            super("An account with this email already exists");
        }
    }

    /**
     * Public registration is only for the first account of a brand-new
     * shop. Without this guard anyone who knew a shop slug could
     * register themselves as its OWNER; after the owner exists, new
     * accounts are created by the owner through the staff endpoint.
     */
    public static class RegistrationClosedException extends RuntimeException {
        public RegistrationClosedException() {
            super("This shop already has an account. "
                    + "Ask the owner to add you as staff, or log in.");
        }
    }

    public static class InvalidCredentialsException extends RuntimeException {
        public InvalidCredentialsException() {
            super("Invalid email or password");
        }
    }

    private final Map<String, UserAccount> usersByEmail = new ConcurrentHashMap<>();
    private final Map<String, Session> sessionsByTokenHash = new ConcurrentHashMap<>();
    private final PasswordHasher passwordHasher;
    private final ShopService shopService;
    private final UserRepository userRepository;
    private final SessionRepository sessionRepository;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Clock clock;

    @Autowired
    public AuthService(PasswordHasher passwordHasher, ShopService shopService,
                       ObjectProvider<UserRepository> userRepository,
                       ObjectProvider<SessionRepository> sessionRepository) {
        this(passwordHasher, shopService, Clock.systemUTC(),
                userRepository.getIfAvailable(), sessionRepository.getIfAvailable());
    }

    /** In-memory constructor for unit tests. */
    public AuthService(PasswordHasher passwordHasher, ShopService shopService) {
        this(passwordHasher, shopService, Clock.systemUTC(), null, null);
    }

    AuthService(PasswordHasher passwordHasher, ShopService shopService, Clock clock) {
        this(passwordHasher, shopService, clock, null, null);
    }

    private AuthService(PasswordHasher passwordHasher, ShopService shopService, Clock clock,
                        UserRepository userRepository, SessionRepository sessionRepository) {
        this.passwordHasher = passwordHasher;
        this.shopService = shopService;
        this.clock = clock;
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
    }

    /** First account of a new shop; the caller must be its owner. */
    public UserAccount register(String email, String password, String shopSlug, StaffRole role) {
        requireShop(shopSlug);
        requireFirstAccount(email, shopSlug, role);
        UserAccount account = new UserAccount(UUID.randomUUID(), normalize(email),
                passwordHasher.hash(password), shopSlug, role, false, "PASSWORD", null);
        saveNewUser(account);
        return account;
    }

    /**
     * Adds a manager or staff account to an existing shop. Only an
     * authenticated owner reaches this (MANAGE_STAFF), and the shop
     * comes from their token, never from the request body, so an owner
     * cannot create accounts inside somebody else's shop.
     */
    public UserAccount createStaff(String email, String password, String shopSlug,
                                   StaffRole role) {
        requireShop(shopSlug);
        if (role == StaffRole.OWNER) {
            throw new IllegalArgumentException(
                    "Staff accounts cannot be owners; transfer ownership instead");
        }
        if (findByEmail(email).isPresent()) {
            throw new DuplicateEmailException();
        }
        UserAccount account = new UserAccount(UUID.randomUUID(), normalize(email),
                passwordHasher.hash(password), shopSlug, role, false, "PASSWORD", null);
        saveNewUser(account);
        return account;
    }

    /**
     * Creates an account for a verified external identity (Google) or an
     * OTP-verified email. No password is set; the user can still log in
     * with Google/OTP afterwards.
     */
    public UserAccount registerExternal(String email, String shopSlug, StaffRole role,
                                        String authProvider, String googleSub) {
        requireShop(shopSlug);
        requireFirstAccount(email, shopSlug, role);
        UserAccount account = new UserAccount(UUID.randomUUID(), normalize(email), null,
                shopSlug, role, true, authProvider, googleSub);
        saveNewUser(account);
        return account;
    }

    public Session login(String email, String password) {
        UserAccount account = findByEmail(email).orElse(null);
        if (account == null || account.passwordHash() == null
                || !passwordHasher.matches(password, account.passwordHash())) {
            throw new InvalidCredentialsException();
        }
        return createSession(account);
    }

    /** Issues a session after Google or OTP has proved the identity. */
    public Session createSession(UserAccount account) {
        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        Instant expiresAt = clock.instant().plus(SESSION_TTL);
        if (sessionRepository != null) {
            sessionRepository.save(new SessionEntity(hashToken(token), account.id(), expiresAt));
        } else {
            sessionsByTokenHash.put(hashToken(token), new Session(token, expiresAt, account));
        }
        return new Session(token, expiresAt, account);
    }

    public Optional<UserAccount> authenticate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String tokenHash = hashToken(token);
        if (sessionRepository != null) {
            Optional<SessionEntity> stored = sessionRepository.findById(tokenHash);
            if (stored.isEmpty()) {
                return Optional.empty();
            }
            if (clock.instant().isAfter(stored.get().getExpiresAt())) {
                sessionRepository.deleteById(tokenHash);
                return Optional.empty();
            }
            return userRepository.findById(stored.get().getUserId()).map(AuthService::toAccount);
        }
        Session session = sessionsByTokenHash.get(tokenHash);
        if (session == null) {
            return Optional.empty();
        }
        if (clock.instant().isAfter(session.expiresAt())) {
            sessionsByTokenHash.remove(tokenHash);
            return Optional.empty();
        }
        // Re-read the account so emailVerified/googleSub updates show up.
        return findByEmail(session.user().email());
    }

    /** Revokes a session token server-side, so logout is real. */
    public void logout(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        String tokenHash = hashToken(token);
        if (sessionRepository != null) {
            sessionRepository.deleteById(tokenHash);
        } else {
            sessionsByTokenHash.remove(tokenHash);
        }
    }

    public Optional<UserAccount> findByEmail(String email) {
        String normalized = normalize(email);
        if (userRepository != null) {
            return userRepository.findByEmail(normalized).map(AuthService::toAccount);
        }
        return Optional.ofNullable(usersByEmail.get(normalized));
    }

    public Optional<UserAccount> findByGoogleSub(String googleSub) {
        if (userRepository != null) {
            return userRepository.findByGoogleSub(googleSub).map(AuthService::toAccount);
        }
        return usersByEmail.values().stream()
                .filter(user -> googleSub.equals(user.googleSub()))
                .findFirst();
    }

    public void markEmailVerified(String email) {
        updateUser(email, user -> new UserAccount(user.id(), user.email(), user.passwordHash(),
                user.shopSlug(), user.role(), true, user.authProvider(), user.googleSub()));
    }

    public void linkGoogle(String email, String googleSub) {
        updateUser(email, user -> new UserAccount(user.id(), user.email(), user.passwordHash(),
                user.shopSlug(), user.role(), true, user.authProvider(), googleSub));
    }

    private interface UserUpdate {
        UserAccount apply(UserAccount user);
    }

    private void updateUser(String email, UserUpdate update) {
        String normalized = normalize(email);
        if (userRepository != null) {
            userRepository.findByEmail(normalized).ifPresent(entity -> {
                UserAccount updated = update.apply(toAccount(entity));
                entity.setEmailVerified(updated.emailVerified());
                entity.setGoogleSub(updated.googleSub());
                userRepository.save(entity);
            });
        } else {
            usersByEmail.computeIfPresent(normalized, (key, user) -> update.apply(user));
        }
    }

    private void saveNewUser(UserAccount account) {
        if (userRepository != null) {
            if (userRepository.existsByEmail(account.email())) {
                throw new DuplicateEmailException();
            }
            try {
                userRepository.save(toEntity(account));
            } catch (DataIntegrityViolationException race) {
                throw new DuplicateEmailException();
            }
        } else if (usersByEmail.putIfAbsent(account.email(), account) != null) {
            throw new DuplicateEmailException();
        }
    }

    private void requireFirstAccount(String email, String shopSlug, StaffRole role) {
        if (findByEmail(email).isPresent()) {
            throw new DuplicateEmailException();
        }
        if (hasUsersForShop(shopSlug)) {
            throw new RegistrationClosedException();
        }
        if (role != StaffRole.OWNER) {
            throw new IllegalArgumentException(
                    "The first account for a shop must be the owner");
        }
    }

    private boolean hasUsersForShop(String shopSlug) {
        if (userRepository != null) {
            return userRepository.existsByShopSlug(shopSlug);
        }
        return usersByEmail.values().stream()
                .anyMatch(user -> user.shopSlug().equals(shopSlug));
    }

    private void requireShop(String shopSlug) {
        // An account must belong to a real shop; otherwise login succeeds
        // for a shop that can never be opened.
        if (shopService.findBySlug(shopSlug).isEmpty()) {
            throw new ShopNotFoundException(shopSlug);
        }
    }

    private UserEntity toEntity(UserAccount account) {
        return new UserEntity(account.id(), account.email(),
                account.passwordHash() == null ? null : account.passwordHash().salt(),
                account.passwordHash() == null ? null : account.passwordHash().value(),
                account.shopSlug(), account.role(), account.emailVerified(),
                account.authProvider(), account.googleSub(), clock.instant());
    }

    private static UserAccount toAccount(UserEntity entity) {
        PasswordHasher.Hash hash = entity.getPasswordHash() == null ? null
                : new PasswordHasher.Hash(entity.getPasswordSalt(), entity.getPasswordHash());
        return new UserAccount(entity.getId(), entity.getEmail(), hash, entity.getShopSlug(),
                entity.getRole(), entity.isEmailVerified(), entity.getAuthProvider(),
                entity.getGoogleSub());
    }

    static String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    public static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
