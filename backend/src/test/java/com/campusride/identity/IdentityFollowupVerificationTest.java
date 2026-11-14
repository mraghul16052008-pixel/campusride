package com.campusride.identity;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import static org.assertj.core.api.Assertions.assertThat;

@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="verification.followup=true")
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class IdentityFollowupVerificationTest {
 @LocalServerPort int port;
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc;
 @Autowired PasswordEncoder passwords;
 record Fixture(UUID id,String email,String password) {}
 private Fixture fixture() {
  String suffix=UUID.randomUUID().toString(); UUID college=UUID.randomUUID(), user=UUID.randomUUID();
  String email="verify-"+suffix+"@example.test", password="fictional original password for tests";
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,"verify-"+suffix,"Fictional College");
  jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",user,college,email,passwords.encode(password));
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),college,user,"V-"+suffix,"Fictional Student");
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,user);
  return new Fixture(user,email,password);
 }
 private HttpClient client() { return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build(); }
 private HttpResponse<String> req(HttpClient c,String method,String path,String body,String csrf) throws Exception {
  var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path));
  if(csrf!=null) b.header("X-CSRF-TOKEN",csrf); if(body!=null) b.header("Content-Type","application/json");
  return c.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
 }
 private String csrf(HttpClient c) throws Exception {
  var m=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(req(c,"GET","/api/v1/auth/csrf",null,null).body());
  assertThat(m.find()).isTrue();return m.group(1);
 }
 private int login(HttpClient c,String email,String password) throws Exception {
  String body="{\"email\":\""+email+"\",\"password\":\""+password+"\"}";
  return req(c,"POST","/api/v1/auth/login",body,csrf(c)).statusCode();
 }
 private String resetToken(String email) throws Exception {
  try(var files=Files.list(Path.of(System.getenv("CAMPUSRIDE_OUTBOX_DIR")))) {
   for(Path p:files.toList()) {String content=Files.readString(p); if(content.contains(email)&&content.contains("/reset-password")) {var m=Pattern.compile("token=([A-Za-z0-9_-]{43})").matcher(content);if(m.find())return m.group(1);}}
  }
  throw new AssertionError("Missing fictional recovery message");
 }
 @Test void resetRejectsOldPasswordAndInvalidatesTwoSessions() throws Exception {
  Fixture f=fixture(); HttpClient first=client(), second=client(), recovery=client();
  assertThat(login(first,f.email(),f.password())).isEqualTo(200);
  assertThat(login(second,f.email(),f.password())).isEqualTo(200);
  assertThat(req(first,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(200);
  assertThat(req(second,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(200);
  String forgot="{\"email\":\""+f.email()+"\"}";
  assertThat(req(recovery,"POST","/api/v1/auth/forgot-password",forgot,null).statusCode()).isEqualTo(403);
  assertThat(req(recovery,"POST","/api/v1/auth/forgot-password",forgot,csrf(recovery)).statusCode()).isEqualTo(200);
  String token=resetToken(f.email()), nextPassword="fictional replacement password for tests";
  String reset="{\"token\":\""+token+"\",\"password\":\""+nextPassword+"\"}";
  assertThat(req(recovery,"POST","/api/v1/auth/reset-password",reset,null).statusCode()).isEqualTo(403);
  assertThat(req(recovery,"POST","/api/v1/auth/reset-password",reset,csrf(recovery)).statusCode()).isEqualTo(200);
  assertThat(req(first,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
  assertThat(req(second,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
  assertThat(login(client(),f.email(),f.password())).isEqualTo(401);
  assertThat(login(client(),f.email(),nextPassword)).isEqualTo(200);
 }
 @Test void suspensionAndRevocationDenyActiveSessions() throws Exception {
  Fixture suspended=fixture(),revoked=fixture(); HttpClient first=client(),second=client();
  assertThat(login(first,suspended.email(),suspended.password())).isEqualTo(200);
  assertThat(login(second,revoked.email(),revoked.password())).isEqualTo(200);
  assertThat(req(first,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(200);
  assertThat(req(second,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(200);
  jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?",suspended.id());
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE user_id=?",revoked.id());
  assertThat(req(first,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
  assertThat(req(second,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
 }
}
