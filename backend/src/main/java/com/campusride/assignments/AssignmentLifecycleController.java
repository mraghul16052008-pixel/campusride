package com.campusride.assignments;
import com.campusride.staff.StaffPrincipal;
import java.time.LocalDate;import java.util.*;
import org.springframework.http.*;import org.springframework.security.core.Authentication;import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/staff/assignments")
public class AssignmentLifecycleController {
 private final AssignmentLifecycleService service;
 public AssignmentLifecycleController(AssignmentLifecycleService service){this.service=service;}
 private StaffPrincipal actor(Authentication a){if(a==null||!(a.getPrincipal() instanceof StaffPrincipal p))throw new AssignmentLifecycleService.Problem(401,"UNAUTHENTICATED");return p;}
 private UUID uuid(Object x){try{if(!(x instanceof String s)||!s.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new IllegalArgumentException();return UUID.fromString(s);}catch(RuntimeException e){throw new AssignmentLifecycleService.Problem(400,"INVALID_IDENTIFIER");}}
 private LocalDate date(Object x,boolean optional){if(x==null&&optional)return null;try{if(!(x instanceof String s)||!s.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException();return LocalDate.parse(s);}catch(RuntimeException e){throw new AssignmentLifecycleService.Problem(400,"INVALID_DATE");}}
 private ResponseEntity<?> mutate(Authentication a,String id,String key,Map<String,Object> body,String action){
  Set<String> fields=new HashSet<>(Set.of("expectedVersion","reason","confirmed"));if(action.equals("CLOSE"))fields.add("lastValidDate");if(action.equals("REPLACE"))fields.addAll(Set.of("busId","routeId","boardingRouteStopId","alightingRouteStopId","validFrom","validThrough"));
  if(body==null||!body.keySet().equals(fields)||!(body.get("reason") instanceof String reason)||!Boolean.TRUE.equals(body.get("confirmed"))||!(body.get("expectedVersion") instanceof Number v)||!(v instanceof Integer||v instanceof Long)||v.longValue()<0)throw new AssignmentLifecycleService.Problem(400,"INVALID_LIFECYCLE_INPUT");
  boolean replace=action.equals("REPLACE");
  var input=new AssignmentLifecycleService.Input(v.longValue(),reason,true,action.equals("CLOSE")?date(body.get("lastValidDate"),false):null,
   replace?uuid(body.get("busId")):null,replace?uuid(body.get("routeId")):null,replace?uuid(body.get("boardingRouteStopId")):null,replace?uuid(body.get("alightingRouteStopId")):null,replace?date(body.get("validFrom"),false):null,replace?date(body.get("validThrough"),true):null);
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.change(actor(a),uuid(id),action,uuid(key),input));
 }
 @PostMapping("/{id}/closure") public ResponseEntity<?> close(Authentication a,@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> b){return mutate(a,id,key,b,"CLOSE");}
 @PostMapping("/{id}/cancellation") public ResponseEntity<?> cancel(Authentication a,@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> b){return mutate(a,id,key,b,"CANCEL");}
 @PostMapping("/{id}/replacement") public ResponseEntity<?> replace(Authentication a,@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> b){return mutate(a,id,key,b,"REPLACE");}
 @GetMapping("/{id}/events") public ResponseEntity<?> events(Authentication a,@PathVariable String id,@RequestParam(required=false)Long beforeVersion){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.history(actor(a),uuid(id),beforeVersion));}
 @ExceptionHandler(org.springframework.dao.DataAccessException.class) public ResponseEntity<?> unavailable(org.springframework.dao.DataAccessException e){return problem(AssignmentLifecycleService.map(e));}
 @ExceptionHandler(AssignmentLifecycleService.Problem.class) public ResponseEntity<?> problem(AssignmentLifecycleService.Problem p){return ResponseEntity.status(p.status).cacheControl(CacheControl.noStore()).body(Map.of("code",p.code));}
}
