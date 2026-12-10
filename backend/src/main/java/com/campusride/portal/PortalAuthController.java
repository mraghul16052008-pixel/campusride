package com.campusride.portal;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/portal/auth")
public class PortalAuthController {
    private final PortalIdentity store;
    public PortalAuthController(PortalIdentity store) { this.store = store; }

    record Login(String email, String password) {}
    record Activation(String token, String password) {}

    @PostMapping("/{role:parent|driver}/login")
    public ResponseEntity<?> login(@PathVariable String role, @RequestBody Login input, HttpServletRequest req, HttpServletResponse res) {
        var account = store.login(role.toUpperCase(Locale.ROOT), input.email() == null ? "" : input.email().strip().toLowerCase(Locale.ROOT), input.password());
        if (account.isEmpty()) return ResponseEntity.status(401).cacheControl(CacheControl.noStore()).body(Map.of("code","INVALID_CREDENTIALS"));
        var prior = req.getSession(false);
        if (prior != null) prior.invalidate();
        SecurityContextHolder.clearContext();
        var context = SecurityContextHolder.createEmptyContext();
        var a = account.get();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(a.principal(),null,List.of(new SimpleGrantedAuthority("ROLE_"+a.principal().role()))));
        SecurityContextHolder.setContext(context);
        new HttpSessionSecurityContextRepository().saveContext(context,req,res);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profile(a.principal(),a.name()));
    }

    @PostMapping("/{role:parent|driver}/activate")
    public ResponseEntity<?> activate(@PathVariable String role, @RequestBody Activation input) {
        if (!store.activate(role.toUpperCase(Locale.ROOT),input.token(),input.password()))
            return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(Map.of("code","INVALID_OR_EXPIRED_TOKEN_OR_PASSWORD"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("message","Password set. Please sign in."));
    }

    public static Map<String,String> profile(PortalIdentity.Principal p, String name) {
        return Map.of("name",name,"role",p.role());
    }
}
