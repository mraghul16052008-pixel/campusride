package com.campusride.trips;

import com.campusride.staff.StaffPrincipal;
import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/staff")
public class TripOperationController {
 private final TripOperationService service;
 public TripOperationController(TripOperationService service){this.service=service;}
 private StaffPrincipal actor(Authentication a){if(a==null||!(a.getPrincipal() instanceof StaffPrincipal p))throw new TripOperationService.Problem(401,"UNAUTHENTICATED");return p;}
 private UUID id(String value){return TripOperationInput.uuid(value);}
 private ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
 private ResponseEntity<?> command(Authentication a,boolean personnel,UUID target,String action,String key,Map<String,Object> body,HttpServletRequest request){var result=service.changeHttp(actor(a),personnel,target,action,id(key),body,request);return ResponseEntity.status(target==null&&!Boolean.TRUE.equals(result.get("replay"))?201:200).cacheControl(CacheControl.noStore()).body(result);}
 @GetMapping("/personnel")public ResponseEntity<?> personnel(Authentication a,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor,@RequestParam(required=false)String status,@RequestParam(required=false)String duty){return ok(service.list(actor(a),true,limit,cursor,status,null,null,null,duty));}
 @GetMapping("/personnel/{person}")public ResponseEntity<?> person(Authentication a,@PathVariable String person){return ok(service.detail(actor(a),true,id(person)));}
 @GetMapping("/personnel/{person}/events")public ResponseEntity<?> personnelEvents(Authentication a,@PathVariable String person,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.events(actor(a),true,id(person),limit,cursor));}
 @PostMapping("/personnel")public ResponseEntity<?> register(Authentication a,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,HttpServletRequest request){return command(a,true,null,"REGISTER",key,body,request);}
 @PostMapping("/personnel/{person}/update")public ResponseEntity<?> update(Authentication a,@PathVariable String person,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,HttpServletRequest request){return command(a,true,id(person),"UPDATE",key,body,request);}
 @GetMapping("/trips")public ResponseEntity<?> trips(Authentication a,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor,@RequestParam(required=false)String state,@RequestParam(required=false)String routeId,@RequestParam(required=false)String direction,@RequestParam(required=false)String serviceDate){return ok(service.list(actor(a),false,limit,cursor,state,routeId==null?null:id(routeId),direction,serviceDate==null?null:TripOperationInput.date(serviceDate),null));}
 @GetMapping("/trips/choices")public ResponseEntity<?> choices(Authentication a,@RequestParam String kind,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.choices(actor(a),kind,limit,cursor));}
 @GetMapping("/trips/{trip}")public ResponseEntity<?> trip(Authentication a,@PathVariable String trip){return ok(service.detail(actor(a),false,id(trip)));}
 @GetMapping("/trips/{trip}/events")public ResponseEntity<?> tripEvents(Authentication a,@PathVariable String trip,@RequestParam(defaultValue="25")int limit,@RequestParam(required=false)String cursor){return ok(service.events(actor(a),false,id(trip),limit,cursor));}
 @PostMapping("/trips/preview")public ResponseEntity<?> preview(Authentication a,@RequestBody Map<String,Object> body){return ok(service.preview(actor(a),body));}
 @PostMapping("/trips")public ResponseEntity<?> create(Authentication a,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,HttpServletRequest request){return command(a,false,null,"CREATE",key,body,request);}
 @PostMapping("/trips/{trip}/crew")public ResponseEntity<?> crew(Authentication a,@PathVariable String trip,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,HttpServletRequest request){return command(a,false,id(trip),"CREW",key,body,request);}
 @PostMapping("/trips/{trip}/start")public ResponseEntity<?> start(Authentication a,@PathVariable String trip,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,HttpServletRequest request){return command(a,false,id(trip),"START",key,body,request);}
 @PostMapping("/trips/{trip}/cancellation")public ResponseEntity<?> cancel(Authentication a,@PathVariable String trip,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,HttpServletRequest request){return command(a,false,id(trip),"CANCEL",key,body,request);}
 @PostMapping("/trips/{trip}/completion")public ResponseEntity<?> complete(Authentication a,@PathVariable String trip,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,HttpServletRequest request){return command(a,false,id(trip),"COMPLETE",key,body,request);}
 @PostMapping("/trips/{trip}/abortion")public ResponseEntity<?> abort(Authentication a,@PathVariable String trip,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,HttpServletRequest request){return command(a,false,id(trip),"ABORT",key,body,request);}
 @ExceptionHandler(TripOperationService.Problem.class)public ResponseEntity<?> problem(TripOperationService.Problem p){return ResponseEntity.status(p.status).cacheControl(CacheControl.noStore()).body(Map.of("code",p.code));}
 @ExceptionHandler({org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,org.springframework.http.converter.HttpMessageNotReadableException.class,org.springframework.web.bind.MissingServletRequestParameterException.class})public ResponseEntity<?> invalid(){return problem(TripOperationInput.invalid());}
}
