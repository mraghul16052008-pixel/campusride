package com.campusride.identity;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.campusride.CampusRideApplication;
import static org.assertj.core.api.Assertions.assertThat;

@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    classes={CampusRideApplication.class, SessionTimeoutVerificationTest.ShortSessionConfig.class},
    properties="verification.session.timeout.seconds=2")
class SessionTimeoutVerificationTest {
 @LocalServerPort int port;
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc;
 @Autowired PasswordEncoder passwords;
 @Autowired AtomicInteger configuredInterval;

 @TestConfiguration
 static class ShortSessionConfig {
  @Bean AtomicInteger configuredInterval() { return new AtomicInteger(-1); }
  @Bean @Order(Ordered.HIGHEST_PRECEDENCE) Filter shortTimeoutFilter(AtomicInteger observed,
          @org.springframework.beans.factory.annotation.Value("${verification.session.timeout.seconds}") int seconds) {
   return (request,response,chain) -> {
    chain.doFilter(request,response);
    var req=(jakarta.servlet.http.HttpServletRequest) request;
    var res=(jakarta.servlet.http.HttpServletResponse) response;
    if (req.getRequestURI().equals("/api/v1/auth/login") && res.getStatus()==200) {
     var session=req.getSession(false);
     observed.set(session.getMaxInactiveInterval());
     session.setMaxInactiveInterval(seconds);
    }
   };
  }
 }
 private HttpResponse<String> request(HttpClient client,String method,String path,String body,String csrf) throws Exception {
  var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path));
  if(csrf!=null) builder.header("X-CSRF-TOKEN",csrf);
  if(body!=null) builder.header("Content-Type","application/json");
  return client.send(builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
 }
 @Test void timeoutUsesThirtyMinuteDefaultAndExpiresWithIsolatedShortInterval() throws Exception {
  String suffix=UUID.randomUUID().toString(); UUID college=UUID.randomUUID(),user=UUID.randomUUID();
  String email="timeout-"+suffix+"@example.test"; String password="fictional timeout password for verification";
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,"timeout-"+suffix,"Fictional College");
  jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",user,college,email,passwords.encode(password));
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),college,user,"T-"+suffix,"Fictional Student");
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,user);
  HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
  var csrfResult=request(client,"GET","/api/v1/auth/csrf",null,null);
  var match=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(csrfResult.body()); assertThat(match.find()).isTrue();
  String login="{\"email\":\""+email+"\",\"password\":\""+password+"\"}";
  assertThat(request(client,"POST","/api/v1/auth/login",login,null).statusCode()).isEqualTo(403);
  assertThat(request(client,"POST","/api/v1/auth/login",login,match.group(1)).statusCode()).isEqualTo(200);
  assertThat(configuredInterval.get()).isEqualTo(1800);
  assertThat(request(client,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(200);
  Thread.sleep(3500);
  assertThat(request(client,"GET","/api/v1/auth/me",null,null).statusCode()).isEqualTo(401);
 }
}
