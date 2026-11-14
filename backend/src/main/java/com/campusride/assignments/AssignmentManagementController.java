package com.campusride.assignments;

import com.campusride.staff.StaffPrincipal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/staff/assignments")
public class AssignmentManagementController {
 private final AssignmentManagementService service;
 public AssignmentManagementController(AssignmentManagementService service){this.service=service;}
 private StaffPrincipal principal(Authentication auth){if(auth==null||!(auth.getPrincipal() instanceof StaffPrincipal p))throw new AssignmentManagementService.Problem(401,"UNAUTHENTICATED");return p;}
 private ResponseEntity<?> ok(Object value){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value);}
 private UUID id(Object text){try{if(!(text instanceof String s)||!s.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new IllegalArgumentException();return UUID.fromString(s);}catch(IllegalArgumentException e){throw new AssignmentManagementService.Problem(400,"INVALID_IDENTIFIER");}}
 private LocalDate date(Object value,boolean optional){if(value==null&&optional)return null;try{if(!(value instanceof String s)||!s.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException();return LocalDate.parse(s);}catch(RuntimeException e){throw new AssignmentManagementService.Problem(400,"INVALID_DATE");}}
 @GetMapping("/students") public ResponseEntity<?> students(Authentication a,@RequestParam String q,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.students(principal(a),q,limit,cursor==null?null:id(cursor)));}
 @GetMapping("/students/{student}/history") public ResponseEntity<?> history(Authentication a,@PathVariable String student,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.history(principal(a),id(student),limit,cursor==null?null:id(cursor)));}
 @GetMapping("/choices/buses") public ResponseEntity<?> buses(Authentication a,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.buses(principal(a),limit,cursor==null?null:id(cursor)));}
 @GetMapping("/choices/routes") public ResponseEntity<?> routes(Authentication a,@RequestParam String direction,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.routes(principal(a),direction,limit,cursor==null?null:id(cursor)));}
 @GetMapping("/choices/routes/{route}/stops") public ResponseEntity<?> stops(Authentication a,@PathVariable String route){return ok(service.stops(principal(a),id(route)));}
 @GetMapping("/{assignment}") public ResponseEntity<?> detail(Authentication a,@PathVariable String assignment){return ok(service.detail(principal(a),id(assignment)));}
 @PostMapping public ResponseEntity<?> create(Authentication a,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body){
  if(body==null||!body.keySet().equals(Set.of("studentId","direction","busId","routeId","boardingRouteStopId","alightingRouteStopId","validFrom","validThrough")))throw new AssignmentManagementService.Problem(400,"INVALID_FIELDS");
  if(!(body.get("direction") instanceof String direction))throw new AssignmentManagementService.Problem(400,"INVALID_DIRECTION");
  var input=new AssignmentManagementService.Input(id(body.get("studentId")),direction,id(body.get("busId")),id(body.get("routeId")),id(body.get("boardingRouteStopId")),id(body.get("alightingRouteStopId")),date(body.get("validFrom"),false),date(body.get("validThrough"),true));
  var result=service.create(principal(a),id(key),input);return ResponseEntity.status(result.replay()?200:201).cacheControl(CacheControl.noStore()).body(Map.of("assignmentId",result.assignmentId()));
 }
 @ExceptionHandler(AssignmentManagementService.Problem.class) public ResponseEntity<?> problem(AssignmentManagementService.Problem e){return ResponseEntity.status(e.status).cacheControl(CacheControl.noStore()).body(Map.of("code",e.code));}
 @ExceptionHandler(DataAccessException.class) public ResponseEntity<?> database(DataAccessException e){
  Throwable cause=e;while(cause!=null&&!(cause instanceof SQLException))cause=cause.getCause();
  if(cause instanceof SQLException sql){String state=sql.getSQLState(),message=sql.getMessage()==null?"":sql.getMessage();String code=null;
   if("40P01".equals(state)||"40001".equals(state))code="RETRYABLE_CONFLICT";
   else if("23P01".equals(state))code="ASSIGNMENT_OVERLAP";
   else if("23514".equals(state)&&message.contains("Bus assignment exceeds capacity"))code="CAPACITY_EXCEEDED";
   else if("23514".equals(state)&&message.contains("Assignment requires an active college bus"))code="BUS_INACTIVE";
   else if("23514".equals(state)&&message.contains("Route direction mismatch"))code="DIRECTION_MISMATCH";
   else if("23514".equals(state)&&message.contains("Boarding must precede alighting"))code="INVALID_STOP_ORDER";
   if(code!=null)return ResponseEntity.status(409).cacheControl(CacheControl.noStore()).body(Map.of("code",code));
  }
  return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).body(Map.of("code","UNAVAILABLE"));
 }
}
