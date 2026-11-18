package com.campusride.staff;
import com.campusride.identity.LocalSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/staff")
public class StaffAuthController {
 private final StaffIdentityStore store; private final StaffTokenService tokens; private final PasswordEncoder passwords; private final LocalSessionRegistry sessions; private final String dummy;
 public StaffAuthController(StaffIdentityStore store, StaffTokenService tokens, PasswordEncoder passwords, LocalSessionRegistry sessions) { this.store=store;this.tokens=tokens;this.passwords=passwords;this.sessions=sessions;this.dummy=passwords.encode("not-a-real-staff-password-652081"); }
 record Login(String email,String password) {} record Email(String email) {} record Token(String token,String password) {}
 private String normalize(String email) { return email==null?"":email.strip().toLowerCase(Locale.ROOT); }
 /** A correlation value only: never accepted as authentication or request ownership. */
 public static Map<String,Object> profile(StaffIdentityStore.Account a, HttpSession session, LocalSessionRegistry sessions) {
  var binding=session==null?null:sessions.bindingFor(a.id(),session);
  if(binding==null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  return Map.of("name",a.name(),"collegeName",a.collegeName(),"role","TRANSPORT_ADMIN","sessionBinding",binding.toString());
 }
 private ResponseEntity<?> response(Object body) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body); }
 @PostMapping("/auth/login") public ResponseEntity<?> login(@RequestBody Login body,HttpServletRequest req,HttpServletResponse res) {
  String email=normalize(body.email()); String password=body.password();
  if(email.length()>254||password==null||password.length()>1024) return ResponseEntity.status(401).cacheControl(CacheControl.noStore()).body(Map.of("code","INVALID_CREDENTIALS"));
  var account=store.byEmail(email); boolean matches=passwords.matches(password,account.map(StaffIdentityStore.Account::passwordHash).orElse(dummy));
  if(!matches||account.isEmpty()) return ResponseEntity.status(401).cacheControl(CacheControl.noStore()).body(Map.of("code","INVALID_CREDENTIALS"));
  var previous=req.getSession(false); if(previous!=null) previous.invalidate(); SecurityContextHolder.clearContext();
  var a=account.get(); var context=SecurityContextHolder.createEmptyContext();
  context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new StaffPrincipal(a.id(),a.sessionVersion()),null,List.of(new SimpleGrantedAuthority("ROLE_TRANSPORT_ADMIN"))));
  SecurityContextHolder.setContext(context); new HttpSessionSecurityContextRepository().saveContext(context,req,res); sessions.register(a.id(),req.getSession());
  return response(profile(a,req.getSession(false),sessions));
 }
 @GetMapping("/me") public ResponseEntity<?> me(Authentication auth,HttpServletRequest req) { var p=(StaffPrincipal)auth.getPrincipal(); return response(profile(store.byId(p.staffId()).orElseThrow(),req.getSession(false),sessions)); }
 @PostMapping("/auth/forgot-password") public ResponseEntity<?> forgot(@RequestBody Email body) {
  String email=normalize(body.email()); if(email.length()<=254) store.byEmail(email).ifPresent(a->{try{tokens.issue(a.collegeId(),a.id(),a.email(),false);}catch(java.io.IOException e){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Local staff recovery delivery failed");}});
  return response(Map.of("message","If the account is eligible, recovery instructions have been sent."));
 }
 @PostMapping("/auth/activate") public ResponseEntity<?> activate(@RequestBody Token body) { return redeem(true,body); }
 @PostMapping("/auth/reset-password") public ResponseEntity<?> reset(@RequestBody Token body) { return redeem(false,body); }
 private ResponseEntity<?> redeem(boolean activation,Token body) { if(!tokens.redeem(activation,body.token(),body.password())) return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(Map.of("code","INVALID_OR_EXPIRED_TOKEN_OR_PASSWORD")); return response(Map.of("message","Password set. Please sign in.")); }
}
