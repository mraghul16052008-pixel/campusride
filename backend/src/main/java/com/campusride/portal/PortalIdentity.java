package com.campusride.portal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class PortalIdentity {
    public record Principal(UUID id, String role, long version) {}
    record Account(Principal principal, String name, String passwordHash) {}
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final String dummy;

    public PortalIdentity(JdbcTemplate jdbc, PasswordEncoder passwords) {
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.dummy = passwords.encode("not-a-real-portal-password-d1c2");
    }

    private static boolean supported(String role) { return "PARENT".equals(role) || "DRIVER".equals(role); }

    Optional<Account> login(String role, String email, String password) {
        if (!supported(role) || email.isBlank() || email.length() > 254 || password == null || password.length() > 1024) return Optional.empty();
        var accounts = jdbc.query("""
            SELECT a.id,a.session_version,a.display_name,a.password_hash
            FROM public.portal_accounts a JOIN public.colleges c ON c.id=a.college_id
            WHERE a.account_role=? AND a.email=? AND a.status='ACTIVE' AND c.status='ACTIVE'
            """, (rs, i) -> new Account(new Principal(rs.getObject(1, UUID.class),role,rs.getLong(2)),rs.getString(3),rs.getString(4)),role,email);
        var account = accounts.stream().findFirst();
        return passwords.matches(password, account.map(Account::passwordHash).orElse(dummy)) ? account : Optional.empty();
    }

    public Optional<String> name(Principal p) {
        if (!supported(p.role())) return Optional.empty();
        return jdbc.query("""
            SELECT a.display_name FROM public.portal_accounts a JOIN public.colleges c ON c.id=a.college_id
            WHERE a.id=? AND a.account_role=? AND a.session_version=? AND a.status='ACTIVE' AND c.status='ACTIVE'
            """, (rs,i)->rs.getString(1),p.id(),p.role(),p.version()).stream().findFirst();
    }

    public static String inviteHash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    boolean activate(String role, String token, String password) {
        if (!supported(role) || token == null || !token.matches("[A-Za-z0-9_-]{43}") || password == null || password.length() < 12 || password.length() > 1024) return false;
        // A single conditional UPDATE consumes the invite atomically, even on concurrent redemption.
        return jdbc.update("""
            UPDATE public.portal_accounts a
            SET password_hash=?, status='ACTIVE', invite_hash=NULL, invite_expires_at=NULL
            WHERE a.account_role=? AND a.invite_hash=? AND a.status='PENDING' AND a.invite_expires_at>clock_timestamp()
              AND EXISTS (SELECT 1 FROM public.colleges c WHERE c.id=a.college_id AND c.status='ACTIVE')
            """,passwords.encode(password),role,inviteHash(token)) == 1;
    }
}
