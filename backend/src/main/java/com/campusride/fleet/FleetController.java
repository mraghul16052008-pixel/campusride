package com.campusride.fleet;
import com.campusride.staff.StaffPrincipal;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/staff/fleet/buses")
public class FleetController {
 private final FleetService service;
 public FleetController(FleetService service){this.service=service;}
 private StaffPrincipal principal(Authentication auth){return (StaffPrincipal)auth.getPrincipal();}
 private ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
 private static void fields(Map<String,Object> body,Set<String> expected){if(body==null||!body.keySet().equals(expected))throw new FleetService.Problem(400,"INVALID_FIELDS");}
 private static String string(Map<String,Object> body,String key,int min,int max){Object raw=body.get(key);if(!(raw instanceof String s))throw new FleetService.Problem(400,"INVALID_"+key.toUpperCase(Locale.ROOT));s=s.strip();if(s.length()<min||s.length()>max||s.codePoints().anyMatch(Character::isISOControl))throw new FleetService.Problem(400,"INVALID_"+key.toUpperCase(Locale.ROOT));return s;}
 private static UUID uuid(String text){try{if(text==null||!text.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new IllegalArgumentException();return UUID.fromString(text);}catch(IllegalArgumentException e){throw new FleetService.Problem(400,"INVALID_IDENTIFIER");}}
 @GetMapping public ResponseEntity<?> list(Authentication auth,@RequestParam(defaultValue="25") int limit,@RequestParam(required=false)String cursor){return ok(service.list(principal(auth),limit,cursor));}
 @GetMapping("/{id}") public ResponseEntity<?> detail(Authentication auth,@PathVariable String id){return ok(service.detail(principal(auth),uuid(id)));}
 @GetMapping("/{id}/events") public ResponseEntity<?> events(Authentication auth,@PathVariable String id,@RequestParam(defaultValue="25") int limit,@RequestParam(required=false)String cursor){return ok(service.events(principal(auth),uuid(id),limit,cursor));}
 @PostMapping public ResponseEntity<?> create(Authentication auth,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body){
  fields(body,Set.of("code","displayName","capacity"));String code=string(body,"code",1,64).toUpperCase(Locale.ROOT),name=string(body,"displayName",1,200);
  if(!code.matches("[A-Z0-9][A-Z0-9-]{0,63}"))throw new FleetService.Problem(400,"INVALID_CODE");
  Object c=body.get("capacity");if(!(c instanceof Integer capacity)||capacity<=0)throw new FleetService.Problem(400,"INVALID_CAPACITY");
  var result=service.create(principal(auth),uuid(key),code,name,capacity);
  return ResponseEntity.status(result.replay()?200:201).cacheControl(CacheControl.noStore()).body(result.bus());
 }
 @PostMapping("/{id}/status") public ResponseEntity<?> status(Authentication auth,@PathVariable String id,@RequestBody Map<String,Object> body){
  fields(body,Set.of("status","reason","expectedVersion"));String status=string(body,"status",1,16),reason=string(body,"reason",3,500);
  if(!Set.of("ACTIVE","INACTIVE","MAINTENANCE").contains(status))throw new FleetService.Problem(400,"INVALID_STATUS");
  if(reason.codePoints().noneMatch(Character::isLetterOrDigit))throw new FleetService.Problem(400,"INVALID_REASON");
  Object v=body.get("expectedVersion");if(!(v instanceof Integer||v instanceof Long)||((Number)v).longValue()<0)throw new FleetService.Problem(400,"INVALID_VERSION");
  return ok(service.status(principal(auth),uuid(id),status,reason,((Number)v).longValue()));
 }
 @ExceptionHandler(FleetService.Problem.class) public ResponseEntity<?> problem(FleetService.Problem p){return ResponseEntity.status(p.status).cacheControl(CacheControl.noStore()).body(Map.of("code",p.code));}
 @ExceptionHandler(org.springframework.dao.DataAccessException.class) public ResponseEntity<?> database(){return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).body(Map.of("code","UNAVAILABLE"));}
}
