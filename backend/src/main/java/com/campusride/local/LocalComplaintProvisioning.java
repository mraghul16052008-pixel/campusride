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
public class LocalComplaintProvisioning implements ApplicationRunner {
 private final JdbcTemplate jdbc;private final TransactionTemplate tx;
 public LocalComplaintProvisioning(JdbcTemplate jdbc,TransactionTemplate tx,LocalOutbox guarded){this.jdbc=jdbc;this.tx=tx;}
 @Override public void run(ApplicationArguments args){
  if(!args.containsOption("campusride.provision-complaint-event"))return;
  String email=required("CAMPUSRIDE_DEMO_EMAIL").toLowerCase(Locale.ROOT),reference=required("CAMPUSRIDE_DEMO_COMPLAINT_REFERENCE"),kind=required("CAMPUSRIDE_DEMO_COMPLAINT_ACTION").toUpperCase(Locale.ROOT),key=required("CAMPUSRIDE_DEMO_COMPLAINT_KEY");
  if(!email.endsWith(".test")||!Set.of("REPLY","IN_PROGRESS","RESOLVED","CLOSED").contains(kind)||key.length()>120)throw new IllegalArgumentException("Invalid fictional event settings");
  tx.executeWithoutResult(t->{
   String db=jdbc.queryForObject("SELECT current_database()",String.class);if(db==null||!db.startsWith("campusride_demo_"))throw new IllegalStateException("Dedicated fictional database required");
   var rows=jdbc.query("SELECT c.college_id,c.id,col.code FROM student_complaints c JOIN student_profiles s ON s.id=c.student_profile_id AND s.college_id=c.college_id JOIN users u ON u.id=s.user_id AND u.college_id=s.college_id JOIN colleges col ON col.id=c.college_id WHERE u.email=? AND c.reference=? AND u.status='ACTIVE' AND s.eligibility='APPROVED' AND col.status='ACTIVE' FOR NO KEY UPDATE OF c",(rs,n)->new Row(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3)),email,reference);
   if(rows.size()!=1||!rows.getFirst().code().startsWith("FICTIONAL"))throw new IllegalStateException("Fictional complaint required");Row r=rows.getFirst();
   if(!Boolean.FALSE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM users WHERE college_id=? AND email NOT LIKE '%.test')",Boolean.class,r.college())))throw new IllegalStateException("Fictional accounts required");
   var prior=jdbc.query("SELECT event_type,status FROM complaint_events WHERE college_id=? AND complaint_id=? AND source_key=?",(rs,n)->new String[]{rs.getString(1),rs.getString(2)},r.college(),r.id(),key);
   String type=kind.equals("REPLY")?"REPLY":"STATUS",target=kind.equals("REPLY")?null:kind;
   if(!prior.isEmpty()){if(!prior.getFirst()[0].equals(type)||!java.util.Objects.equals(prior.getFirst()[1],target))throw new IllegalArgumentException("Event key conflict");return;}
   int seq=jdbc.queryForObject("SELECT COALESCE(max(sequence),0)+1 FROM complaint_events WHERE college_id=? AND complaint_id=?",Integer.class,r.college(),r.id());
   jdbc.update("INSERT INTO complaint_events(id,college_id,complaint_id,sequence,event_type,status,message,origin,source_key) VALUES(?,?,?,?,?,?,?,'LOCAL_DEMO',?)",UUID.randomUUID(),r.college(),r.id(),seq,type,target,kind.equals("REPLY")?"Fictional local response from the college transport office.":null,key);
  });
 }
 private record Row(UUID college,UUID id,String code) {}
 private static String required(String name){String v=System.getenv(name);if(v==null||v.isBlank())throw new IllegalArgumentException("Missing "+name);return v.strip();}
}
