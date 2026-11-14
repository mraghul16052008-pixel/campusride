package com.campusride.staff;
import com.campusride.local.LocalStaffProvisioning;
import java.util.UUID;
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
class StaffProvisioningSafetyTest {
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc; @Autowired StaffTokenService tokens; @Autowired TransactionTemplate tx; @Autowired Environment actual;
 MockEnvironment env(String email,String college){var e=new MockEnvironment().withProperty("server.address","127.0.0.1").withProperty("spring.datasource.url",actual.getProperty("spring.datasource.url")).withProperty("CAMPUSRIDE_DEMO_STAFF_EMAIL",email).withProperty("CAMPUSRIDE_DEMO_STAFF_NAME","Fictional Staff").withProperty("CAMPUSRIDE_DEMO_COLLEGE_CODE",college);e.setActiveProfiles("local");return e;}
 void provision(MockEnvironment e){new LocalStaffProvisioning(jdbc,tokens,tx,e).run(new DefaultApplicationArguments("--campusride.provision-staff"));}
 @Test void refusesNonfictionalIdentitiesAndUnsafeEnvironmentsWithoutWrites(){
  String suffix=UUID.randomUUID().toString(),code="FICTIONAL-"+suffix;UUID college=UUID.randomUUID();
  jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,code,"Fictional College");
  long before=jdbc.queryForObject("SELECT count(*) FROM staff_accounts",Long.class);
  assertThatThrownBy(()->provision(env("real@example.com",code))).isInstanceOf(IllegalArgumentException.class);
  var wrong=env("staff@example.test",code);wrong.setActiveProfiles("local","production");assertThatThrownBy(()->provision(wrong)).hasMessageContaining("local profile");
  var network=env("staff@example.test",code);network.setProperty("server.address","0.0.0.0");assertThatThrownBy(()->provision(network)).hasMessageContaining("Loopback");
  var remote=env("staff@example.test",code);remote.setProperty("spring.datasource.url","jdbc:postgresql://remote.example.test/db");assertThatThrownBy(()->provision(remote)).hasMessageContaining("Loopback");
  jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",UUID.randomUUID(),college,"other-"+suffix+"@example.com");
  assertThatThrownBy(()->provision(env("staff@example.test",code))).hasMessageContaining("fictional college accounts");
  assertThat(jdbc.queryForObject("SELECT count(*) FROM staff_accounts",Long.class)).isEqualTo(before);
  jdbc.update("DELETE FROM users WHERE college_id=?",college);
  jdbc.update("INSERT INTO staff_accounts(id,college_id,email,display_name,status) VALUES(?,?,?,?,'PENDING')",UUID.randomUUID(),college,"other-"+suffix+"@example.com","Nonfictional email");
  before=jdbc.queryForObject("SELECT count(*) FROM staff_accounts",Long.class);
  assertThatThrownBy(()->provision(env("staff@example.test",code))).hasMessageContaining("fictional staff accounts");
  assertThat(jdbc.queryForObject("SELECT count(*) FROM staff_accounts",Long.class)).isEqualTo(before);
 }
}
