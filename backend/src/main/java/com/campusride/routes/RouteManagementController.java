package com.campusride.routes;
import com.campusride.staff.StaffPrincipal;
import java.util.*;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/staff/routes")
public class RouteManagementController {
 private final RouteManagementService service;
 public RouteManagementController(RouteManagementService service){this.service=service;}
 private StaffPrincipal principal(Authentication a){return (StaffPrincipal)a.getPrincipal();}
 private ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
 private static void fields(Map<?,?> body,Set<String> expected){if(body==null||!body.keySet().equals(expected))throw new RouteManagementService.Problem(400,"INVALID_FIELDS");}
 private static String value(Map<?,?> body,String key,int max){Object raw=body.get(key);if(!(raw instanceof String s))throw new RouteManagementService.Problem(400,"INVALID_INPUT");s=s.strip();if(s.isEmpty()||s.length()>max||s.codePoints().anyMatch(Character::isISOControl))throw new RouteManagementService.Problem(400,"INVALID_INPUT");return s;}
 private static String code(Map<?,?> body){String c=value(body,"code",64).toUpperCase(Locale.ROOT);if(!c.matches("[A-Z0-9][A-Z0-9-]{0,63}"))throw new RouteManagementService.Problem(400,"INVALID_CODE");return c;}
 private static UUID uuid(Object text){try{if(!(text instanceof String s)||!s.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new IllegalArgumentException();return UUID.fromString(s);}catch(IllegalArgumentException e){throw new RouteManagementService.Problem(400,"INVALID_IDENTIFIER");}}
 @GetMapping public ResponseEntity<?> list(Authentication a,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.list(principal(a),limit,cursor));}
 @GetMapping("/stops") public ResponseEntity<?> stops(Authentication a,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.stops(principal(a),limit,cursor));}
 @GetMapping("/{id}") public ResponseEntity<?> detail(Authentication a,@PathVariable String id){return ok(service.detail(principal(a),uuid(id)));}
 @GetMapping("/{id}/events") public ResponseEntity<?> events(Authentication a,@PathVariable String id,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.events(principal(a),uuid(id),limit,cursor));}
 @PostMapping public ResponseEntity<?> create(Authentication a,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body){
  fields(body,Set.of("code","name","direction","stops"));String code=code(body),name=value(body,"name",200),direction=value(body,"direction",16);if(!Set.of("INBOUND","OUTBOUND").contains(direction))throw new RouteManagementService.Problem(400,"INVALID_DIRECTION");
  if(!(body.get("stops") instanceof List<?> list)||list.size()<2||list.size()>100)throw new RouteManagementService.Problem(400,"INVALID_STOPS");
  List<RouteManagementService.StopSpec> stops=new ArrayList<>();Set<UUID> ids=new HashSet<>();Set<String> codes=new HashSet<>();
  for(Object item:list){if(!(item instanceof Map<?,?> entry))throw new RouteManagementService.Problem(400,"INVALID_STOPS");
   if(entry.keySet().equals(Set.of("existingStopId"))){UUID id=uuid(entry.get("existingStopId"));if(!ids.add(id))throw new RouteManagementService.Problem(400,"DUPLICATE_STOP");stops.add(new RouteManagementService.StopSpec(id,null,null));}
   else if(entry.keySet().equals(Set.of("newStop"))&&entry.get("newStop") instanceof Map<?,?> next){fields(next,Set.of("code","name"));String c=code(next),n=value(next,"name",200);if(!codes.add(c))throw new RouteManagementService.Problem(400,"DUPLICATE_STOP");stops.add(new RouteManagementService.StopSpec(null,c,n));}
   else throw new RouteManagementService.Problem(400,"INVALID_FIELDS");
  }
  var result=service.create(principal(a),uuid(key),code,name,direction,stops);return ResponseEntity.status(result.replay()?200:201).cacheControl(CacheControl.noStore()).body(result.route());
 }
 @ExceptionHandler(RouteManagementService.Problem.class) public ResponseEntity<?> problem(RouteManagementService.Problem p){return ResponseEntity.status(p.status).cacheControl(CacheControl.noStore()).body(Map.of("code",p.code));}
 @ExceptionHandler(org.springframework.dao.DataAccessException.class) public ResponseEntity<?> database(){return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).body(Map.of("code","UNAVAILABLE"));}
}
