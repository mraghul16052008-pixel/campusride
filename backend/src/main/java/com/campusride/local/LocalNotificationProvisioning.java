package com.campusride.local;

import com.campusride.identity.LocalOutbox;
import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Opt-in fictional data only; no HTTP publication interface exists. */
@Component
@Profile("local")
public class LocalNotificationProvisioning implements ApplicationRunner {
 private final JdbcTemplate jdbc; private final TransactionTemplate tx;
 public LocalNotificationProvisioning(JdbcTemplate jdbc,TransactionTemplate tx,LocalOutbox guardedLocalMode) { this.jdbc=jdbc;this.tx=tx; }
 @Override public void run(ApplicationArguments args) {
  if(!args.containsOption("campusride.provision-notice")) return;
  String email=required("CAMPUSRIDE_DEMO_EMAIL").toLowerCase(Locale.ROOT);
  String audience=required("CAMPUSRIDE_NOTICE_AUDIENCE").toUpperCase(Locale.ROOT);
  String key=required("CAMPUSRIDE_NOTICE_KEY");
  if(!email.endsWith(".test") || !java.util.Set.of("COLLEGE","ROUTE","STUDENT").contains(audience) || key.length()>120) throw new IllegalArgumentException("Invalid fictional notice settings");
  tx.executeWithoutResult(status->{
   String database=jdbc.queryForObject("SELECT current_database()",String.class);
   if(database==null || !database.startsWith("campusride_demo_")) throw new IllegalStateException("A dedicated campusride_demo_ database is required");
   var students=jdbc.query("SELECT s.college_id,s.id,c.code FROM student_profiles s JOIN users u ON u.id=s.user_id AND u.college_id=s.college_id JOIN colleges c ON c.id=s.college_id WHERE u.email=? AND u.status='ACTIVE' AND s.eligibility='APPROVED' AND c.status='ACTIVE'",(rs,n)->new Student(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3)),email);
   if(students.size()!=1 || !students.getFirst().code().startsWith("FICTIONAL")) throw new IllegalStateException("An active fictional college and student are required");
   Student s=students.getFirst();Boolean unsafe=jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM users WHERE college_id=? AND email NOT LIKE '%.test')",Boolean.class,s.college());
   if(!Boolean.FALSE.equals(unsafe)) throw new IllegalStateException("All college accounts must be fictional .test accounts");
   UUID route=null;
   if(audience.equals("ROUTE")) {
    var routes=jdbc.query("SELECT DISTINCT a.route_id FROM student_bus_assignments a JOIN colleges c ON c.id=a.college_id WHERE a.college_id=? AND a.student_profile_id=? AND a.cancelled_at IS NULL AND a.valid_from<=(now() AT TIME ZONE c.timezone)::date AND (a.valid_through IS NULL OR a.valid_through>=(now() AT TIME ZONE c.timezone)::date) ORDER BY a.route_id",(rs,n)->rs.getObject(1,UUID.class),s.college(),s.profile());
    if(routes.isEmpty()) throw new IllegalStateException("A current fictional route assignment is required");route=routes.getFirst();
   }
   UUID target=audience.equals("STUDENT")?s.profile():null;
   UUID id=UUID.randomUUID();
   int inserted=jdbc.update("INSERT INTO transport_notices(id,college_id,idempotency_key,title,message,audience,route_id,student_profile_id) VALUES(?,?,?,?,?,?,?,?) ON CONFLICT (college_id,idempotency_key) DO NOTHING",id,s.college(),key,"Fictional transport notice","This is a fictional local development announcement.",audience,route,target);
   if(inserted==0) {
    Boolean matches=jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM transport_notices WHERE college_id=? AND idempotency_key=? AND title=? AND message=? AND audience=? AND route_id IS NOT DISTINCT FROM ? AND student_profile_id IS NOT DISTINCT FROM ? AND status='PUBLISHED')",Boolean.class,s.college(),key,"Fictional transport notice","This is a fictional local development announcement.",audience,route,target);
    if(!Boolean.TRUE.equals(matches)) throw new IllegalStateException("Idempotency key already used for a different notice");
   } else jdbc.update("UPDATE transport_notices SET status='PUBLISHED' WHERE id=?",id);
  });
 }
 private record Student(UUID college,UUID profile,String code) {}
 private static String required(String key) { String value=System.getenv(key);if(value==null||value.isBlank()) throw new IllegalArgumentException("Missing "+key);return value.strip(); }
}
