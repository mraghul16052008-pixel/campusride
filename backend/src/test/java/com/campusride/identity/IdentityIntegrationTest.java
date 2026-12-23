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
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import static org.assertj.core.api.Assertions.*;

@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
// Keep other HTTP test classes from exhausting this lifecycle's real loopback login quota.
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class IdentityIntegrationTest {
 @LocalServerPort int port;
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc;
 @Autowired TokenService tokens;
 @Autowired PasswordEncoder passwords;
 @Autowired IdentityStore store;
 @Autowired LocalSessionRegistry sessions;
 private HttpResponse<String> request(HttpClient client, String method, String path, String body, String csrf) throws Exception {
  var b=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path));
  if(csrf!=null) b.header("X-CSRF-TOKEN",csrf);
  if(body!=null) b.header("Content-Type","application/json");
  return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
 }
 private String csrf(HttpClient client) throws Exception {
  String body=request(client,"GET","/api/v1/auth/csrf",null,null).body();
  var matcher=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(body); assertThat(matcher.find()).isTrue(); return matcher.group(1);
 }
 private String linkToken(String email) throws Exception {
  try (var files=Files.list(Path.of(System.getenv("CAMPUSRIDE_OUTBOX_DIR")))) {
   for (Path p : files.toList()) { String content=Files.readString(p); if(content.contains(email)) { var m=Pattern.compile("token=([A-Za-z0-9_-]{43})").matcher(content); if(m.find()) return m.group(1); } }
  }
  throw new AssertionError("No local message for fixture");
 }
 @Test void identityLifecycleAndTenantIsolation() throws Exception {
  var suffix=UUID.randomUUID().toString(); UUID college=UUID.randomUUID(), other=UUID.randomUUID(), user=UUID.randomUUID(); String email="student-"+suffix+"@example.test"; String otherEmail="other-"+suffix+"@example.test"; UUID otherUser=UUID.randomUUID();
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE'),(?,?,?,'ACTIVE')",college,"c-"+suffix,"Fictional College",other,"o-"+suffix,"Other College");
  jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",user,college,email);
  jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",otherUser,other,otherEmail);
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),other,otherUser,"OTHER-"+suffix,"Other Student");
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",other,otherUser);
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),college,user,"S-"+suffix,"Demo Student");
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,user);
  assertThatThrownBy(() -> jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",other,user)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
  assertThatThrownBy(() -> jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),other,user,"other","Wrong College")).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
  tokens.issueActivation(user,email); String activation=linkToken(email);
  assertThat(jdbc.queryForObject("SELECT token_hash FROM account_activation_tokens WHERE user_id=?",String.class,user)).isNotEqualTo(activation);
  CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL); HttpClient client=HttpClient.newBuilder().cookieHandler(cookies).build();
  assertThat(request(client,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
  String csrf=csrf(client);
  assertThat(request(client,"POST","/api/v1/auth/activate","{}",null).statusCode()).isEqualTo(403);
  String pass="long fictional passphrase 123";
  String activationBody="{\"token\":\""+activation+"\",\"password\":\""+pass+"\"}";
  assertThat(request(client,"POST","/api/v1/auth/activate",activationBody,csrf).statusCode()).isEqualTo(200);
  assertThat(request(client,"POST","/api/v1/auth/activate",activationBody,csrf).statusCode()).isEqualTo(400);
  String stored=jdbc.queryForObject("SELECT password_hash FROM users WHERE id=?",String.class,user);
  assertThat(stored).isNotEqualTo(pass); assertThat(passwords.matches(pass,stored)).isTrue();
  String before=cookies.getCookieStore().getCookies().stream().filter(c->c.getName().equals("JSESSIONID")).findFirst().orElseThrow().getValue();
  String login="{\"email\":\""+email+"\",\"password\":\""+pass+"\"}";
  assertThat(request(client,"POST","/api/v1/auth/login",login,csrf).statusCode()).isEqualTo(200);
  String after=cookies.getCookieStore().getCookies().stream().filter(c->c.getName().equals("JSESSIONID")).findFirst().orElseThrow().getValue(); assertThat(after).isNotEqualTo(before);
  var me=request(client,"GET","/api/v1/auth/me",null,null); assertThat(me.statusCode()).isEqualTo(200); assertThat(me.body()).contains(email).doesNotContain(otherEmail).doesNotContain("Other Student");
  var account=jdbc.queryForObject("SELECT session_version FROM users WHERE id=?",Long.class,user); assertThat(account).isPositive();
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE user_id=?",user);
  jdbc.update("UPDATE student_profiles SET eligibility='APPROVED' WHERE user_id=?",user);
  assertThat(request(client,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
  String csrf2=csrf(client); assertThat(request(client,"POST","/api/v1/auth/login",login,csrf2).statusCode()).isEqualTo(200);
  jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?",user);
  jdbc.update("UPDATE users SET status='ACTIVE' WHERE id=?",user);
  assertThat(request(client,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
  assertThat(request(client,"POST","/api/v1/auth/login",login,csrf(client)).statusCode()).isEqualTo(200);
  jdbc.update("DELETE FROM user_roles WHERE user_id=? AND role_code='STUDENT'",user);
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,user);
  assertThat(request(client,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
  assertThat(request(client,"POST","/api/v1/auth/login",login,csrf(client)).statusCode()).isEqualTo(200);
  var sentinel=new org.springframework.mock.web.MockHttpSession(); sessions.register(user,sentinel);
  var loaded=store.byId(user).orElseThrow(); tokens.issueReset(loaded);
  String reset;
  try (var files=Files.list(Path.of(System.getenv("CAMPUSRIDE_OUTBOX_DIR")))) { reset=files.map(p->{try{return Files.readString(p);}catch(Exception e){throw new RuntimeException(e);}}).filter(s->s.contains(email)&&s.contains("/reset-password")).map(s->{var m=Pattern.compile("token=([A-Za-z0-9_-]{43})").matcher(s);if(!m.find())throw new IllegalStateException();return m.group(1);}).findFirst().orElseThrow(); }
  try(var executor=Executors.newFixedThreadPool(2)) {
   var one=executor.submit(()->tokens.redeem("reset",reset,"another fictional passphrase 456"));
   var two=executor.submit(()->tokens.redeem("reset",reset,"another fictional passphrase 456"));
   assertThat(java.util.List.of(one.get(),two.get())).containsExactlyInAnyOrder(true,false);
  }
  assertThat(sentinel.isInvalid()).isTrue();
  assertThat(request(client,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
  String csrf3=csrf(client); String newLogin="{\"email\":\""+email+"\",\"password\":\"another fictional passphrase 456\"}";
  assertThat(request(client,"POST","/api/v1/auth/login",newLogin,csrf3).statusCode()).isEqualTo(200);
  assertThat(request(client,"POST","/api/v1/auth/logout",null,null).statusCode()).isEqualTo(403);
  assertThat(request(client,"POST","/api/v1/auth/logout",null,csrf(client)).statusCode()).isEqualTo(204);
  assertThat(request(client,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
  tokens.issueReset(store.byId(user).orElseThrow());
  String resetHttp;
  try (var files=Files.list(Path.of(System.getenv("CAMPUSRIDE_OUTBOX_DIR")))) { resetHttp=files.map(p->{try{return Files.readString(p);}catch(Exception e){throw new RuntimeException(e);}}).filter(s->s.contains(email)&&s.contains("/reset-password")).map(s->{var m=Pattern.compile("token=([A-Za-z0-9_-]{43})").matcher(s);if(!m.find())throw new IllegalStateException();return m.group(1);}).filter(t->!t.equals(reset)).findFirst().orElseThrow(); }
  String resetBody="{\"token\":\""+resetHttp+"\",\"password\":\"a final fictional passphrase\"}"; String csrf4=csrf(client);
  assertThat(request(client,"POST","/api/v1/auth/reset-password",resetBody,csrf4).statusCode()).isEqualTo(200);
  assertThat(request(client,"POST","/api/v1/auth/reset-password",resetBody,csrf4).statusCode()).isEqualTo(400);
 }
 @Test void activationExpiryAndConcurrentRedemption() throws Exception {
  String suffix=UUID.randomUUID().toString(); UUID college=UUID.randomUUID(), user=UUID.randomUUID(); String email="activate-"+suffix+"@example.test";
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,"activation-"+suffix,"Fictional College");
  jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",user,college,email);
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),college,user,"A-"+suffix,"Demo Student");
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,user);
  tokens.issueActivation(user,email); String expired=linkToken(email);
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE user_id=?",user);
  assertThat(tokens.redeem("activation",expired,"a fictional passphrase for testing")).isFalse();
  jdbc.update("UPDATE student_profiles SET eligibility='APPROVED' WHERE user_id=?",user);
  jdbc.update("UPDATE account_activation_tokens SET expires_at=now()-interval '1 second' WHERE user_id=?",user);
  assertThat(tokens.redeem("activation",expired,"a fictional passphrase for testing")).isFalse();
  tokens.issueActivation(user,email);
  String current;
  try (var files=Files.list(Path.of(System.getenv("CAMPUSRIDE_OUTBOX_DIR")))) { current=files.map(p->{try{return Files.readString(p);}catch(Exception e){throw new RuntimeException(e);}}).filter(s->s.contains(email)&&s.contains("/activate")).map(s->{var m=Pattern.compile("token=([A-Za-z0-9_-]{43})").matcher(s);if(!m.find())throw new IllegalStateException();return m.group(1);}).filter(t->!t.equals(expired)).findFirst().orElseThrow(); }
  try(var executor=Executors.newFixedThreadPool(2)) {
   var one=executor.submit(()->tokens.redeem("activation",current,"a fictional passphrase for testing"));
   var two=executor.submit(()->tokens.redeem("activation",current,"a fictional passphrase for testing"));
   assertThat(java.util.List.of(one.get(),two.get())).containsExactlyInAnyOrder(true,false);
  }
 }
 @Test void expiredResetCannotChangePassword() throws Exception {
  String suffix=UUID.randomUUID().toString(); UUID college=UUID.randomUUID(), user=UUID.randomUUID(); String email="reset-"+suffix+"@example.test";
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,"reset-"+suffix,"Fictional College");
  String original=passwords.encode("the original fictional passphrase");
  jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",user,college,email,original);
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),college,user,"R-"+suffix,"Demo Student");
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,user);
  tokens.issueReset(store.byId(user).orElseThrow()); String token=linkToken(email);
  jdbc.update("UPDATE password_reset_tokens SET expires_at=now()-interval '1 second' WHERE user_id=?",user);
  assertThat(tokens.redeem("reset",token,"a different fictional passphrase")).isFalse();
  assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id=?",String.class,user)).isEqualTo(original);
 }
 @Test void localOutboxRejectsProductionAndNonLoopback() {
  var env = new org.springframework.mock.env.MockEnvironment().withProperty("server.address","127.0.0.1");
  env.setActiveProfiles("local", "production");
  assertThatThrownBy(() -> new LocalOutbox(env, "/unused", "jdbc:postgresql://localhost/example")).isInstanceOf(IllegalStateException.class);
  env.setActiveProfiles("local");
  assertThatThrownBy(() -> new LocalOutbox(env, "/unused", "jdbc:postgresql://example.com/example")).isInstanceOf(IllegalStateException.class);
  env.setProperty("server.address", "0.0.0.0");
  assertThatThrownBy(() -> new LocalOutbox(env, "/unused", "jdbc:postgresql://localhost/example")).isInstanceOf(IllegalStateException.class);
 }
 @Test void recoveryRateLimitIsEnforcedByHttpFilter() throws Exception {
  HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
  String token=csrf(client); String body="{\"email\":\"unknown@example.test\"}";
  for(int i=0;i<5;i++) assertThat(request(client,"POST","/api/v1/auth/forgot-password",body,token).statusCode()).isEqualTo(200);
  assertThat(request(client,"POST","/api/v1/auth/forgot-password",body,token).statusCode()).isEqualTo(429);
 }
 @Test void rateLimiterBoundsAttempts() { RateLimitFilter limit=new RateLimitFilter(); for(int i=0;i<5;i++) assertThat(limit.allow("fixture")).isTrue(); assertThat(limit.allow("fixture")).isFalse(); }
}
