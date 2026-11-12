package com.campusride.local;
import com.campusride.identity.LocalOutbox;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
@Component
@Profile("local")
public class LocalLostReportProvisioning implements ApplicationRunner {
 private final JdbcTemplate jdbc;private final TransactionTemplate tx;
 public LocalLostReportProvisioning(JdbcTemplate jdbc,TransactionTemplate tx,LocalOutbox guarded){this.jdbc=jdbc;this.tx=tx;}
 @Override public void run(ApplicationArguments args){
  if(!args.containsOption("campusride.provision-lost-status"))return;
  String email=required("CAMPUSRIDE_DEMO_EMAIL").toLowerCase(Locale.ROOT),reference=required("CAMPUSRIDE_DEMO_LOST_REFERENCE"),status=required("CAMPUSRIDE_DEMO_LOST_STATUS").toUpperCase(Locale.ROOT),key=required("CAMPUSRIDE_DEMO_LOST_KEY");
  if(!email.endsWith(".test")||!Set.of("UNDER_REVIEW","FOUND","CLOSED").contains(status)||key.length()>120)throw new IllegalArgumentException("Invalid fictional status settings");
  tx.executeWithoutResult(t->{
   String db=jdbc.queryForObject("SELECT current_database()",String.class);if(db==null||!db.startsWith("campusride_demo_"))throw new IllegalStateException("Dedicated fictional database required");
   var rows=jdbc.query("SELECT r.college_id,r.id,c.code FROM student_lost_reports r JOIN student_profiles s ON s.id=r.student_profile_id AND s.college_id=r.college_id JOIN users u ON u.id=s.user_id AND u.college_id=s.college_id JOIN colleges c ON c.id=r.college_id WHERE u.email=? AND r.reference=? AND u.status='ACTIVE' AND s.eligibility='APPROVED' AND c.status='ACTIVE' FOR NO KEY UPDATE OF r",(rs,n)->new Row(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3)),email,reference);
   if(rows.size()!=1||!rows.getFirst().code().startsWith("FICTIONAL"))throw new IllegalStateException("Fictional report required");Row row=rows.getFirst();
   if(!Boolean.FALSE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM users WHERE college_id=? AND email NOT LIKE '%.test')",Boolean.class,row.college())))throw new IllegalStateException("Fictional accounts required");
   var prior=jdbc.query("SELECT status FROM lost_report_events WHERE college_id=? AND report_id=? AND source_key=?",(rs,n)->rs.getString(1),row.college(),row.id(),key);
   if(!prior.isEmpty()){if(!prior.getFirst().equals(status))throw new IllegalArgumentException("Event key conflict");return;}
   int seq=jdbc.queryForObject("SELECT COALESCE(max(sequence),0)+1 FROM lost_report_events WHERE college_id=? AND report_id=?",Integer.class,row.college(),row.id());
   jdbc.update("INSERT INTO lost_report_events(id,college_id,report_id,sequence,status,origin,source_key) VALUES(?,?,?,?,?,'LOCAL_DEMO',?)",UUID.randomUUID(),row.college(),row.id(),seq,status,key);
  });
 }
 private record Row(UUID college,UUID id,String code){}
 private static String required(String name){String value=System.getenv(name);if(value==null||value.isBlank())throw new IllegalArgumentException("Missing "+name);return value.strip();}
}
