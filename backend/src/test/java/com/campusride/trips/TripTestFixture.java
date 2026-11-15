package com.campusride.trips;

import java.sql.*;
import java.time.*;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;

/** Fictional JDBC fixtures only. Never an HTTP or production command service. */
final class TripTestFixture {
 static final JsonMapper JSON=JsonMapper.builder().build();
 final String url,cid=id(),actor=id(),grant=id(),route=id(),board=id(),alight=id(),first=id(),last=id();
 final LocalDate day;final String zone;String schedule,driver,conductor;final List<String>buses=new ArrayList<>();
 static String id(){return UUID.randomUUID().toString();}static String q(String v){return v==null?"NULL":"'"+v.replace("'","''")+"'";}
 static String scalar(Connection c,String sql)throws SQLException{return TripFlywayVerificationTest.scalar(c,sql);}static void sql(Connection c,String sql)throws SQLException{TripFlywayVerificationTest.sql(c,sql);}
 Connection fixture()throws SQLException{return TripFlywayVerificationTest.migration(url);}
 Connection runtime()throws SQLException{return DriverManager.getConnection(url,TripFlywayVerificationTest.env("CAMPUSRIDE_DB_USER"),TripFlywayVerificationTest.env("CAMPUSRIDE_DB_PASSWORD"));}
 TripTestFixture()throws Exception{this(TripFlywayVerificationTest.url(),LocalDate.now(ZoneOffset.UTC),"UTC","08:00","09:00");}
 TripTestFixture(String u,LocalDate d,String z,String start,String end)throws Exception{this(u,d,z,start,end,false);}
 TripTestFixture(String u,LocalDate d,String z,String start,String end,boolean middle)throws Exception{
  url=u;day=d;zone=z;
  try(var c=fixture()){
   sql(c,"INSERT INTO colleges(id,code,name,status,timezone) VALUES("+q(cid)+","+q(cid)+",'Fictional college','ACTIVE',"+q(zone)+")");
   sql(c,"INSERT INTO staff_accounts(id,college_id,email,display_name,password_hash,status,email_verified_at) VALUES("+q(actor)+","+q(cid)+","+q(actor+"@example.test")+",'Fictional operator','not-a-login-credential','ACTIVE',clock_timestamp())");
   sql(c,"INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES("+q(grant)+","+q(cid)+","+q(actor)+",'TRANSPORT_ADMIN')");
   sql(c,"INSERT INTO routes(id,college_id,code,name,status,intended_direction) VALUES("+q(route)+","+q(cid)+",'R1','Fictional route','ACTIVE','INBOUND')");
   sql(c,"INSERT INTO stops(id,college_id,code,name,status) VALUES("+q(first)+","+q(cid)+",'S1','First','ACTIVE'),("+q(last)+","+q(cid)+",'S2','Last','ACTIVE')");
   sql(c,"INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES("+q(board)+","+q(cid)+","+q(route)+","+q(first)+",1),("+q(alight)+","+q(cid)+","+q(route)+","+q(last)+",2)");
   if(middle){String stop=id();sql(c,"UPDATE route_stops SET stop_order=3 WHERE id="+q(alight));sql(c,"INSERT INTO stops(id,college_id,code,name,status) VALUES("+q(stop)+","+q(cid)+",'MID','Untimed middle','ACTIVE')");sql(c,"INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES("+q(id())+","+q(cid)+","+q(route)+","+q(stop)+",2)");}
   for(int i=0;i<3;i++){String bus=id();sql(c,"INSERT INTO buses(id,college_id,code,display_name,capacity,status) VALUES("+q(bus)+","+q(cid)+","+q(bus)+",'Fictional bus',40,'ACTIVE')");buses.add(bus);}
  }
  var times=new ArrayList<Map<String,Object>>();if(start!=null)times.add(Map.of("routeStopId",board,"plannedTime",start.substring(0,5)));if(end!=null)times.add(Map.of("routeStopId",alight,"plannedTime",end.substring(0,5)));
  var body=Map.of("routeId",route,"direction","INBOUND","effectiveFrom",day.toString(),"effectiveThrough",day.plusDays(5).toString(),"weekdays",List.of(1,2,3,4,5,6,7),"stopTimes",times);
  String result=scheduleCommand(null,"CREATE",body);schedule=JSON.readTree(result).get("scheduleId").asText();
  // Trusted fixture-only legacy precision, before publication. No production input contract changes.
  try(var c=fixture()){if(start!=null&&start.length()>5)sql(c,"UPDATE transport_schedule_stop_times SET planned_time="+q(start)+"::time WHERE schedule_id="+q(schedule)+" AND route_stop_id="+q(board));if(end!=null&&end.length()>5)sql(c,"UPDATE transport_schedule_stop_times SET planned_time="+q(end)+"::time WHERE schedule_id="+q(schedule)+" AND route_stop_id="+q(alight));}
  scheduleCommand(schedule,"PUBLISH",Map.of("expectedVersion",0,"reason","Fictional publication","confirmed",true));
  try(var c=fixture()){if(scalar(c,"SELECT to_regclass('public.transport_personnel') IS NOT NULL").equals("t")){driver=register("DRIVER");conductor=register("CONDUCTOR");}}
 }
 String sv()throws Exception{try(var c=fixture()){return scalar(c,"SELECT session_version FROM staff_accounts WHERE id="+q(actor));}}
 String scheduleSql(String target,String action,Map<String,Object> body)throws Exception{return "SELECT public.manage_planned_schedule("+q(cid)+","+q(actor)+","+sv()+","+q(target)+","+q(action)+","+q(id())+","+q(JSON.writeValueAsString(body))+"::jsonb)::text";}
 String scheduleCommand(String target,String action,Map<String,Object> body)throws Exception{try(var c=runtime()){return scalar(c,scheduleSql(target,action,body));}}
 String register(String duty)throws Exception{try(var c=runtime()){String result=scalar(c,"SELECT public.manage_transport_personnel("+q(cid)+","+q(actor)+","+sv()+",NULL,'REGISTER',"+q(id())+","+q(JSON.writeValueAsString(Map.of("code","P"+id().replace("-",""),"displayName","Fictional personnel","duties",List.of(duty),"reason","Fictional registration","confirmed",true)))+"::jsonb)::text");return JSON.readTree(result).get("personnelId").asText();}}
 String occurrence()throws Exception{try(var c=runtime()){return scalar(c,"SELECT public.inspect_transport_trip_occurrence("+q(cid)+","+q(actor)+","+sv()+","+q(route)+",'INBOUND',"+q(day.toString())+")::text");}}
 String fp()throws Exception{return JSON.readTree(occurrence()).get("fingerprint").asText();}
 Map<String,Object> createBody(int bus)throws Exception{return new LinkedHashMap<>(Map.of("busId",buses.get(bus),"expectedBusVersion",0,"routeId",route,"direction","INBOUND","serviceDate",day.toString(),"expectedSourceVersion",1,"sourceFingerprint",fp(),"reason","Fictional trip creation","confirmed",true));}
 Map<String,Object> createOn(int bus,LocalDate date)throws Exception{var b=createBody(bus);b.put("serviceDate",date.toString());try(var c=runtime()){String occ=scalar(c,"SELECT public.inspect_transport_trip_occurrence("+q(cid)+","+q(actor)+","+sv()+","+q(route)+",'INBOUND',"+q(date.toString())+")::text");b.put("sourceFingerprint",JSON.readTree(occ).get("fingerprint").asText());}return b;}
 Map<String,Object> startSaved(String trip,int version)throws Exception{var b=review(version);try(var c=fixture()){b.put("sourceFingerprint",scalar(c,"SELECT source_fingerprint FROM transport_trips WHERE id="+q(trip)));}return b;}
 String createOn(int bus,LocalDate date,boolean saved)throws Exception{return JSON.readTree(command(null,"CREATE",createOn(bus,date))).get("tripId").asText();}
 String special()throws Exception{try(var c=fixture()){String e=id();sql(c,"INSERT INTO transport_schedule_exceptions(id,college_id,route_id,direction,service_date,kind,schedule_id) VALUES("+q(e)+","+q(cid)+","+q(route)+",'INBOUND',"+q(day.toString())+",'SPECIAL',"+q(schedule)+")");sql(c,"INSERT INTO transport_schedule_exception_stop_times VALUES("+q(cid)+","+q(route)+","+q(e)+","+q(board)+",'08:05'),("+q(cid)+","+q(route)+","+q(e)+","+q(alight)+",'09:05')");return e;}}
 Map<String,Object> review(int version){return new LinkedHashMap<>(Map.of("expectedVersion",version,"reason","Fictional lifecycle decision","confirmed",true));}
 Map<String,Object> crewBody(int version,String d,String co){var b=review(version);b.put("driverId",d);b.put("expectedDriverVersion",0);b.put("conductorChoice",co==null?"NO_CONDUCTOR":"ASSIGNED");b.put("conductorId",co);b.put("expectedConductorVersion",co==null?null:0);b.put("noConductorReason",co==null?"No conductor allocated":null);return b;}
 Map<String,Object> startBody(int version)throws Exception{var b=review(version);b.put("sourceFingerprint",fp());return b;}
 String commandSql(String tid,String action,String key,Map<String,Object> body)throws Exception{return "SELECT public.manage_transport_trip("+q(cid)+","+q(actor)+","+sv()+","+q(tid)+","+q(action)+","+q(key)+","+q(JSON.writeValueAsString(body))+"::jsonb)::text";}
 String command(String tid,String action,Map<String,Object> body)throws Exception{try(var c=runtime()){return scalar(c,commandSql(tid,action,id(),body));}}
 String create(int bus)throws Exception{return JSON.readTree(command(null,"CREATE",createBody(bus))).get("tripId").asText();}
 void crew(String t,String d,String co)throws Exception{command(t,"CREW",crewBody(0,d,co));}
 static void seedUpgrade(Connection c,String u)throws Exception{
  // If a previous invocation populated this explicit disposable DB, keep its real data; do not reset it.
  if(!scalar(c,"SELECT count(*) FROM colleges").equals("0"))return;
  var f=new TripTestFixture(u,LocalDate.now(ZoneOffset.UTC),"UTC","08:00","09:00");String user=id(),profile=id();
  sql(c,"INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES("+q(user)+","+q(f.cid)+","+q(user+"@example.test")+",'ACTIVE','not-a-login-credential',clock_timestamp())");
  sql(c,"INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES("+q(profile)+","+q(f.cid)+","+q(user)+",'F1','Fictional student','APPROVED')");
  sql(c,"INSERT INTO user_roles VALUES("+q(f.cid)+","+q(user)+",'STUDENT')");
  sql(c,"INSERT INTO student_bus_assignments(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from) VALUES("+q(id())+","+q(f.cid)+","+q(profile)+","+q(f.buses.getFirst())+","+q(f.route)+","+q(f.board)+","+q(f.alight)+",'INBOUND',"+q(f.day.toString())+")");
  String e=id();sql(c,"INSERT INTO transport_schedule_exceptions(id,college_id,route_id,direction,service_date,kind,schedule_id) VALUES("+q(e)+","+q(f.cid)+","+q(f.route)+",'INBOUND',"+q(f.day.toString())+",'SPECIAL',"+q(f.schedule)+")");
  sql(c,"INSERT INTO transport_schedule_exception_stop_times VALUES("+q(f.cid)+","+q(f.route)+","+q(e)+","+q(f.board)+",'08:05'),("+q(f.cid)+","+q(f.route)+","+q(e)+","+q(f.alight)+",'09:05')");sql(c,"UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id="+q(e));
 }
 static String existingData(Connection c)throws Exception{
  var hashes=new ArrayList<String>();for(String table:List.of("colleges","staff_accounts","staff_role_grants","buses","routes","stops","route_stops","users","student_profiles","student_bus_assignments","transport_schedules","transport_schedule_days","transport_schedule_stop_times","transport_schedule_exceptions","transport_schedule_exception_stop_times","schedule_management_events","schedule_management_requests"))hashes.add(scalar(c,"SELECT md5(coalesce(string_agg(to_jsonb(t)::text,'|' ORDER BY to_jsonb(t)::text),'')) FROM "+table+" t"));return String.join("|",hashes);
 }
}
