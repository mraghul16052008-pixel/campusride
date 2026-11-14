package com.campusride.lostfound;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.*;
@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="verification.lostreports=true")
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class LostReportIntegrationTest {
 @Autowired LostReportService service;@Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc;@Autowired PasswordEncoder passwords;@LocalServerPort int port;
 record Student(UUID college,UUID user,UUID profile,String email){}
 UUID college(String zone){UUID id=UUID.randomUUID();jdbc.update("INSERT INTO colleges(id,code,name,status,timezone) VALUES(?,?,?,'ACTIVE',?)",id,id.toString(),"Fictional College",zone);return id;}
 Student student(UUID college){UUID u=UUID.randomUUID(),p=UUID.randomUUID();String email=u+"@example.test";jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",u,college,email,passwords.encode("fictional testing password"));jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",p,college,u,p.toString(),"Fictional Student");jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,u);return new Student(college,u,p,email);}
 HttpResponse<String> request(HttpClient client,String method,String path,String body,String csrf)throws Exception{var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path));if(body!=null)b.header("Content-Type","application/json");if(csrf!=null)b.header("X-CSRF-TOKEN",csrf);return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());}
 String csrf(HttpClient c)throws Exception{var m=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(request(c,"GET","/api/v1/auth/csrf",null,null).body());assertThat(m.find()).isTrue();return m.group(1);}
 HttpClient login(Student s)throws Exception{var c=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();assertThat(request(c,"POST","/api/v1/auth/login","{\"email\":\""+s.email()+"\",\"password\":\"fictional testing password\"}",csrf(c)).statusCode()).isEqualTo(200);return c;}
 @Test void validationCategoriesUnicodeAndCollegeDate(){
  Student s=student(college("Pacific/Kiritimati"));String tomorrow=LocalDate.now(ZoneId.of("Pacific/Kiritimati")).plusDays(1).toString();
  assertThatThrownBy(()->service.submit(s.user(),"OTHER","Fictional missing object",tomorrow,UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"OTHER","Fictional missing object","2026-02-30",UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"BAD","Fictional missing object",null,UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"OTHER","\u00a0".repeat(12),null,UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"OTHER","a".repeat(1001),null,UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"OTHER","a".repeat(10)+"\uD800",null,UUID.randomUUID().toString())).hasMessageContaining("400");
  String[] categories={"BAG_OR_CLOTHING","ELECTRONICS","DOCUMENT_OR_CARD","KEYS","OTHER"};for(String category:categories)assertThat(service.submit(s.user(),category,"🙂".repeat(10),LocalDate.now(ZoneId.of("Pacific/Kiritimati")).toString(),UUID.randomUUID().toString()).created()).isTrue();assertThat(service.list(s.user(),null,10).reports()).hasSize(5);
  Student noZone=student(college(null));assertThatThrownBy(()->service.submit(noZone.user(),"OTHER","Fictional missing object","2020-01-01",UUID.randomUUID().toString())).hasMessageContaining("503");assertThat(service.submit(noZone.user(),"OTHER","Fictional missing object",null,UUID.randomUUID().toString()).created()).isTrue();
 }
 @Test void historyOwnershipRetryAndPagination(){
  UUID c=college("UTC");Student a=student(c),same=student(c),other=student(college("UTC"));String key=UUID.randomUUID().toString();var first=service.submit(a.user(),"OTHER","Fictional missing object",null,key);assertThat(service.submit(a.user(),"OTHER","Fictional missing object",null,key).reference()).isEqualTo(first.reference());assertThatThrownBy(()->service.submit(a.user(),"OTHER","Different missing object",null,key)).hasMessageContaining("409");assertThatThrownBy(()->service.detail(same.user(),first.reference())).hasMessageContaining("404");assertThatThrownBy(()->service.detail(other.user(),first.reference())).hasMessageContaining("404");assertThat(service.list(same.user(),null,10).reports()).isEmpty();
  service.submit(a.user(),"KEYS","Fictional missing keys",null,UUID.randomUUID().toString());var page=service.list(a.user(),null,1);assertThat(page.reports()).hasSize(1);assertThat(service.list(a.user(),page.nextCursor(),1).reports()).hasSize(1);assertThatThrownBy(()->service.list(a.user(),"bad cursor",10)).hasMessageContaining("400");assertThat(service.detail(a.user(),first.reference()).events()).hasSize(1);assertThat(service.detail(a.user(),first.reference()).status()).isEqualTo("REPORTED");
 }
 @Test void concurrentSubmissionsRespectQuotaAndIdempotency()throws Exception{
  Student s=student(college("UTC"));String key=UUID.randomUUID().toString();var gate=new CountDownLatch(1);try(var pool=Executors.newFixedThreadPool(2)){var a=pool.submit(()->{gate.await();return service.submit(s.user(),"OTHER","Fictional missing object",null,key);});var b=pool.submit(()->{gate.await();return service.submit(s.user(),"OTHER","Fictional missing object",null,key);});gate.countDown();assertThat(a.get().reference()).isEqualTo(b.get().reference());}
  var start=new CountDownLatch(1);try(var pool=Executors.newFixedThreadPool(6)){var futures=new java.util.ArrayList<java.util.concurrent.Future<String>>();for(int i=0;i<6;i++){final int n=i;futures.add(pool.submit(()->{start.await();try{return service.submit(s.user(),"OTHER","Fictional missing object "+n,null,UUID.randomUUID().toString()).reference();}catch(LostReportService.RateLimited e){return "limited";}}));}start.countDown();var refs=new java.util.HashSet<String>();int limited=0;for(var f:futures){String ref=f.get();if(ref.equals("limited"))limited++;else refs.add(ref);}assertThat(limited).isEqualTo(2);assertThat(refs).hasSize(4);}
  assertThat(service.submit(s.user(),"OTHER","Fictional missing object",null,key).created()).isFalse();assertThat(jdbc.queryForObject("SELECT count(*) FROM student_lost_reports WHERE student_profile_id=?",Integer.class,s.profile())).isEqualTo(5);
 }
 @Test void eventsAreOrderedImmutableTenantScopedAndClosedIsTerminal(){
  Student s=student(college("UTC")),other=student(college("UTC"));String ref=service.submit(s.user(),"OTHER","Fictional missing object",null,UUID.randomUUID().toString()).reference();UUID id=jdbc.queryForObject("SELECT id FROM student_lost_reports WHERE reference=?",UUID.class,ref);
  assertThatThrownBy(()->event(s.college(),id,2,"FOUND","bad")).isInstanceOf(DataAccessException.class);event(s.college(),id,2,"UNDER_REVIEW","one");event(s.college(),id,3,"FOUND","two");event(s.college(),id,4,"UNDER_REVIEW","three");event(s.college(),id,5,"CLOSED","four");assertThat(service.detail(s.user(),ref).events()).hasSize(5);assertThat(service.detail(s.user(),ref).status()).isEqualTo("CLOSED");assertThatThrownBy(()->event(s.college(),id,6,"UNDER_REVIEW","five")).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->event(other.college(),id,6,"CLOSED","wrong")).isInstanceOf(DataAccessException.class);assertThatThrownBy(()->jdbc.update("INSERT INTO student_lost_reports(id,reference,college_id,student_profile_id,category,description,idempotency_key,payload_fingerprint) VALUES(?,?,?,?,?,?,?,?)",UUID.randomUUID(),"LR-"+UUID.randomUUID().toString().replace("-",""),other.college(),s.profile(),"OTHER","Fictional missing object",UUID.randomUUID(),"a".repeat(64))).isInstanceOf(DataAccessException.class);assertThatThrownBy(()->jdbc.update("UPDATE student_lost_reports SET description='changed item text' WHERE id=?",id)).isInstanceOf(DataAccessException.class);assertThatThrownBy(()->jdbc.update("DELETE FROM lost_report_events WHERE report_id=?",id)).isInstanceOf(DataAccessException.class);
 }
 void event(UUID college,UUID id,int seq,String status,String key){jdbc.update("INSERT INTO lost_report_events(id,college_id,report_id,sequence,status,origin,source_key) VALUES(?,?,?,?,?,'LOCAL_DEMO',?)",UUID.randomUUID(),college,id,seq,status,key);}
 @Test void httpRejectsAnonymousCsrfProtectedFieldsAndRevokedSession()throws Exception{
  Student s=student(college("UTC")),other=student(college("UTC"));var client=login(s);String path="/api/v1/students/me/lost-reports",key=UUID.randomUUID().toString();String body="{\"category\":\"OTHER\",\"description\":\"Fictional missing object\",\"approximateLossDate\":null,\"idempotencyKey\":\""+key+"\"}";
  assertThat(request(HttpClient.newHttpClient(),"GET",path,null,null).statusCode()).isEqualTo(401);assertThat(request(client,"POST",path,body,null).statusCode()).isEqualTo(403);assertThat(request(client,"POST",path,body.substring(0,body.length()-1)+",\"status\":\"FOUND\"}",csrf(client)).statusCode()).isEqualTo(400);var response=request(client,"POST",path,body,csrf(client));assertThat(response.statusCode()).isEqualTo(201);assertThat(request(client,"POST",path,body,csrf(client)).statusCode()).isEqualTo(200);assertThat(response.headers().firstValue("cache-control")).hasValueSatisfying(v->assertThat(v).contains("no-store"));
  String ref=service.submit(other.user(),"OTHER","Other fictional missing object",null,UUID.randomUUID().toString()).reference();assertThat(request(client,"GET",path+"/"+ref,null,null).statusCode()).isEqualTo(404);assertThat(request(client,"GET",path+"/LR-"+"0".repeat(32),null,null).statusCode()).isEqualTo(404);
  for(int i=0;i<4;i++){String next=body.replace(key,UUID.randomUUID().toString());assertThat(request(client,"POST",path,next,csrf(client)).statusCode()).isEqualTo(201);}var limited=request(client,"POST",path,body.replace(key,UUID.randomUUID().toString()),csrf(client));assertThat(limited.statusCode()).isEqualTo(429);assertThat(limited.headers().firstValue("retry-after")).isPresent();assertThat(request(client,"POST",path,body,csrf(client)).statusCode()).isEqualTo(200);
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE id=?",s.profile());assertThat(request(client,"GET",path,null,null).statusCode()).isEqualTo(401);
 }
 @Test void roleRemovalRejectsAccess(){Student s=student(college("UTC"));jdbc.update("DELETE FROM user_roles WHERE user_id=?",s.user());assertThatThrownBy(()->service.list(s.user(),null,10)).hasMessageContaining("403");}
}
