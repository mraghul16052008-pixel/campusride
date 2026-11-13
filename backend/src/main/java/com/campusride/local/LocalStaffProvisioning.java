package com.campusride.local;
import com.campusride.staff.StaffTokenService;
import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component @Profile("local")
public class LocalStaffProvisioning implements ApplicationRunner {
 private final JdbcTemplate jdbc; private final StaffTokenService tokens; private final TransactionTemplate tx; private final Environment env;
 public LocalStaffProvisioning(JdbcTemplate jdbc,StaffTokenService tokens,TransactionTemplate tx,Environment env) { this.jdbc=jdbc;this.tokens=tokens;this.tx=tx;this.env=env; }
 @Override public void run(ApplicationArguments args) {
  if(!args.containsOption("campusride.provision-staff")) return;
  LocalDemoSafety.requireLocal(env);
  String email=required("CAMPUSRIDE_DEMO_STAFF_EMAIL").strip().toLowerCase(Locale.ROOT), name=required("CAMPUSRIDE_DEMO_STAFF_NAME"), code=required("CAMPUSRIDE_DEMO_COLLEGE_CODE");
  if(!LocalDemoSafety.fictionalEmail(email)||email.length()>254||name.length()>200||!code.startsWith("FICTIONAL")||code.length()>64) throw new IllegalArgumentException("Fictional staff values required");
  tx.executeWithoutResult(status->{
   LocalDemoSafety.requireDatabase(jdbc);
   var colleges=jdbc.query("SELECT id FROM colleges WHERE code=?",(rs,n)->rs.getObject(1,UUID.class),code);
   if(colleges.size()!=1) throw new IllegalStateException("Existing fictional college required");
   UUID college=colleges.getFirst(),id=UUID.randomUUID();LocalDemoSafety.requireCollege(jdbc,college);
   jdbc.update("INSERT INTO staff_accounts(id,college_id,email,display_name,status) VALUES(?,?,?,?,'PENDING')",id,college,email,name);
   jdbc.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'TRANSPORT_ADMIN')",UUID.randomUUID(),college,id);
   jdbc.update("INSERT INTO staff_access_events(id,college_id,staff_id,event_type,source) VALUES(?,?,?,'ACCOUNT_CREATED','LOCAL_SYSTEM')",UUID.randomUUID(),college,id);
   try { tokens.issue(college,id,email,true); } catch(java.io.IOException e){throw new IllegalStateException("Local delivery failed",e);}
  });
 }
 private String required(String key){String v=env.getProperty(key);if(v==null||v.isBlank())throw new IllegalArgumentException("Missing "+key);return v;}
}
