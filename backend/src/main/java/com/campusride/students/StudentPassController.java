package com.campusride.students;
import com.campusride.identity.PrincipalState;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
@RestController
@RequestMapping("/api/v1/students/me/pass")
public class StudentPassController {
 private final StudentPassService service;
 public StudentPassController(StudentPassService service) { this.service=service; }
 @GetMapping public ResponseEntity<StudentPassService.Pass> pass(Authentication authentication) {
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.pass((PrincipalState)authentication.getPrincipal()));
 }
 @PostMapping("/credentials") public ResponseEntity<StudentPassService.Credential> issue(Authentication authentication,HttpServletRequest request) {
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.issue((PrincipalState)authentication.getPrincipal(),request.getSession(false)));
 }
}
