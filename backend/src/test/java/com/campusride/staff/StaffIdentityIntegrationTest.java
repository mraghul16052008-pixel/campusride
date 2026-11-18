package com.campusride.staff;

import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.*;

@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class StaffIdentityIntegrationTest {
 @LocalServerPort int port; @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc; @Autowired StaffTokenService tokens; @Autowired PasswordEncoder passwords; @Autowired com.campusride.identity.LocalSessionRegistry sessions;
 HttpClient client(){return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();}
 HttpResponse<String> request(HttpClient c,String method,String path,String body,String csrf)throws Exception{
  var b=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path));if(csrf!=null)b.header("X-CSRF-TOKEN",csrf);if(body!=null)b.header("Content-Type","application/json");
  return c.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
 }
 String csrf(HttpClient c)throws Exception {var m=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(request(c,"GET","/api/v1/auth/csrf",null,null).body());assertThat(m.find()).isTrue();return m.group(1);}
 String token(String email,String path)throws Exception{try(var files=Files.list(Path.of(System.getenv("CAMPUSRIDE_OUTBOX_DIR")))){for(var p:files.toList()){String s=Files.readString(p);if(s.contains(email)&&s.contains(path)){var m=Pattern.compile("token=([A-Za-z0-9_-]{43})").matcher(s);if(m.find())return m.group(1);}}}throw new AssertionError("Missing fictional test message");}
 @Test void staffLifecycleAndRoleBoundary()throws Exception{
  String suffix=UUID.randomUUID().toString(), email="same-"+suffix+"@example.test", pass="fictional staff password 123",studentPass="fictional student password 456";
  UUID college=UUID.randomUUID(),other=UUID.randomUUID(),staff=UUID.randomUUID(),student=UUID.randomUUID(),grant=UUID.randomUUID();
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE'),(?,?,?,'ACTIVE')",college,"FICTIONAL-A-"+suffix,"Fictional college",other,"FICTIONAL-B-"+suffix,"Other college");
  jdbc.update("INSERT INTO staff_accounts(id,college_id,email,display_name,status) VALUES(?,?,?,?,'PENDING')",staff,college,email,"Fictional staff");
  jdbc.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'TRANSPORT_ADMIN')",grant,college,staff);
  assertThatThrownBy(()->jdbc.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'TRANSPORT_ADMIN')",UUID.randomUUID(),other,staff)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'SUPER_ADMIN')",UUID.randomUUID(),college,staff)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE staff_access_events SET event_type='CHANGED' WHERE staff_id=?",staff)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",student,college,email,passwords.encode(studentPass));
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),college,student,"S-"+suffix,"Fictional student");
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,student);
  tokens.issue(college,staff,email,true);String activation=token(email,"/staff/activate");
  assertThat(jdbc.queryForObject("SELECT token_hash FROM staff_activation_tokens WHERE staff_id=?",String.class,staff)).isNotEqualTo(activation);
  var c=client();String body="{\"token\":\""+activation+"\",\"password\":\""+pass+"\"}";
  assertThat(request(c,"POST","/api/v1/staff/auth/activate",body,null).statusCode()).isEqualTo(403);
  assertThat(request(c,"POST","/api/v1/auth/activate",body,csrf(c)).statusCode()).isEqualTo(400);
  assertThat(request(c,"POST","/api/v1/staff/auth/activate",body,csrf(c)).statusCode()).isEqualTo(200);
  assertThat(request(c,"POST","/api/v1/staff/auth/activate",body,csrf(c)).statusCode()).isEqualTo(400);
  String login="{\"email\":\""+email+"\",\"password\":\""+pass+"\"}";
  assertThat(request(c,"POST","/api/v1/auth/login",login,csrf(c)).statusCode()).isEqualTo(401);
  assertThat(request(c,"POST","/api/v1/staff/auth/login",login,csrf(c)).statusCode()).isEqualTo(200);
  var me=request(c,"GET","/api/v1/staff/me",null,null);assertThat(me.statusCode()).isEqualTo(200);assertThat(me.body()).contains("Fictional staff","Fictional college").doesNotContain("Other college");assertThat(me.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
  assertThat(request(c,"GET","/api/v1/students/me",null,null).statusCode()).isEqualTo(403);
  assertThat(request(c,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(403);
  assertThat(request(c,"POST","/api/v1/staff/roles", "{}",csrf(c)).statusCode()).isNotEqualTo(200);
  String studentLogin="{\"email\":\""+email+"\",\"password\":\""+studentPass+"\"}";
  assertThat(request(c,"POST","/api/v1/auth/login",studentLogin,csrf(c)).statusCode()).isEqualTo(200);
  assertThat(request(c,"GET","/api/v1/staff/me",null,null).statusCode()).isEqualTo(403);
  assertThat(request(c,"GET","/api/v1/students/me",null,null).statusCode()).isEqualTo(200);
  var studentSession=request(c,"GET","/api/v1/auth/session",null,null);assertThat(studentSession.statusCode()).isEqualTo(200);assertThat(studentSession.body()).contains("STUDENT").doesNotContain("sessionBinding");
  assertThat(request(c,"POST","/api/v1/staff/auth/login",login,csrf(c)).statusCode()).isEqualTo(200);
  jdbc.update("UPDATE staff_accounts SET status='SUSPENDED' WHERE id=?",staff);jdbc.update("UPDATE staff_accounts SET status='ACTIVE' WHERE id=?",staff);
  assertThat(request(c,"GET","/api/v1/staff/me",null,null).statusCode()).isEqualTo(401);
  assertThat(request(c,"POST","/api/v1/staff/auth/login",login,csrf(c)).statusCode()).isEqualTo(200);
  jdbc.update("UPDATE colleges SET status='SUSPENDED' WHERE id=?",college);jdbc.update("UPDATE colleges SET status='ACTIVE' WHERE id=?",college);
  assertThat(request(c,"GET","/api/v1/staff/me",null,null).statusCode()).isEqualTo(401);
  assertThat(request(c,"POST","/api/v1/staff/auth/login",login,csrf(c)).statusCode()).isEqualTo(200);
  jdbc.update("UPDATE staff_role_grants SET revoked_at=now() WHERE id=?",grant);
  assertThat(request(c,"GET","/api/v1/staff/me",null,null).statusCode()).isEqualTo(401);
  assertThat(jdbc.queryForObject("SELECT count(*) FROM staff_access_events WHERE staff_id=? AND event_type='ROLE_REVOKED'",Integer.class,staff)).isEqualTo(1);
 }
 @Test void authenticatedSessionBindingIsConsistentNonAuthorizingAndRotated()throws Exception{
  UUID college=UUID.randomUUID(),staff=UUID.randomUUID();String email=staff+"@example.test",secret=UUID.randomUUID()+UUID.randomUUID().toString();
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,college.toString(),"Fictional binding college");
  jdbc.update("INSERT INTO staff_accounts(id,college_id,email,display_name,status,password_hash,email_verified_at) VALUES(?,?,?,?,'ACTIVE',?,now())",staff,college,email,"Fictional binding staff",passwords.encode(secret));
  jdbc.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'TRANSPORT_ADMIN')",UUID.randomUUID(),college,staff);
  var json=tools.jackson.databind.json.JsonMapper.builder().build();var c=client();String login=json.writeValueAsString(Map.of("email",email,"password",secret));
  var first=request(c,"POST","/api/v1/staff/auth/login",login,csrf(c));assertThat(first.statusCode()).isEqualTo(200);assertThat(first.headers().firstValue("Cache-Control").orElse("")).contains("no-store");String binding=json.readTree(first.body()).get("sessionBinding").asText();assertThat(UUID.fromString(binding).version()).isEqualTo(4);
  for(String path:List.of("/api/v1/auth/session","/api/v1/staff/me")){
   var response=request(c,"GET",path,null,null);assertThat(response.statusCode()).isEqualTo(200);assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");assertThat(json.readTree(response.body()).get("sessionBinding").asText()).isEqualTo(binding);
   var anonymous=client().send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+path)).header("X-Session-Binding",binding).GET().build(),HttpResponse.BodyHandlers.ofString());assertThat(anonymous.statusCode()).isEqualTo(401);assertThat(anonymous.body()).doesNotContain(binding,"sessionBinding");
  }
  assertThat(request(c,"POST","/api/v1/staff/personnel","{}",null).statusCode()).isEqualTo(403);
  assertThat(request(c,"POST","/api/v1/auth/logout",null,csrf(c)).statusCode()).isEqualTo(204);
  assertThat(request(c,"GET","/api/v1/auth/session",null,null).statusCode()).isEqualTo(401);
  var second=request(c,"POST","/api/v1/staff/auth/login",login,csrf(c));assertThat(second.statusCode()).isEqualTo(200);assertThat(json.readTree(second.body()).get("sessionBinding").asText()).isNotEqualTo(binding);
  jdbc.update("UPDATE staff_accounts SET status='SUSPENDED' WHERE id=?",staff);
  var revoked=request(c,"GET","/api/v1/auth/session",null,null);assertThat(revoked.statusCode()).isEqualTo(401);assertThat(revoked.body()).doesNotContain("sessionBinding");
 }
 @Test void staffResetTokensAreConcurrentSingleUse()throws Exception{
  String suffix=UUID.randomUUID().toString(),email="staff-reset-"+suffix+"@example.test";UUID college=UUID.randomUUID(),staff=UUID.randomUUID();
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,"FICTIONAL-R-"+suffix,"Fictional college");
  jdbc.update("INSERT INTO staff_accounts(id,college_id,email,display_name,status,password_hash,email_verified_at) VALUES(?,?,?,?,'ACTIVE',?,now())",staff,college,email,"Fictional staff",passwords.encode("fictional old password 123"));
  jdbc.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'TRANSPORT_ADMIN')",UUID.randomUUID(),college,staff);
  var existingSession=new org.springframework.mock.web.MockHttpSession();sessions.register(staff,existingSession);
  tokens.issue(college,staff,email,false);String token=token(email,"/staff/reset-password");
  try(var e=Executors.newFixedThreadPool(2)){var a=e.submit(()->tokens.redeem(false,token,"fictional new password 456"));var b=e.submit(()->tokens.redeem(false,token,"fictional new password 456"));assertThat(List.of(a.get(),b.get())).containsExactlyInAnyOrder(true,false);}
  assertThat(existingSession.isInvalid()).isTrue();
  String hash=jdbc.queryForObject("SELECT password_hash FROM staff_accounts WHERE id=?",String.class,staff);
  assertThat(passwords.matches("fictional old password 123",hash)).isFalse();assertThat(passwords.matches("fictional new password 456",hash)).isTrue();
  assertThat(tokens.redeem(false,token,"fictional newer password 789")).isFalse();
 }
 @Test void expiredActivationCannotCreateAccess()throws Exception{
  String suffix=UUID.randomUUID().toString(),email="staff-expired-"+suffix+"@example.test";UUID college=UUID.randomUUID(),staff=UUID.randomUUID();
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,"FICTIONAL-E-"+suffix,"Fictional college");
  jdbc.update("INSERT INTO staff_accounts(id,college_id,email,display_name,status) VALUES(?,?,?,?,'PENDING')",staff,college,email,"Fictional staff");
  jdbc.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'TRANSPORT_ADMIN')",UUID.randomUUID(),college,staff);
  tokens.issue(college,staff,email,true);String credential=token(email,"/staff/activate");jdbc.update("UPDATE staff_activation_tokens SET expires_at=now()-interval '1 second' WHERE staff_id=?",staff);
  assertThat(tokens.redeem(true,credential,"fictional password 123")).isFalse();assertThat(jdbc.queryForObject("SELECT status FROM staff_accounts WHERE id=?",String.class,staff)).isEqualTo("PENDING");
 }
 @Test void staffRecoveryIsRateLimitedAndRequiresCsrf()throws Exception{
  var c=client();String body="{\"email\":\"unknown@example.test\"}";
  assertThat(request(c,"POST","/api/v1/staff/auth/forgot-password",body,null).statusCode()).isEqualTo(403);
  String csrf=csrf(c);
  for(int i=0;i<5;i++) assertThat(request(c,"POST","/api/v1/staff/auth/forgot-password",body,csrf).statusCode()).isEqualTo(200);
  assertThat(request(c,"POST","/api/v1/staff/auth/forgot-password",body,csrf).statusCode()).isEqualTo(429);
 }
}
