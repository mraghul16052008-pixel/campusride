package com.campusride.local;
import com.campusride.fees.FeeStatusRecordingService;
import com.campusride.identity.LocalOutbox;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
@Component
@Profile("local")
public class LocalFeeStatusProvisioning implements ApplicationRunner {
 private final JdbcTemplate jdbc;private final FeeStatusRecordingService service;
 public LocalFeeStatusProvisioning(JdbcTemplate jdbc,FeeStatusRecordingService service,LocalOutbox guarded) {this.jdbc=jdbc;this.service=service;}
 @Override public void run(ApplicationArguments args) {
  if(!args.containsOption("campusride.provision-fee-status"))return;
  String email=required("CAMPUSRIDE_DEMO_EMAIL").toLowerCase(Locale.ROOT),status=required("CAMPUSRIDE_DEMO_FEE_STATUS").toUpperCase(Locale.ROOT),key=required("CAMPUSRIDE_DEMO_FEE_KEY");
  if(!email.endsWith(".test")||!Set.of("PAID","PARTIALLY_PAID","UNPAID","NOT_AVAILABLE").contains(status))throw new IllegalArgumentException("Fictional account and valid status required");
  String db=jdbc.queryForObject("SELECT current_database()",String.class);
  if(db==null||!db.startsWith("campusride_demo_"))throw new IllegalStateException("Dedicated fictional database required");
  var rows=jdbc.query("SELECT s.college_id,s.id,c.code FROM student_profiles s JOIN users u ON u.id=s.user_id AND u.college_id=s.college_id JOIN colleges c ON c.id=s.college_id WHERE u.email=? AND u.status='ACTIVE' AND s.eligibility='APPROVED' AND c.status='ACTIVE'",(rs,n)->new Student(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3)),email);
  if(rows.size()!=1||!rows.getFirst().code().startsWith("FICTIONAL"))throw new IllegalStateException("Fictional college and student required");
  var s=rows.getFirst();if(!Boolean.FALSE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM users WHERE college_id=? AND email NOT LIKE '%.test')",Boolean.class,s.college())))throw new IllegalStateException("Fictional accounts required");
  String fee=status.equals("NOT_AVAILABLE")?null:"10000.00";String paid=switch(status){case "PAID"->"10000.00";case "PARTIALLY_PAID"->"4000.00";case "UNPAID"->"0.00";default->null;};
  String reason=System.getenv("CAMPUSRIDE_DEMO_FEE_REASON");
  service.record(new FeeStatusRecordingService.Input(s.college(),s.id(),"fictional-period","Fictional academic period",status,fee,paid,null,null,null,reason,"LOCAL",key));
 }
 private record Student(UUID college,UUID id,String code) {}
 private static String required(String name){String v=System.getenv(name);if(v==null||v.isBlank())throw new IllegalArgumentException("Missing "+name);return v.strip();}
}
