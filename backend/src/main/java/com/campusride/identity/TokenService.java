package com.campusride.identity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TokenService {
    private final JdbcTemplate jdbc; private final PasswordEncoder passwords; private final LocalOutbox outbox;
    private final SecureRandom random = new SecureRandom(); private final LocalSessionRegistry sessions;
    public TokenService(JdbcTemplate jdbc, PasswordEncoder passwords, LocalOutbox outbox, LocalSessionRegistry sessions) { this.jdbc=jdbc; this.passwords=passwords; this.outbox=outbox; this.sessions=sessions; }
    static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private String newToken() { byte[] b = new byte[32]; random.nextBytes(b); return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
    @Transactional(rollbackFor=Exception.class)
    public void issueActivation(UUID user, String email) throws IOException {
        jdbc.update("UPDATE account_activation_tokens SET revoked_at=now() WHERE user_id=? AND consumed_at IS NULL AND revoked_at IS NULL", user);
        String token=newToken(); jdbc.update("INSERT INTO account_activation_tokens(id,user_id,token_hash,expires_at) VALUES (?,?,?,?)", UUID.randomUUID(),user,hash(token),java.sql.Timestamp.from(Instant.now().plus(Duration.ofHours(24))));
        outbox.deliver("activation", email, token);
    }
    @Transactional(rollbackFor=Exception.class)
    public void issueReset(IdentityStore.Account account) throws IOException {
        jdbc.update("UPDATE password_reset_tokens SET revoked_at=now() WHERE user_id=? AND consumed_at IS NULL AND revoked_at IS NULL", account.id());
        String token=newToken(); jdbc.update("INSERT INTO password_reset_tokens(id,user_id,token_hash,expires_at) VALUES (?,?,?,?)", UUID.randomUUID(),account.id(),hash(token),java.sql.Timestamp.from(Instant.now().plus(Duration.ofMinutes(30))));
        outbox.deliver("reset", account.email(), token);
    }
    @Transactional
    public boolean redeem(String kind, String token, String password) {
        if (token == null || token.length() != 43 || password == null || password.length() < 12 || password.length() > 1024) return false;
        String table = kind.equals("activation") ? "account_activation_tokens" : "password_reset_tokens";
        var users=jdbc.query("SELECT user_id FROM " + table + " WHERE token_hash=? AND consumed_at IS NULL AND revoked_at IS NULL AND expires_at>now() FOR UPDATE", (rs,n)->rs.getObject(1,UUID.class), hash(token));
        if (users.size()!=1) return false;
        UUID user=users.getFirst();
        String condition=kind.equals("activation") ? "u.status='PENDING'" : "u.status='ACTIVE'";
        int changed=jdbc.update("""
            UPDATE users u SET password_hash=?, status='ACTIVE', email_verified_at=COALESCE(email_verified_at, now()), session_version=session_version+1
            WHERE u.id=? AND %s AND EXISTS (SELECT 1 FROM colleges c JOIN student_profiles s ON s.college_id=c.id
                JOIN user_roles ur ON ur.user_id=s.user_id AND ur.college_id=s.college_id AND ur.role_code='STUDENT'
                WHERE c.id=u.college_id AND c.status='ACTIVE' AND s.user_id=u.id AND s.eligibility='APPROVED')
            """.formatted(condition), passwords.encode(password), user);
        if (changed!=1) return false;
        jdbc.update("UPDATE " + table + " SET consumed_at=now() WHERE token_hash=?", hash(token));
        jdbc.update("UPDATE " + table + " SET revoked_at=now() WHERE user_id=? AND consumed_at IS NULL AND revoked_at IS NULL",user);
        if (kind.equals("reset")) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
                @Override public void afterCommit() { sessions.invalidateUser(user); }
            });
        }
        return true;
    }
}
