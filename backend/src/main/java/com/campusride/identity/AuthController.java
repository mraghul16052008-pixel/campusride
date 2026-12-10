package com.campusride.identity;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import com.campusride.staff.StaffIdentityStore;
import com.campusride.staff.StaffPrincipal;
import com.campusride.staff.StaffAuthController;
import com.campusride.portal.PortalIdentity;
import com.campusride.portal.PortalAuthController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final IdentityStore store; private final PasswordEncoder passwords; private final TokenService tokens;
    private final String dummyHash; private final LocalSessionRegistry sessions; private final StaffIdentityStore staff; private final PortalIdentity portals;
    public AuthController(IdentityStore store, PasswordEncoder passwords, TokenService tokens, LocalSessionRegistry sessions, StaffIdentityStore staff, PortalIdentity portals) {
        this.store=store; this.passwords=passwords; this.tokens=tokens; this.sessions=sessions; this.staff=staff; this.portals=portals; this.dummyHash=passwords.encode("not-a-real-campusride-password-483920");
    }
    record LoginRequest(String email, String password) {}
    record EmailRequest(String email) {}
    record TokenRequest(String token, String password) {}
    private String normalize(String s) { return s == null ? "" : s.strip().toLowerCase(Locale.ROOT); }
    @GetMapping("/csrf") public Map<String,String> csrf(CsrfToken token) { return Map.of("headerName",token.getHeaderName(),"token",token.getToken()); }
    @PostMapping("/login") public ResponseEntity<?> login(@RequestBody LoginRequest body, HttpServletRequest req, HttpServletResponse res) {
        String email=normalize(body.email()); String password=body.password();
        if (email.length()>254 || password == null || password.length()>1024) return ResponseEntity.status(401).body(Map.of("code","INVALID_CREDENTIALS"));
        var account=store.byEmail(email); boolean matches=passwords.matches(password, account.map(IdentityStore.Account::passwordHash).orElse(dummyHash));
        if (!matches || account.isEmpty()) return ResponseEntity.status(401).body(Map.of("code","INVALID_CREDENTIALS"));
        var a=account.get(); var old=req.getSession(false); if(old!=null) old.invalidate(); SecurityContextHolder.clearContext();
        var context=SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new PrincipalState(a.id(),a.sessionVersion()), null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
        SecurityContextHolder.setContext(context); new HttpSessionSecurityContextRepository().saveContext(context, req, res); sessions.register(a.id(), req.getSession());
        return ResponseEntity.ok(profile(a));
    }
    private Map<String,Object> profile(IdentityStore.Account a) { return Map.of("email",a.email(),"name",a.name(),"studentNumber",a.studentNumber(),"collegeId",a.collegeId().toString(),"role","STUDENT"); }
    @GetMapping("/me") public Map<String,Object> me(org.springframework.security.core.Authentication auth) {
        var principal=(PrincipalState) auth.getPrincipal(); return profile(store.byId(principal.userId()).orElseThrow());
    }
    @GetMapping("/session") public ResponseEntity<?> session(org.springframework.security.core.Authentication auth,HttpServletRequest req) {
        Object p=auth.getPrincipal();
        Object body;
        if (p instanceof PrincipalState s) body=profile(store.byId(s.userId()).orElseThrow());
        else if (p instanceof StaffPrincipal a) body=StaffAuthController.profile(staff.byId(a.staffId()).orElseThrow(),req.getSession(false),sessions);
        else if (p instanceof PortalIdentity.Principal portal) {
            var name=portals.name(portal);
            if (name.isEmpty()) return ResponseEntity.status(401).cacheControl(org.springframework.http.CacheControl.noStore()).build();
            body=PortalAuthController.profile(portal,name.get());
        } else return ResponseEntity.status(401).cacheControl(org.springframework.http.CacheControl.noStore()).build();
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(body);
    }
    @PostMapping("/logout") public ResponseEntity<Void> logout(HttpServletRequest req, HttpServletResponse res) {
        var session=req.getSession(false); if (session!=null) session.invalidate(); SecurityContextHolder.clearContext();
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("JSESSIONID", "").httpOnly(true).secure(req.isSecure()).sameSite("Lax").path("/").maxAge(0).build().toString());
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/forgot-password") public ResponseEntity<?> forgot(@RequestBody EmailRequest body) {
        String email=normalize(body.email()); if (email.length() <= 254) { var a=store.byEmail(email); if(a.isPresent()) { try { tokens.issueReset(a.get()); } catch (java.io.IOException e) { org.slf4j.LoggerFactory.getLogger(AuthController.class).warn("Local recovery delivery failed"); } } }
        return ResponseEntity.ok(Map.of("message", "If the account is eligible, recovery instructions have been sent."));
    }
    @PostMapping("/reset-password") public ResponseEntity<?> reset(@RequestBody TokenRequest body) { return redeem("reset",body); }
    @PostMapping("/activate") public ResponseEntity<?> activate(@RequestBody TokenRequest body) { return redeem("activation",body); }
    private ResponseEntity<?> redeem(String kind, TokenRequest body) {
        if (!tokens.redeem(kind,body.token(),body.password())) return ResponseEntity.badRequest().body(Map.of("code","INVALID_OR_EXPIRED_TOKEN_OR_PASSWORD"));
        return ResponseEntity.ok(Map.of("message", "Password set. Please sign in."));
    }
}
