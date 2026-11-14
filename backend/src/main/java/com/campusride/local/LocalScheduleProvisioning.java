package com.campusride.local;

import com.campusride.identity.LocalOutbox;
import java.sql.Date;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Profile("local")
public class LocalScheduleProvisioning implements ApplicationRunner {
 private final JdbcTemplate jdbc; private final TransactionTemplate transactions; private final Environment env;
 public LocalScheduleProvisioning(JdbcTemplate jdbc,TransactionTemplate transactions,LocalOutbox localOnly,Environment env) { this.jdbc=jdbc;this.transactions=transactions;this.env=env; }
 private record Row(UUID college,UUID route,UUID first,UUID last,String direction,String timezone) {}
 @Override public void run(ApplicationArguments args) {
  if (!args.containsOption("campusride.provision-schedule")) return;
  String email=env.getProperty("CAMPUSRIDE_DEMO_EMAIL"); String mode=env.getProperty("CAMPUSRIDE_DEMO_SCHEDULE_MODE","NORMAL").toUpperCase(Locale.ROOT);
  if(email==null || !LocalDemoSafety.fictionalEmail(email.toLowerCase(Locale.ROOT)) || !java.util.Set.of("NORMAL","CLOSURE","CANCELLED","SPECIAL").contains(mode)) throw new IllegalArgumentException("Fictional .test account and valid demonstration mode required");
  transactions.executeWithoutResult(tx->{
   LocalDemoSafety.requireDatabase(jdbc);
   var rows=jdbc.query("""
    SELECT a.college_id,a.route_id,a.boarding_route_stop_id,a.alighting_route_stop_id,a.direction,c.timezone
    FROM student_bus_assignments a JOIN student_profiles p ON p.id=a.student_profile_id AND p.college_id=a.college_id
    JOIN users u ON u.id=p.user_id AND u.college_id=p.college_id JOIN colleges c ON c.id=a.college_id
    JOIN buses b ON b.id=a.bus_id AND b.college_id=a.college_id
    JOIN routes r ON r.id=a.route_id AND r.college_id=a.college_id
    WHERE lower(u.email)=? AND p.eligibility='APPROVED' AND u.status='ACTIVE' AND c.status='ACTIVE'
      AND b.code LIKE 'DEMO-%' AND r.code LIKE a.direction || '-%'
      AND c.timezone IS NOT NULL AND a.cancelled_at IS NULL AND a.valid_from <= (now() AT TIME ZONE c.timezone)::date
      AND (a.valid_through IS NULL OR a.valid_through >= (now() AT TIME ZONE c.timezone)::date)
    """,(rs,n)->new Row(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getObject(3,UUID.class),rs.getObject(4,UUID.class),rs.getString(5),rs.getString(6)),email.toLowerCase(Locale.ROOT));
   if(rows.isEmpty()) throw new IllegalArgumentException("No current fictional assignments found");
   Row first=rows.getFirst(); LocalDemoSafety.requireCollege(jdbc,first.college()); if(!ZoneId.getAvailableZoneIds().contains(first.timezone())) throw new IllegalArgumentException("Invalid college time zone");
   LocalDate today=LocalDate.now(ZoneId.of(first.timezone()));
   for(Row row:rows) {
    UUID schedule=UUID.randomUUID(); jdbc.update("INSERT INTO transport_schedules(id,college_id,route_id,direction,effective_from) VALUES(?,?,?,?,?)",schedule,row.college(),row.route(),row.direction(),Date.valueOf(today));
    for(int weekday=1;weekday<=7;weekday++) jdbc.update("INSERT INTO transport_schedule_days VALUES(?,?,?)",row.college(),schedule,weekday);
    LocalTime start=row.direction().equals("INBOUND")?LocalTime.of(8,0):LocalTime.of(16,0);
    jdbc.update("INSERT INTO transport_schedule_stop_times VALUES(?,?,?,?,?),(?,?,?,?,?)",row.college(),row.route(),schedule,row.first(),Time.valueOf(start),row.college(),row.route(),schedule,row.last(),Time.valueOf(start.plusMinutes(30)));
    jdbc.update("UPDATE transport_schedules SET status='PUBLISHED' WHERE id=?",schedule);
    if(row.direction().equals("INBOUND") && (mode.equals("CANCELLED")||mode.equals("SPECIAL"))) {
     UUID exception=UUID.randomUUID(); jdbc.update("INSERT INTO transport_schedule_exceptions(id,college_id,route_id,direction,service_date,kind,schedule_id,reason) VALUES(?,?,?,?,?,?,?,?)",exception,row.college(),row.route(),row.direction(),Date.valueOf(today),mode,mode.equals("SPECIAL")?schedule:null,"Fictional local demonstration");
     if(mode.equals("SPECIAL")) jdbc.update("INSERT INTO transport_schedule_exception_stop_times VALUES(?,?,?,?,?),(?,?,?,?,?)",row.college(),row.route(),exception,row.first(),Time.valueOf(start.plusHours(1)),row.college(),row.route(),exception,row.last(),Time.valueOf(start.plusHours(1).plusMinutes(30)));
     jdbc.update("UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id=?",exception);
    }
   }
   if(mode.equals("CLOSURE")) { UUID id=UUID.randomUUID();jdbc.update("INSERT INTO college_service_closures(id,college_id,service_date,reason) VALUES(?,?,?,?)",id,first.college(),Date.valueOf(today),"Fictional college closure");jdbc.update("UPDATE college_service_closures SET status='PUBLISHED' WHERE id=?",id); }
  });
 }
}
