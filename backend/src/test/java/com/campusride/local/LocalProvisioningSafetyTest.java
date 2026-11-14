package com.campusride.local;

import com.campusride.identity.LocalOutbox;
import com.campusride.identity.LocalProvisioning;
import com.campusride.identity.TokenService;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest
class LocalProvisioningSafetyTest {
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc; TokenService tokens; @Autowired org.springframework.security.crypto.password.PasswordEncoder passwords; @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureTransactions") TransactionTemplate tx; @Autowired LocalOutbox outbox; @Autowired Environment actual;
 @org.junit.jupiter.api.BeforeEach void trustedTokens(){tokens=new TokenService(jdbc,passwords,outbox,new com.campusride.identity.LocalSessionRegistry());}
 MockEnvironment config(String email,String code) { return new MockEnvironment().withProperty("CAMPUSRIDE_DEMO_EMAIL",email).withProperty("CAMPUSRIDE_DEMO_COLLEGE_CODE",code).withProperty("CAMPUSRIDE_DEMO_NAME","Fictional Student").withProperty("CAMPUSRIDE_DEMO_STUDENT_NUMBER",UUID.randomUUID().toString()).withProperty("CAMPUSRIDE_DEMO_COLLEGE_NAME","Fictional College").withProperty("CAMPUSRIDE_DEMO_TIMEZONE","UTC"); }
 long count() { return jdbc.queryForObject("SELECT (SELECT count(*) FROM colleges)+(SELECT count(*) FROM users)+(SELECT count(*) FROM student_profiles)+(SELECT count(*) FROM user_roles)+(SELECT count(*) FROM account_activation_tokens)+(SELECT count(*) FROM buses)+(SELECT count(*) FROM routes)+(SELECT count(*) FROM stops)+(SELECT count(*) FROM route_stops)+(SELECT count(*) FROM student_bus_assignments)+(SELECT count(*) FROM transport_schedules)+(SELECT count(*) FROM transport_schedule_days)+(SELECT count(*) FROM transport_schedule_stop_times)",Long.class); }
 void identity(MockEnvironment env) { new LocalProvisioning(jdbc,tokens,tx,env,outbox).run(new DefaultApplicationArguments("--campusride.provision")); }
 void transport(MockEnvironment env) { new LocalTransportProvisioning(jdbc,tx,outbox,env).run(new DefaultApplicationArguments("--campusride.provision-transport")); }
 void schedule(MockEnvironment env) { new LocalScheduleProvisioning(jdbc,tx,outbox,env).run(new DefaultApplicationArguments("--campusride.provision-schedule")); }
 @Test void rejectsEachProvisionerBeforeFlywayOnWrongDatabase() {
  String url=actual.getProperty("spring.datasource.url"); String user=actual.getProperty("spring.datasource.username"); String password=actual.getProperty("spring.datasource.password","");
  String wrong=url.substring(0,url.lastIndexOf('/')+1)+"postgres";
  var env=new MockEnvironment().withProperty("server.address","127.0.0.1").withProperty("spring.datasource.url",wrong);env.setActiveProfiles("local");
  for(String flag:new String[]{"--campusride.provision","--campusride.provision-transport","--campusride.provision-schedule","--campusride.provision-staff"}) {
   Flyway flyway=Flyway.configure().dataSource(wrong,user,password).load();
   assertThatThrownBy(()->new LocalDemoSafety().fictionalProvisioningPreflight(new DefaultApplicationArguments(flag),env).migrate(flyway)).hasMessageContaining("Dedicated fictional database");
   try(var conn=flyway.getConfiguration().getDataSource().getConnection();var q=conn.createStatement();var rows=q.executeQuery("SELECT to_regclass('public.flyway_schema_history')")) {rows.next();assertThat(rows.getString(1)).isNull();}catch(java.sql.SQLException e){throw new IllegalStateException(e);}
  }
 }
 @Test void validatesIdentityAndPreservesDatabaseOnRejection() {
  long before=count();assertThatThrownBy(()->identity(config("student@example.test","REAL-COLLEGE"))).isInstanceOf(IllegalArgumentException.class);assertThat(count()).isEqualTo(before);
  assertThatThrownBy(()->identity(config("person@example.com","FICTIONAL-INVALID"))).isInstanceOf(IllegalArgumentException.class);assertThat(count()).isEqualTo(before);
  String code="FICTIONAL-"+UUID.randomUUID();UUID college=UUID.randomUUID();jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,code,"Fictional College");jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",UUID.randomUUID(),college,UUID.randomUUID()+"@example.com");before=count();
  assertThatThrownBy(()->identity(config("student@example.test",code))).hasMessageContaining("fictional college accounts");assertThat(count()).isEqualTo(before);
 }
 @Test void invalidConfigurationIsRejectedByAllThreeWithoutWrites() {
  MockEnvironment invalid=config("person@example.com","FICTIONAL-INVALID");long before=count();
  assertThatThrownBy(()->identity(invalid)).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(()->transport(invalid)).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(()->schedule(invalid)).isInstanceOf(IllegalArgumentException.class);
  assertThat(count()).isEqualTo(before);
 }
 @Test void transportAndScheduleRejectNonfictionalCollegeAndMixedPopulation() {
  String suffix=UUID.randomUUID().toString(),email=suffix+"@example.test",code="FICTIONAL-"+suffix;UUID college=UUID.randomUUID(),user=UUID.randomUUID(),profile=UUID.randomUUID();
  jdbc.update("INSERT INTO colleges(id,code,name,status,timezone) VALUES(?,?,?,'ACTIVE','UTC')",college,code,"Fictional College");jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE','fixture',now())",user,college,email);jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",profile,college,user,suffix,"Fictional Student");
  MockEnvironment env=config(email,code);jdbc.update("UPDATE colleges SET code=? WHERE id=?","REAL-"+suffix,college);long before=count();assertThatThrownBy(()->transport(env)).hasMessageContaining("fictional college");assertThat(count()).isEqualTo(before);
  jdbc.update("UPDATE colleges SET code=? WHERE id=?",code,college);jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",UUID.randomUUID(),college,suffix+"@example.com");before=count();assertThatThrownBy(()->transport(env)).hasMessageContaining("fictional college accounts");assertThat(count()).isEqualTo(before);
  jdbc.update("DELETE FROM users WHERE college_id=? AND email LIKE '%@example.com'",college);transport(env);
  jdbc.update("UPDATE colleges SET code=? WHERE id=?","REAL-"+suffix,college);before=count();assertThatThrownBy(()->schedule(env)).hasMessageContaining("fictional college");assertThat(count()).isEqualTo(before);
  jdbc.update("UPDATE colleges SET code=? WHERE id=?",code,college);jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",UUID.randomUUID(),college,suffix+"@example.com");before=count();assertThatThrownBy(()->schedule(env)).hasMessageContaining("fictional college accounts");assertThat(count()).isEqualTo(before);
  jdbc.update("DELETE FROM users WHERE college_id=? AND email LIKE '%@example.com'",college);schedule(env);assertThat(jdbc.queryForObject("SELECT count(*) FROM transport_schedules WHERE college_id=?",Integer.class,college)).isEqualTo(2);
 }
 @Test void fictionalIdentityProvisioningSucceeds() {String suffix=UUID.randomUUID().toString();String email=suffix+"@example.test";identity(config(email,"FICTIONAL-"+suffix));assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email=?",Integer.class,email)).isEqualTo(1);}
}
