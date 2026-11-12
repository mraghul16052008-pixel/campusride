package com.campusride.students;
import com.campusride.feedback.StudentFeedbackService;
import com.campusride.identity.PrincipalState;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController
@RequestMapping("/api/v1/students/me/feedback")
public class StudentFeedbackController {
 private final StudentFeedbackService service;
 public StudentFeedbackController(StudentFeedbackService service){this.service=service;}
 private UUID user(Authentication auth){return ((PrincipalState)auth.getPrincipal()).userId();}
 @PostMapping public ResponseEntity<Map<String,String>> submit(Authentication auth,@RequestBody Map<String,Object> body){
  if(!body.keySet().equals(Set.of("category","content","idempotencyKey"))||!(body.get("category") instanceof String category)||!(body.get("content") instanceof String content)||!(body.get("idempotencyKey") instanceof String key))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  var result=service.submit(user(auth),category,content,key);return ResponseEntity.status(result.created()?HttpStatus.CREATED:HttpStatus.OK).cacheControl(CacheControl.noStore()).body(Map.of("message","Feedback submitted"));
 }
 @GetMapping public ResponseEntity<StudentFeedbackService.Page> history(Authentication auth,@RequestParam(required=false) String cursor,@RequestParam(defaultValue="10") int limit){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.history(user(auth),cursor,limit));}
 @ExceptionHandler(StudentFeedbackService.RateLimited.class) public ResponseEntity<Map<String,String>> limited(StudentFeedbackService.RateLimited e){return ResponseEntity.status(429).header(HttpHeaders.RETRY_AFTER,Long.toString(e.seconds())).cacheControl(CacheControl.noStore()).body(Map.of("code","RATE_LIMITED"));}
}
