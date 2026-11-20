package com.campusride.trips;

import com.campusride.staff.*;
import java.net.*;
import java.net.http.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.JsonNode;
import static org.assertj.core.api.Assertions.*;
import static com.campusride.trips.TripTestFixture.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
class TripOperationApiIntegrationTest {
 @Autowired @Qualifier("fixtureJdbc") JdbcTemplate fixture;
 @Autowired @Qualifier("runtimeJdbc") JdbcTemplate runtime;
 @Autowired PasswordEncoder passwords;
 @Autowired TripOperationService service;
 @Autowired StaffIdentityStore identities;
 @Autowired com.campusride.identity.LocalSessionRegistry sessions;
 @Autowired PlatformTransactionManager manager;
 @org.springframework.boot.test.web.server.LocalServerPort int port;
 @BeforeAll static void install()throws Exception{TripFoundationIntegrationTest.installClock();}
 @AfterAll static void restore()throws Exception{TripFoundationIntegrationTest.restoreClock();}
 @BeforeEach void clock()throws Exception{TripFoundationIntegrationTest.setClock(LocalDate.now(ZoneOffset.UTC)+"T08:00:00Z");}
 record Session(TripTestFixture f,HttpClient client,String csrf,String binding) {}
 static final java.util.concurrent.atomic.AtomicInteger clientAddress=new java.util.concurrent.atomic.AtomicInteger(2);
 // Independent loopback clients retain the real per-address authentication throttle.
 HttpClient client()throws Exception{return HttpClient.newBuilder().localAddress(InetAddress.getByName("127.0.1."+clientAddress.getAndIncrement())).cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();}
 HttpResponse<String> request(HttpClient c,String method,String path,Object body,String csrf,String key)throws Exception{
  return request(c,method,path,body,csrf,key,null);
 }
 HttpResponse<String> request(HttpClient c,String method,String path,Object body,String csrf,String key,String binding)throws Exception{
  var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(20));
  if(csrf!=null)b.header("X-CSRF-TOKEN",csrf);if(key!=null)b.header("Idempotency-Key",key);
  if(binding!=null)b.header(TripOperationService.EXPECTED_SESSION_HEADER,binding);
  if(body!=null)b.header("Content-Type","application/json");
  return c.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
 }
 String csrf(HttpClient c)throws Exception{return JSON.readTree(request(c,"GET","/api/v1/auth/csrf",null,null,null).body()).get("token").asText();}
 Session session()throws Exception{return session(new TripTestFixture());}
 Session session(TripTestFixture f)throws Exception{
  String secret=UUID.randomUUID()+UUID.randomUUID().toString();
  fixture.update("UPDATE staff_accounts SET password_hash=? WHERE id=?",passwords.encode(secret),UUID.fromString(f.actor));
  return login(f,client(),f.actor,secret);
 }
 Session login(TripTestFixture f,HttpClient c,String actor,String secret)throws Exception{
  var reply=request(c,"POST","/api/v1/staff/auth/login",Map.of("email",actor+"@example.test","password",secret),csrf(c),null);
  assertThat(reply.statusCode()).isEqualTo(200);
  return new Session(f,c,csrf(c),JSON.readTree(reply.body()).get("sessionBinding").asText());
 }
 StaffPrincipal principal(TripTestFixture f)throws Exception{return new StaffPrincipal(UUID.fromString(f.actor),Long.parseLong(f.sv()));}
 HttpResponse<String> get(Session s,String path)throws Exception{return request(s.client,"GET","/api/v1/staff/"+path,null,null,null);}
 HttpResponse<String> post(Session s,String path,Object body)throws Exception{return post(s,path,body,id());}
 HttpResponse<String> post(Session s,String path,Object body,String key)throws Exception{return request(s.client,"POST","/api/v1/staff/"+path,body,s.csrf,key,path.equals("trips/preview")?null:s.binding);}
 JsonNode success(HttpResponse<String> r,int status){assertThat(r.statusCode()).as("safe API response %s",r.body()).isEqualTo(status);assertThat(r.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return JSON.readTree(r.body());}
 void code(HttpResponse<String> r,int status,String code){assertThat(r.statusCode()).isEqualTo(status);assertThat(JSON.readTree(r.body()).get("code").asText()).isEqualTo(code);assertThat(r.headers().firstValue("Cache-Control").orElse("")).contains("no-store");}
 String create(Session s,int bus)throws Exception{return success(post(s,"trips",s.f.createBody(bus)),201).get("tripId").asText();}
 void crew(Session s,String t,String co)throws Exception{success(post(s,"trips/"+t+"/crew",s.f.crewBody(0,s.f.driver,co)),200);}
 void start(Session s,String t)throws Exception{success(post(s,"trips/"+t+"/start",s.f.startBody(1)),200);}
 String state(Session s,String t)throws Exception{return success(get(s,"trips/"+t),200).get("state").asText();}
 @Test void everyMutationRequiresItsReviewedSession()throws Exception{
  var s=session();String trip=create(s,0);
  var paths=List.of("personnel","personnel/"+s.f.driver+"/update","trips","trips/"+trip+"/crew",
   "trips/"+trip+"/start","trips/"+trip+"/cancellation","trips/"+trip+"/completion","trips/"+trip+"/abortion");
  for(String path:paths){
   for(String invalid:Arrays.asList(null,"invalid",id())){
    var result=request(s.client,"POST","/api/v1/staff/"+path,Map.of(),s.csrf,id(),invalid);
    code(result,409,"SESSION_CONTEXT_CHANGED");
    assertThat(result.body()).isEqualTo("{\"code\":\"SESSION_CONTEXT_CHANGED\"}");
   }
  }
  assertThat(state(s,trip)).isEqualTo("PLANNED");
  assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trip_requests WHERE college_id=?",Long.class,UUID.fromString(s.f.cid))).isEqualTo(1);
  assertThat(fixture.queryForObject("SELECT count(*) FROM transport_personnel_requests WHERE college_id=?",Long.class,UUID.fromString(s.f.cid))).isEqualTo(2);
 }
 @Test void aReviewedBindingBelongsToExactlyOneAuthenticatedSession()throws Exception{
  var original=session();var otherCollege=session();
  String key=id();
  var body=Map.of("code","SESSION-REVIEW","displayName","Fictional crew","duties",List.of("DRIVER"),"reason","Verified fictional review","confirmed",true);
  var registered=success(post(original,"personnel",body,key),201);
  assertThat(success(post(original,"personnel",body,key),200).get("eventId")).isEqualTo(registered.get("eventId"));
  String secret=id()+id(),colleague=id();
  fixture.update("UPDATE staff_accounts SET password_hash=? WHERE id=?",passwords.encode(secret),UUID.fromString(original.f.actor));
  fixture.update("""
   INSERT INTO staff_accounts(id,college_id,email,display_name,password_hash,status,email_verified_at)
   SELECT ?,college_id,?,display_name,password_hash,'ACTIVE',now() FROM staff_accounts WHERE id=?
   """,UUID.fromString(colleague),colleague+"@example.test",UUID.fromString(original.f.actor));
  fixture.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'TRANSPORT_ADMIN')",
   UUID.randomUUID(),UUID.fromString(original.f.cid),UUID.fromString(colleague));
  var fresh=login(original.f,client(),original.f.actor,secret);
  var sameName=login(original.f,client(),colleague,secret);
  for(var current:List.of(fresh,sameName,otherCollege)){
   code(request(current.client,"POST","/api/v1/staff/personnel",body,current.csrf,key,original.binding),409,"SESSION_CONTEXT_CHANGED");
  }
  assertThat(request(fresh.client,"POST","/api/v1/staff/personnel",body,null,key,fresh.binding).statusCode()).isEqualTo(403);
  var anonymous=client();
  assertThat(request(anonymous,"POST","/api/v1/staff/personnel",body,csrf(anonymous),key,original.binding).statusCode()).isEqualTo(401);
  assertThat(fixture.queryForObject("SELECT count(*) FROM transport_personnel WHERE code='SESSION-REVIEW' AND college_id IN (?,?)",
   Long.class,UUID.fromString(original.f.cid),UUID.fromString(otherCollege.f.cid))).isEqualTo(1);
  assertThat(fixture.queryForObject("SELECT count(*) FROM transport_personnel_requests WHERE request_key=?",Long.class,UUID.fromString(key))).isEqualTo(1);
 }
 @Test void personnelRegistrationCanonicalDutiesUpdateHistoryAndOpaquePagination()throws Exception{
  var s=session();String key=id();var body=new LinkedHashMap<String,Object>(Map.of("code","DEMO-CREW","displayName","Fictional crew","duties",List.of("DRIVER","CONDUCTOR"),"reason","Reviewed fictional person","confirmed",true));
  var receipt=success(post(s,"personnel",body,key),201);String p=receipt.get("personnelId").asText();assertThat(success(post(s,"personnel",body,key),200).get("replay").asBoolean()).isTrue();
  assertThat(success(get(s,"personnel/"+p),200).get("duties").toString()).isEqualTo("[\"CONDUCTOR\",\"DRIVER\"]");
  var update=new LinkedHashMap<>(Map.of("expectedVersion",0,"displayName","Corrected fictional crew","duties",List.of("DRIVER"),"status","INACTIVE","reason","Reviewed duty correction","confirmed",true));
  success(post(s,"personnel/"+p+"/update",update),200);code(post(s,"personnel/"+p+"/update",update),409,"STALE_MANAGEMENT_VERSION");
  var events=success(get(s,"personnel/"+p+"/events?limit=1"),200);assertThat(events.get("items").size()).isEqualTo(1);assertThat(events.get("items").get(0).get("action").asText()).isEqualTo("UPDATE");
  assertThat(success(get(s,"personnel/"+p+"/events?limit=1&cursor="+events.get("nextCursor").asText()),200).get("items").get(0).get("action").asText()).isEqualTo("REGISTER");
  var page=success(get(s,"personnel?limit=1"),200);assertThat(success(get(s,"personnel?limit=1&cursor="+page.get("nextCursor").asText()),200).get("items").get(0).get("id")).isNotEqualTo(page.get("items").get(0).get("id"));
 }
 @Test void previewIsAuthoritativeNonPersistingAndChoicesAreBounded()throws Exception{
  var s=session();var preview=success(post(s,"trips/preview",Map.of("routeId",s.f.route,"direction","INBOUND","serviceDate",s.f.day.toString())),200);
  assertThat(preview.get("reservesResources").asBoolean()).isFalse();assertThat(preview.get("fingerprint").asText()).isEqualTo(s.f.fp());
  assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trip_resource_reservations WHERE college_id=?",Long.class,UUID.fromString(s.f.cid))).isZero();
  assertThat(success(get(s,"trips/choices?kind=buses&limit=1"),200).get("items").size()).isEqualTo(1);
  assertThat(success(get(s,"trips/choices?kind=routes"),200).get("items").get(0).get("direction").asText()).isEqualTo("INBOUND");
  code(get(s,"trips/choices?kind=buses&limit=101"),400,"INVALID_LIMIT");code(get(s,"trips?cursor=bad"),400,"INVALID_CURSOR");
 }
 @Test void lifecycleUsesImmutableSnapshotsAndRecordedCompletion()throws Exception{
  var s=session();String t=create(s,0);crew(s,t,s.f.conductor);start(s,t);
  var detail=success(get(s,"trips/"+t),200);assertThat(detail.get("stops").size()).isEqualTo(2);assertThat(detail.get("sourceSnapshot").get("publicationEventId").isTextual()).isTrue();assertThat(detail.get("startedAt").isNull()).isFalse();
  TripFoundationIntegrationTest.setClock(s.f.day+"T09:01:00Z");success(post(s,"trips/"+t+"/completion",s.f.review(2)),200);assertThat(state(s,t)).isEqualTo("COMPLETED");
  code(post(s,"trips/"+t+"/abortion",s.f.review(3)),409,"INVALID_TRANSITION");code(post(s,"trips/"+t+"/crew",s.f.crewBody(3,s.f.driver,null)),409,"INVALID_TRANSITION");
  assertThat(success(get(s,"trips/"+t+"/events"),200).get("items").size()).isEqualTo(4);
 }
 @Test void explicitNoConductorCancellationAndAbortion()throws Exception{
  var s=session();String cancelled=create(s,0);success(post(s,"trips/"+cancelled+"/cancellation",s.f.review(0)),200);assertThat(state(s,cancelled)).isEqualTo("CANCELLED");
  String active=create(s,0);crew(s,active,null);assertThat(success(get(s,"trips/"+active),200).get("conductorChoice").asText()).isEqualTo("NO_CONDUCTOR");start(s,active);
  TripFoundationIntegrationTest.setClock(s.f.day.plusDays(1)+"T01:00:00Z");fixture.update("UPDATE buses SET status='MAINTENANCE' WHERE id=?",UUID.fromString(s.f.buses.get(0)));
  success(post(s,"trips/"+active+"/abortion",s.f.review(2)),200);assertThat(state(s,active)).isEqualTo("ABORTED");
 }
 @Test void missingAndInactiveCrewRejectedWithoutImplicitAbsence()throws Exception{
  var s=session();String t=create(s,0);code(post(s,"trips/"+t+"/start",s.f.startBody(0)),409,"RESOURCE_UNAVAILABLE");
  var b=s.f.crewBody(0,s.f.driver,null);b.remove("conductorChoice");code(post(s,"trips/"+t+"/crew",b),400,"INVALID_REVIEW_REQUEST");
  var update=Map.<String,Object>of("expectedVersion",0,"displayName","Fictional inactive driver","duties",List.of("DRIVER"),"status","INACTIVE","reason","Reviewed inactive identity","confirmed",true);
  success(post(s,"personnel/"+s.f.driver+"/update",update),200);
  var inactive=s.f.crewBody(0,s.f.driver,null);inactive.put("expectedDriverVersion",1);code(post(s,"trips/"+t+"/crew",inactive),409,"RESOURCE_UNAVAILABLE");
 }
 @Test void revokedSessionsCannotReadOrReplayAndStudentsRemainForbidden()throws Exception{
  var s=session();String key=id();var body=s.f.createBody(0);success(post(s,"trips",body,key),201);
  fixture.update("UPDATE staff_role_grants SET revoked_at=clock_timestamp() WHERE id=?",UUID.fromString(s.f.grant));
  assertThat(post(s,"trips",body,key).statusCode()).isEqualTo(401);assertThat(get(s,"trips").statusCode()).isEqualTo(401);
  var student=client();String user=id(),secret=id()+id();fixture.update("INSERT INTO users(id,college_id,email,password_hash,status,email_verified_at) VALUES(?,?,?,?,'ACTIVE',clock_timestamp())",UUID.fromString(user),UUID.fromString(s.f.cid),user+"@example.test",passwords.encode(secret));fixture.update("INSERT INTO user_roles VALUES(?,?,'STUDENT')",UUID.fromString(s.f.cid),UUID.fromString(user));
  fixture.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),UUID.fromString(s.f.cid),UUID.fromString(user),user,"Fictional student");
  assertThat(request(student,"POST","/api/v1/auth/login",Map.of("email",user+"@example.test","password",secret),csrf(student),null).statusCode()).isEqualTo(200);
  assertThat(request(student,"GET","/api/v1/staff/trips",null,null,null).statusCode()).isEqualTo(403);
  assertThat(request(student,"POST","/api/v1/staff/trips",body,csrf(student),key,s.binding).statusCode()).isEqualTo(403);
 }
 @Test void csrfUnknownFieldsInputVersionsAndTenantMissingRecords()throws Exception{
  var s=session();var g=session();String t=create(s,0);
  assertThat(request(client(),"GET","/api/v1/staff/trips",null,null,null).statusCode()).isEqualTo(401);
  assertThat(request(s.client,"POST","/api/v1/staff/trips",s.f.createBody(1),null,id()).statusCode()).isEqualTo(403);
  code(get(g,"trips/"+t),404,"NOT_FOUND");code(get(g,"trips/"+t+"/events"),404,"NOT_FOUND");code(post(g,"trips/"+t+"/cancellation",g.f.review(0)),404,"NOT_FOUND");
  var b=s.f.createBody(1);b.put("collegeId",g.f.cid);code(post(s,"trips",b),400,"INVALID_REVIEW_REQUEST");b.remove("collegeId");b.put("expectedBusVersion",0.0);code(post(s,"trips",b),400,"INVALID_REVIEW_REQUEST");
  code(post(s,"trips",s.f.createBody(1),"bad"),400,"INVALID_REVIEW_REQUEST");code(get(s,"personnel?limit=0"),400,"INVALID_LIMIT");
 }
 @Test void changedPayloadAndUncertainResponseReplayKeepOneResult()throws Exception{
  var s=session();String k=id();var b=s.f.createBody(0);var first=success(post(s,"trips",b,k),201);var replay=success(post(s,"trips",b,k),200);
  assertThat(replay.get("tripId")).isEqualTo(first.get("tripId"));assertThat(replay.get("eventId")).isEqualTo(first.get("eventId"));b.put("reason","Changed reviewed request");code(post(s,"trips",b,k),409,"IDEMPOTENCY_KEY_REUSED");
  assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trip_events WHERE college_id=?",Long.class,UUID.fromString(s.f.cid))).isEqualTo(1);
 }
 @Test void simultaneousDuplicateHttpRequestsUseIndependentConnections()throws Exception{
  var s=session();var second=client(); // Independent authenticated sessions for one fictional actor.
  String secret=id()+id();fixture.update("UPDATE staff_accounts SET password_hash=? WHERE id=?",passwords.encode(secret),UUID.fromString(s.f.actor));
  var one=login(s.f,client(),s.f.actor,secret);
  var two=login(s.f,second,s.f.actor,secret);
  String key=id();var body=s.f.createBody(0);
  try(var pool=Executors.newFixedThreadPool(2)){var a=pool.submit(()->post(one,"trips",body,key));var b=pool.submit(()->post(two,"trips",body,key));var x=a.get();var y=b.get();assertThat(List.of(x.statusCode(),y.statusCode())).containsExactlyInAnyOrder(200,201);assertThat(JSON.readTree(x.body()).get("eventId")).isEqualTo(JSON.readTree(y.body()).get("eventId"));}
 }
 @Test void sourceChangesAndSpecialProvenanceRemainDatabaseOwned()throws Exception{
  var s=session();String t=create(s,0);crew(s,t,null);String special=s.f.special();fixture.update("UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id=?",UUID.fromString(special));
  code(post(s,"trips/"+t+"/start",s.f.startSaved(t,1)),409,"SOURCE_CHANGED");success(post(s,"trips/"+t+"/cancellation",s.f.review(1)),200);
  String replacement=create(s,0);var source=success(get(s,"trips/"+replacement),200).get("sourceSnapshot");assertThat(source.get("material").get("resolution").asText()).isEqualTo("SPECIAL");assertThat(source.get("exception").get("id").asText()).isEqualTo(special);
 }
 @Test void previewRejectsGapsAndOverlapsAndChecksKolkataPrecisionAndNullStops()throws Exception{
  var kolkata=new TripTestFixture(TripFlywayVerificationTest.url(),LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1),"Asia/Kolkata","00:00:01.123456","00:30:01.654321",true);var s=session(kolkata);
  var p=success(post(s,"trips/preview",Map.of("routeId",s.f.route,"direction","INBOUND","serviceDate",s.f.day.toString())),200);assertThat(p.get("material").get("stops").get(1).get("instant").isNull()).isTrue();assertThat(p.get("material").get("stops").get(0).get("time").asText()).endsWith("123456");
  for(String date:List.of("2027-03-14","2027-11-07")){var f=new TripTestFixture(TripFlywayVerificationTest.url(),LocalDate.parse(date),"America/New_York",date.contains("03-14")?"02:10":"01:10",date.contains("03-14")?"03:10":"02:10");var dst=session(f);code(post(dst,"trips/preview",Map.of("routeId",f.route,"direction","INBOUND","serviceDate",date)),409,"LOCAL_TIME_NOT_UNIQUE");}
 }
 @Test void timezoneMismatchRollsBackInsteadOfNormalizing(){
  var occurrence=JSON.readTree("{\"material\":{\"timezone\":\"America/New_York\",\"serviceDate\":\"2027-03-14\",\"stops\":[{\"time\":\"02:10:00\",\"instant\":\"2027-03-14T07:10:00Z\"}]}}");
  assertThatThrownBy(()->TripTimezoneAgreement.verify(occurrence)).hasMessage("TIMEZONE_RULES_MISMATCH");
 }
 @Test void everyDocumentedSqlStateHasSafeDistinctMapping(){
  var codes=new HashSet<String>();for(int n=1;n<=13;n++){String state="P23%02d".formatted(n);var mapped=TripOperationService.database(new RuntimeException(new SQLException("private database detail",state)));assertThat(mapped.code).doesNotContain("private");codes.add(mapped.code);}assertThat(codes).hasSize(13);
 }
 static class TracingJdbc extends JdbcTemplate {
  final List<String> xids=new CopyOnWriteArrayList<>(),states=new CopyOnWriteArrayList<>();
  final List<Integer> pids=new CopyOnWriteArrayList<>();
  Runnable before=()->{},after=()->{};
  TracingJdbc(JdbcTemplate source){super(Objects.requireNonNull(source.getDataSource()));}
  @Override public <T>T queryForObject(String query,Class<T> type,Object... args){
   if(!query.startsWith("SELECT public.manage_transport_trip("))return super.queryForObject(query,type,args);
   xids.add(super.queryForObject("SELECT pg_current_xact_id()::text",String.class));pids.add(super.queryForObject("SELECT pg_backend_pid()",Integer.class));
   assertThat(super.queryForObject("SHOW transaction_isolation",String.class)).isEqualTo("read committed");
   assertThat(super.queryForObject("SHOW lock_timeout",String.class)).isEqualTo("2s");assertThat(super.queryForObject("SHOW statement_timeout",String.class)).isEqualTo("6s");assertThat(super.queryForObject("SHOW transaction_timeout",String.class)).isEqualTo("8s");
   before.run();try{T result=super.queryForObject(query,type,args);after.run();return result;}catch(org.springframework.dao.DataAccessException e){states.add(TripOperationService.sqlState(e));throw e;}
  }
 }
 static void await(CountDownLatch latch){try{if(!latch.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Fixture gate timed out");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
 TripOperationService traced(TracingJdbc jdbc){return new TripOperationService(jdbc,identities,manager,sessions);}
 String outcome(Callable<?> operation){try{operation.call();return "OK";}catch(TripOperationService.Problem p){return p.code;}catch(Exception e){throw new RuntimeException(e);}}
 void blocked(int blocker,int waiter)throws Exception{TripFoundationIntegrationTest.waitFor(blocker,waiter);}
 void race(TripTestFixture f,String target,Map<String,Object> body,String otherSql,boolean otherFirst,String expected,String label)throws Exception{
  var principal=principal(f);var jdbc=new TracingJdbc(runtime);var entry=new CountDownLatch(1);var release=new CountDownLatch(1);String key=id();
  jdbc.before=()->{if(otherFirst)entry.countDown();};if(!otherFirst)jdbc.after=()->{entry.countDown();await(release);};
  try(var other=otherSql.startsWith("SELECT public.manage_planned_schedule")?f.runtime():f.fixture();var pool=Executors.newFixedThreadPool(2)){
   other.setAutoCommit(false);int otherPid=Integer.parseInt(scalar(other,"SELECT pg_backend_pid()"));
   if(otherFirst)sql(other,otherSql);
   var command=pool.submit(()->outcome(()->traced(jdbc).change(principal,false,UUID.fromString(target),"START",UUID.fromString(key),body)));
   if(otherFirst){await(entry);blocked(otherPid,jdbc.pids.getFirst());other.commit();assertThat(command.get(15,TimeUnit.SECONDS)).isEqualTo(expected);}
   else{
    // The post-command gate is reached only after the SQL function holds its real locks.
    for(int i=0;i<500&&jdbc.pids.isEmpty();i++)Thread.sleep(5);
    // Wait until the service has executed the command before starting the competing change.
    while(entry.getCount()!=0)Thread.sleep(5);
    var change=pool.submit(()->{try{sql(other,otherSql);other.commit();return "OK";}catch(SQLException e){other.rollback();return e.getSQLState();}});
    blocked(jdbc.pids.getFirst(),otherPid);release.countDown();assertThat(command.get(15,TimeUnit.SECONDS)).isEqualTo("OK");assertThat(change.get(15,TimeUnit.SECONDS)).isEqualTo("OK");
   }
   System.out.println("TRIP_API_RACE "+label+" otherFirst="+otherFirst+" servicePid="+jdbc.pids.getFirst()+" fixturePid="+otherPid+" outcome="+(otherFirst?expected:"OK"));
  }finally{release.countDown();}
 }
 @Test void productionServiceRechecksResourceAndAuthorityRacesInBothOrders()throws Exception{
  for(String kind:List.of("bus","route","stop","staff","grant","college"))for(boolean first:new boolean[]{true,false}){
   var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);var body=f.startBody(1);
   String change=switch(kind){case "bus"->"UPDATE buses SET status='MAINTENANCE' WHERE id="+q(f.buses.getFirst());case "route"->"UPDATE routes SET status='INACTIVE' WHERE id="+q(f.route);case "stop"->"UPDATE stops SET status='INACTIVE' WHERE id="+q(f.first);case "staff"->"UPDATE staff_accounts SET status='SUSPENDED' WHERE id="+q(f.actor);case "grant"->"UPDATE staff_role_grants SET revoked_at=clock_timestamp() WHERE id="+q(f.grant);default->"UPDATE colleges SET status='SUSPENDED' WHERE id="+q(f.cid);};
   race(f,t,body,change,first,List.of("staff","grant","college").contains(kind)?"UNAUTHENTICATED":"RESOURCE_UNAVAILABLE",kind);
   assertThat(fixture.queryForObject("SELECT state FROM transport_trips WHERE id=?",String.class,UUID.fromString(t))).isEqualTo(first?"PLANNED":"ACTIVE");
  }
 }
 @Test void productionSourceClosureAndSupersessionRacesPreserveProvenance()throws Exception{
  for(String kind:List.of("CLOSE","SUPERSEDE"))for(boolean first:new boolean[]{true,false}){
   var f=new TripTestFixture();var day=f.day.plusDays(1);String t=f.createOn(0,day,true);f.crew(t,f.driver,null);String change;
   if(kind.equals("CLOSE"))change=f.scheduleSql(f.schedule,"CLOSE",Map.of("expectedVersion",1,"lastEffectiveDate",f.day.toString(),"reason","Fictional closure","confirmed",true));
   else{String next=JSON.readTree(f.scheduleCommand(null,"CREATE",Map.of("routeId",f.route,"direction","INBOUND","effectiveFrom",day.toString(),"effectiveThrough",f.day.plusDays(5).toString(),"weekdays",List.of(1,2,3,4,5,6,7),"stopTimes",List.of(Map.of("routeStopId",f.board,"plannedTime","08:00"),Map.of("routeStopId",f.alight,"plannedTime","09:00"))))).get("scheduleId").asText();
    change=f.scheduleSql(f.schedule,"SUPERSEDE",Map.of("expectedVersion",1,"successorDraftId",next,"expectedSuccessorVersion",0,"reason","Fictional supersession","confirmed",true));}
   TripFoundationIntegrationTest.setClock(day+"T08:00:00Z");race(f,t,f.startSaved(t,1),change,first,kind.equals("CLOSE")?"SOURCE_NOT_ELIGIBLE":"SOURCE_CHANGED",kind);
   assertThat(fixture.queryForObject("SELECT source_schedule_id::text FROM transport_trips WHERE id=?",String.class,UUID.fromString(t))).isEqualTo(f.schedule);
  }
 }
 @Test void productionWholeTransactionRetriesGenuineV17Deadlock()throws Exception{
  var f=new TripTestFixture();var jdbc=new TracingJdbc(runtime);var entered=new CountDownLatch(1);var proceed=new CountDownLatch(1);var body=f.createBody(0);var principal=principal(f);String key=id(),stop=id();
  fixture.update("INSERT INTO stops(id,college_id,code,name,status) VALUES(?,?,'S3','Fictional third stop','ACTIVE')",UUID.fromString(stop),UUID.fromString(f.cid));
  jdbc.before=()->{if(jdbc.xids.size()==1){jdbc.queryForList("SELECT id FROM routes WHERE id=? FOR UPDATE",UUID.fromString(f.route));entered.countDown();await(proceed);}};
  try(var other=f.fixture();var pool=Executors.newFixedThreadPool(2)){
   other.setAutoCommit(false);sql(other,"SET LOCAL deadlock_timeout='10s'");int otherPid=Integer.parseInt(scalar(other,"SELECT pg_backend_pid()"));
   var command=pool.submit(()->traced(jdbc).change(principal,false,null,"CREATE",UUID.fromString(key),body));await(entered);
   var change=pool.submit(()->{try{sql(other,"INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES("+q(id())+","+q(f.cid)+","+q(f.route)+","+q(stop)+",3)");other.commit();return "OK";}catch(SQLException e){other.rollback();return e.getSQLState();}});
   blocked(jdbc.pids.getFirst(),otherPid);proceed.countDown();var result=command.get(15,TimeUnit.SECONDS);assertThat(change.get(15,TimeUnit.SECONDS)).isEqualTo("23514");
   assertThat(jdbc.states).containsExactly("40P01");assertThat(jdbc.xids).hasSize(2).doesNotHaveDuplicates();assertThat(result.get("replay")).isEqualTo(false);
   assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trip_requests WHERE college_id=? AND request_key=?",Long.class,UUID.fromString(f.cid),UUID.fromString(key))).isEqualTo(1);
   assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trip_events WHERE college_id=?",Long.class,UUID.fromString(f.cid))).isEqualTo(1);
   System.out.println("TRIP_API_REAL_DEADLOCK SQLSTATE=40P01 servicePids="+jdbc.pids+" fixturePid="+otherPid+" transactionIds="+jdbc.xids+" committedEvents=1");
  }finally{proceed.countDown();}
 }
 @Test void productionSerializationRetryExhaustionAndAuditRollbackLeaveNoPartialWrites()throws Exception{
  for(boolean exhaust:new boolean[]{false,true}){
   var f=new TripTestFixture();var body=f.createBody(0);var principal=principal(f);var jdbc=new TracingJdbc(runtime);
   fixture.execute("CREATE SEQUENCE trip_test.api_attempt; GRANT USAGE ON SEQUENCE trip_test.api_attempt TO campusride_trip_writer");
   fixture.execute("CREATE FUNCTION trip_test.api_fault() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN IF nextval('trip_test.api_attempt')<"+(exhaust?"4":"3")+" THEN RAISE EXCEPTION 'Fictional serialization fixture' USING ERRCODE='40001';END IF;RETURN NEW;END$$; CREATE TRIGGER trip_api_fault BEFORE INSERT ON transport_trip_requests FOR EACH ROW EXECUTE FUNCTION trip_test.api_fault()");
   try{String outcome=outcome(()->traced(jdbc).change(principal,false,null,"CREATE",UUID.randomUUID(),body));assertThat(outcome).isEqualTo(exhaust?"RETRYABLE_CONFLICT":"OK");assertThat(jdbc.xids).hasSize(3).doesNotHaveDuplicates();assertThat(jdbc.states).hasSize(exhaust?3:2);assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trips WHERE college_id=?",Long.class,UUID.fromString(f.cid))).isEqualTo(exhaust?0:1);assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trip_events WHERE college_id=?",Long.class,UUID.fromString(f.cid))).isEqualTo(exhaust?0:1);}
   finally{fixture.execute("DROP TRIGGER trip_api_fault ON transport_trip_requests; DROP FUNCTION trip_test.api_fault(); DROP SEQUENCE trip_test.api_attempt");}
  }
  var s=session();String t=create(s,0);crew(s,t,null);
  fixture.execute("CREATE TRIGGER trip_api_audit_fault BEFORE INSERT ON transport_trip_events FOR EACH ROW EXECUTE FUNCTION lifecycle_append_only()");
  try{code(post(s,"trips/"+t+"/start",s.f.startBody(1)),409,"REVIEW_CONFLICT");assertThat(state(s,t)).isEqualTo("PLANNED");assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trip_resource_reservations WHERE trip_id=? AND active",Long.class,UUID.fromString(t))).isZero();}
  finally{fixture.execute("DROP TRIGGER trip_api_audit_fault ON transport_trip_events");}
 }
 @Test void httpOverlapActiveOverrunAndTurnaroundRemainEnforcedAcrossMidnight()throws Exception{
  var s=session();String first=create(s,0);crew(s,first,null);start(s,first);
  code(post(s,"trips",s.f.createBody(0)),409,"RESOURCE_CONFLICT");
  String next=success(post(s,"trips",s.f.createOn(0,s.f.day.plusDays(1))),201).get("tripId").asText();crew(s,next,null);
  TripFoundationIntegrationTest.setClock(s.f.day.plusDays(1)+"T08:00:00Z");
  code(post(s,"trips/"+next+"/start",s.f.startSaved(next,1)),409,"RESOURCE_CONFLICT");
  success(post(s,"trips/"+first+"/completion",s.f.review(2)),200);
  code(post(s,"trips/"+next+"/start",s.f.startSaved(next,1)),409,"RESOURCE_TURNAROUND");
  TripFoundationIntegrationTest.setClock(s.f.day.plusDays(1)+"T08:10:00Z");success(post(s,"trips/"+next+"/start",s.f.startSaved(next,1)),200);
  assertThat(success(get(s,"trips/"+first),200).get("serviceDate").asText()).isEqualTo(s.f.day.toString());
 }
 @Test void inactiveConductorAndCrossCollegeCrewAreRejected()throws Exception{
  var s=session();var other=new TripTestFixture();String t=create(s,0);
  var update=Map.<String,Object>of("expectedVersion",0,"displayName","Fictional inactive conductor","duties",List.of("CONDUCTOR"),"status","INACTIVE","reason","Reviewed inactive conductor","confirmed",true);
  success(post(s,"personnel/"+s.f.conductor+"/update",update),200);var crew=s.f.crewBody(0,s.f.driver,s.f.conductor);crew.put("expectedConductorVersion",1);code(post(s,"trips/"+t+"/crew",crew),409,"RESOURCE_UNAVAILABLE");
  code(post(s,"trips/"+t+"/crew",s.f.crewBody(0,other.driver,null)),404,"NOT_FOUND");
  var body=s.f.createBody(1);body.put("busId",other.buses.getFirst());code(post(s,"trips",body),404,"NOT_FOUND");
 }
 @Test void sessionInvalidationDuringBlockedHttpRequestRollsBackAndLogoutClearsAccess()throws Exception{
  var s=session();String t=create(s,0);crew(s,t,null);var start=s.f.startBody(1);
  try(var gate=s.f.fixture();var pool=Executors.newSingleThreadExecutor()){
   gate.setAutoCommit(false);sql(gate,"SELECT id FROM colleges WHERE id="+q(s.f.cid)+" FOR NO KEY UPDATE");int blocker=Integer.parseInt(scalar(gate,"SELECT pg_backend_pid()"));
   var response=pool.submit(()->post(s,"trips/"+t+"/start",start));boolean waited=false;
   for(int i=0;i<200;i++){if(fixture.queryForObject("SELECT EXISTS(SELECT FROM pg_stat_activity WHERE usename='campusride_runtime' AND ?=ANY(pg_blocking_pids(pid)))",Boolean.class,blocker)){waited=true;break;}Thread.sleep(5);}
   assertThat(waited).isTrue();sessions.invalidateUser(UUID.fromString(s.f.actor));gate.commit();code(response.get(15,TimeUnit.SECONDS),401,"UNAUTHENTICATED");
  }
  assertThat(fixture.queryForObject("SELECT state FROM transport_trips WHERE id=?",String.class,UUID.fromString(t))).isEqualTo("PLANNED");
  assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trip_events WHERE trip_id=?",Long.class,UUID.fromString(t))).isEqualTo(2);
  assertThat(get(s,"trips").statusCode()).isEqualTo(401);
  var fresh=session();assertThat(request(fresh.client,"POST","/api/v1/auth/logout",null,fresh.csrf,null).statusCode()).isEqualTo(204);assertThat(get(fresh,"trips").statusCode()).isEqualTo(401);
 }
 @Test void timezoneDisagreementAfterSqlWriterRollsBackProjectionAuditAndRequest()throws Exception{
  var f=new TripTestFixture();var body=f.createBody(0);var principal=principal(f);
  var mismatch=new JdbcTemplate(Objects.requireNonNull(runtime.getDataSource())){
   @Override public <T>T queryForObject(String query,Class<T> type,Object... args){T value=super.queryForObject(query,type,args);if(query.startsWith("SELECT validation_snapshot"))return type.cast(((String)value).replace("\"UTC\"","\"Asia/Kolkata\""));return value;}
  };
  assertThatThrownBy(()->new TripOperationService(mismatch,identities,manager,sessions).change(principal,false,null,"CREATE",UUID.randomUUID(),body)).hasMessage("TIMEZONE_RULES_MISMATCH");
  for(String table:List.of("transport_trips","transport_trip_stops","transport_trip_events","transport_trip_requests","transport_trip_resource_reservations"))assertThat(fixture.queryForObject("SELECT count(*) FROM "+table+" WHERE college_id=?",Long.class,UUID.fromString(f.cid))).as(table).isZero();
 }
 @Test void normalDstDateAndMidnightStartBoundaryUseDatabaseDecisionTime()throws Exception{
  var f=new TripTestFixture(TripFlywayVerificationTest.url(),LocalDate.parse("2027-06-01"),"America/New_York","00:01:00.123456","00:31:00.654321",true);var s=session(f);
  var preview=success(post(s,"trips/preview",Map.of("routeId",f.route,"direction","INBOUND","serviceDate",f.day.toString())),200);
  assertThat(preview.get("material").get("stops").get(0).get("instant").asText()).isEqualTo("2027-06-01T04:01:00.123456Z");
  TripFoundationIntegrationTest.setClock("2027-06-01T04:00:00Z");String t=create(s,0);crew(s,t,null);
  TripFoundationIntegrationTest.setClock("2027-06-02T04:00:00Z");code(post(s,"trips/"+t+"/start",f.startSaved(t,1)),409,"SERVICE_DATE_OR_START_WINDOW");
 }
 @Test void actualHttpSessionExpiryDuringLockWaitPreventsCommit()throws Exception{
  var s=session();String t=create(s,0);crew(s,t,null);var body=s.f.startBody(1);
  jakarta.servlet.http.HttpSession serverSession=null;
  synchronized(sessions){
   var entries=(Map<?,?>)org.springframework.test.util.ReflectionTestUtils.getField(sessions,"sessions");
   for(var entry:Objects.requireNonNull(entries).entrySet())if(UUID.fromString(s.f.actor).equals(org.springframework.test.util.ReflectionTestUtils.getField(entry.getValue(),"user")))serverSession=(jakarta.servlet.http.HttpSession)entry.getKey();
  }
  assertThat(serverSession).isNotNull();serverSession.setMaxInactiveInterval(1);
  try(var gate=s.f.fixture();var pool=Executors.newSingleThreadExecutor()){
   gate.setAutoCommit(false);sql(gate,"SELECT id FROM colleges WHERE id="+q(s.f.cid)+" FOR NO KEY UPDATE");int blocker=Integer.parseInt(scalar(gate,"SELECT pg_backend_pid()"));
   var response=pool.submit(()->post(s,"trips/"+t+"/start",body));boolean waited=false;
   for(int i=0;i<100;i++){if(fixture.queryForObject("SELECT EXISTS(SELECT FROM pg_stat_activity WHERE usename='campusride_runtime' AND ?=ANY(pg_blocking_pids(pid)))",Boolean.class,blocker)){waited=true;break;}Thread.sleep(5);}
   assertThat(waited).isTrue();Thread.sleep(1100);gate.commit();code(response.get(15,TimeUnit.SECONDS),401,"UNAUTHENTICATED");
  }
  assertThat(fixture.queryForObject("SELECT state FROM transport_trips WHERE id=?",String.class,UUID.fromString(t))).isEqualTo("PLANNED");
  assertThat(fixture.queryForObject("SELECT count(*) FROM transport_trip_events WHERE trip_id=?",Long.class,UUID.fromString(t))).isEqualTo(2);
 }
 @Test void productionMidnightDecisionsOccurAfterLocksAndRemainImmutableAtCommit()throws Exception{
  for(boolean acceptedBeforeMidnight:new boolean[]{false,true}){
   var f=new TripTestFixture(TripFlywayVerificationTest.url(),LocalDate.now(ZoneOffset.UTC),"UTC","23:54","23:59:59");String t=f.create(0);f.crew(t,f.driver,null);var body=f.startSaved(t,1);var principal=principal(f);var jdbc=new TracingJdbc(runtime);var decision=new CountDownLatch(1);var release=new CountDownLatch(1);
   TripFoundationIntegrationTest.setClock(f.day+"T23:59:58Z");
   if(acceptedBeforeMidnight)jdbc.after=()->{decision.countDown();await(release);};else jdbc.before=()->decision.countDown();
   try(var gate=f.fixture();var pool=Executors.newSingleThreadExecutor()){
    gate.setAutoCommit(false);int blocker=Integer.parseInt(scalar(gate,"SELECT pg_backend_pid()"));if(!acceptedBeforeMidnight)sql(gate,"SELECT id FROM colleges WHERE id="+q(f.cid)+" FOR NO KEY UPDATE");
    var command=pool.submit(()->outcome(()->traced(jdbc).change(principal,false,UUID.fromString(t),"START",UUID.randomUUID(),body)));await(decision);
    if(!acceptedBeforeMidnight)blocked(blocker,jdbc.pids.getFirst());TripFoundationIntegrationTest.setClock(f.day.plusDays(1)+"T00:00:00Z");gate.commit();release.countDown();
    assertThat(command.get(15,TimeUnit.SECONDS)).isEqualTo(acceptedBeforeMidnight?"OK":"SERVICE_DATE_OR_START_WINDOW");
    assertThat(fixture.queryForObject("SELECT state FROM transport_trips WHERE id=?",String.class,UUID.fromString(t))).isEqualTo(acceptedBeforeMidnight?"ACTIVE":"PLANNED");
   }finally{release.countDown();}
   TripFoundationIntegrationTest.setClock(f.day+"T08:00:00Z");
  }
 }
}
