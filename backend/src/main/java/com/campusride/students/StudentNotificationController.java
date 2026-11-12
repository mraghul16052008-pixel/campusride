package com.campusride.students;

import com.campusride.identity.PrincipalState;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/students/me/notifications")
public class StudentNotificationController {
 private final StudentNotificationService service;
 public StudentNotificationController(StudentNotificationService service) { this.service=service; }
 @GetMapping public ResponseEntity<StudentNotificationService.Page> list(Authentication auth,@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(((PrincipalState)auth.getPrincipal()).userId(),cursor,limit));
 }
 @PostMapping("/{id}/read") public ResponseEntity<Void> read(Authentication auth,@PathVariable UUID id) {
  service.markRead(((PrincipalState)auth.getPrincipal()).userId(),id);return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
 }
}
