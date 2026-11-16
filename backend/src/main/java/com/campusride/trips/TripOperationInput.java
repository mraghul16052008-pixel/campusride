package com.campusride.trips;

import java.time.LocalDate;
import java.util.*;

/** HTTP shapes only. Eligibility, locking and lifecycle decisions belong to V22. */
final class TripOperationInput {
 private TripOperationInput() {}
 static TripOperationService.Problem invalid(){return new TripOperationService.Problem(400,"INVALID_REVIEW_REQUEST");}
 static UUID uuid(String value){try{if(value==null||!value.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw invalid();return UUID.fromString(value);}catch(IllegalArgumentException e){throw invalid();}}
 static LocalDate date(String value){try{if(value==null||!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw invalid();var d=LocalDate.parse(value);if(d.getYear()<2000)throw invalid();return d;}catch(java.time.DateTimeException e){throw invalid();}}
 static String text(Object v,int min,int max){if(!(v instanceof String s)||!s.equals(s.strip())||s.codePointCount(0,s.length())<min||s.codePointCount(0,s.length())>max||s.codePoints().anyMatch(Character::isISOControl))throw invalid();return s;}
 static void version(Object v){if(!(v instanceof Number)||!v.toString().matches("[0-9]+"))throw invalid();try{Long.parseLong(v.toString());}catch(NumberFormatException e){throw invalid();}}
 static void choice(Object v,String... choices){if(!(v instanceof String)||!Arrays.asList(choices).contains(v))throw invalid();}
 static void fields(Map<String,Object> body,String... names){if(body==null||!body.keySet().equals(Set.of(names)))throw invalid();}
 static void fingerprint(Object v){if(!(v instanceof String s)||!s.matches("[0-9a-f]{64}"))throw invalid();}
 static void duties(Object value){if(!(value instanceof List<?> list)||list.isEmpty()||list.size()>2||new HashSet<>(list).size()!=list.size())throw invalid();for(var d:list)choice(d,"DRIVER","CONDUCTOR");}
 static void validate(boolean personnel,String action,Map<String,Object> body){
  if(personnel){
   switch(action){
    case "REGISTER" -> {fields(body,"code","displayName","duties","reason","confirmed");String c=text(body.get("code"),1,64);if(!c.toUpperCase(Locale.ROOT).matches("[A-Z0-9][A-Z0-9_-]{0,63}"))throw invalid();}
    case "UPDATE" -> {fields(body,"expectedVersion","displayName","duties","status","reason","confirmed");version(body.get("expectedVersion"));choice(body.get("status"),"ACTIVE","INACTIVE");}
    default -> throw invalid();
   }
   text(body.get("displayName"),1,200);duties(body.get("duties"));
  }else switch(action){
   case "CREATE" -> {fields(body,"busId","expectedBusVersion","routeId","direction","serviceDate","expectedSourceVersion","sourceFingerprint","reason","confirmed");uuid(text(body.get("busId"),36,36));uuid(text(body.get("routeId"),36,36));date(text(body.get("serviceDate"),10,10));choice(body.get("direction"),"INBOUND","OUTBOUND");version(body.get("expectedBusVersion"));version(body.get("expectedSourceVersion"));fingerprint(body.get("sourceFingerprint"));}
   case "CREW" -> {fields(body,"expectedVersion","driverId","expectedDriverVersion","conductorChoice","conductorId","expectedConductorVersion","noConductorReason","reason","confirmed");version(body.get("expectedVersion"));uuid(text(body.get("driverId"),36,36));version(body.get("expectedDriverVersion"));choice(body.get("conductorChoice"),"ASSIGNED","NO_CONDUCTOR");if("ASSIGNED".equals(body.get("conductorChoice"))){uuid(text(body.get("conductorId"),36,36));version(body.get("expectedConductorVersion"));if(body.get("noConductorReason")!=null)throw invalid();}else{if(body.get("conductorId")!=null||body.get("expectedConductorVersion")!=null)throw invalid();text(body.get("noConductorReason"),3,500);}}
   case "START" -> {fields(body,"expectedVersion","sourceFingerprint","reason","confirmed");version(body.get("expectedVersion"));fingerprint(body.get("sourceFingerprint"));}
   case "CANCEL","COMPLETE","ABORT" -> {fields(body,"expectedVersion","reason","confirmed");version(body.get("expectedVersion"));}
   default -> throw invalid();
  }
  if(!Boolean.TRUE.equals(body.get("confirmed")))throw invalid();text(body.get("reason"),3,500);
 }
}
