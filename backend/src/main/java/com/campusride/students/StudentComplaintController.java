package com.campusride.students;
import com.campusride.complaints.ComplaintService;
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
@RequestMapping("/api/v1/students/me/complaints")
public class StudentComplaintController {
 private final ComplaintService service;
 public StudentComplaintController(ComplaintService service){this.service=service;}
 private UUID user(Authentication a){return ((PrincipalState)a.getPrincipal()).userId();}
 @PostMapping public ResponseEntity<Map<String,String>> create(Authentication auth,@RequestBody Map<String,Object> body){
  if(!body.keySet().equals(Set.of("category","description","idempotencyKey"))||!(body.get("category") instanceof String category)||!(body.get("description") instanceof String description)||!(body.get("idempotencyKey") instanceof String key))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  var result=service.submit(user(auth),category,description,key);
  return ResponseEntity.status(result.created()?HttpStatus.CREATED:HttpStatus.OK).cacheControl(CacheControl.noStore()).body(Map.of("reference",result.reference(),"status",service.detail(user(auth),result.reference()).status()));
 }
 @GetMapping public ResponseEntity<ComplaintService.Page> list(Authentication auth,@RequestParam(required=false) String cursor,@RequestParam(defaultValue="10") int limit){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(user(auth),cursor,limit));}
 @GetMapping("/{reference}") public ResponseEntity<ComplaintService.Detail> detail(Authentication auth,@PathVariable String reference){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.detail(user(auth),reference));}
 @ExceptionHandler(ComplaintService.RateLimited.class) public ResponseEntity<Map<String,String>> limited(ComplaintService.RateLimited error){return ResponseEntity.status(429).header(HttpHeaders.RETRY_AFTER,Long.toString(error.seconds())).cacheControl(CacheControl.noStore()).body(Map.of("code","RATE_LIMITED"));}
}
