package com.campusride.schedules;
import com.campusride.staff.StaffPrincipal;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/staff/schedules")
public class ScheduleManagementController {
 private final ScheduleManagementService service;public ScheduleManagementController(ScheduleManagementService service){this.service=service;}
 private StaffPrincipal actor(Authentication a){if(a==null||!(a.getPrincipal() instanceof StaffPrincipal p))throw new ScheduleManagementService.Problem(401,"UNAUTHENTICATED");return p;}
 private UUID id(String s){try{if(s==null||!s.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new IllegalArgumentException();return UUID.fromString(s);}catch(IllegalArgumentException e){throw new ScheduleManagementService.Problem(400,"INVALID_IDENTIFIER");}}
 private UUID optional(String s){return s==null?null:id(s);}
 private ResponseEntity<?> ok(Object o){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(o);}
 @GetMapping public ResponseEntity<?> list(Authentication a,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor,@RequestParam(required=false)String status,@RequestParam(required=false)String routeId,@RequestParam(required=false)String direction){return ok(service.list(actor(a),limit,optional(cursor),status,optional(routeId),direction));}
 @GetMapping("/choices/routes")public ResponseEntity<?> routes(Authentication a,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.routes(actor(a),limit,optional(cursor)));}
 @GetMapping("/choices/routes/{route}/stops")public ResponseEntity<?> stops(Authentication a,@PathVariable String route){return ok(service.stops(actor(a),id(route)));}
 @GetMapping("/{schedule}")public ResponseEntity<?> detail(Authentication a,@PathVariable String schedule){return ok(service.detail(actor(a),id(schedule)));}
 @GetMapping("/{schedule}/events")public ResponseEntity<?> events(Authentication a,@PathVariable String schedule,@RequestParam(required=false)Long beforeVersion){return ok(service.events(actor(a),id(schedule),beforeVersion));}
 @PostMapping public ResponseEntity<?> create(Authentication a,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body){var result=service.change(actor(a),null,"CREATE",id(key),body);return ResponseEntity.status(Boolean.TRUE.equals(result.get("replay"))?200:201).cacheControl(CacheControl.noStore()).body(result);}
 @PostMapping("/{schedule}/draft-update")public ResponseEntity<?> update(Authentication a,@PathVariable String schedule,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body){return ok(service.change(actor(a),id(schedule),"UPDATE",id(key),body));}
 @PostMapping("/{schedule}/publication")public ResponseEntity<?> publish(Authentication a,@PathVariable String schedule,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body){return ok(service.change(actor(a),id(schedule),"PUBLISH",id(key),body));}
 @PostMapping("/{schedule}/closure")public ResponseEntity<?> close(Authentication a,@PathVariable String schedule,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body){return ok(service.change(actor(a),id(schedule),"CLOSE",id(key),body));}
 @PostMapping("/{schedule}/withdrawal")public ResponseEntity<?> withdraw(Authentication a,@PathVariable String schedule,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body){return ok(service.change(actor(a),id(schedule),"WITHDRAW",id(key),body));}
 @PostMapping("/{schedule}/supersession")public ResponseEntity<?> supersede(Authentication a,@PathVariable String schedule,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body){return ok(service.change(actor(a),id(schedule),"SUPERSEDE",id(key),body));}
 @ExceptionHandler(ScheduleManagementService.Problem.class)public ResponseEntity<?> problem(ScheduleManagementService.Problem e){return ResponseEntity.status(e.status).cacheControl(CacheControl.noStore()).body(Map.of("code",e.code));}
 @ExceptionHandler(DataAccessException.class)public ResponseEntity<?> database(DataAccessException e){return problem(ScheduleManagementService.map(e));}
 @ExceptionHandler({org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,org.springframework.http.converter.HttpMessageNotReadableException.class})public ResponseEntity<?> invalid(){return problem(new ScheduleManagementService.Problem(400,"INVALID_INPUT"));}
}
