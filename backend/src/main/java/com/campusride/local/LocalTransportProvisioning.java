package com.campusride.local;

import com.campusride.identity.LocalOutbox;
import java.sql.Date;
import java.time.LocalDate;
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
public class LocalTransportProvisioning implements ApplicationRunner {
    private final JdbcTemplate jdbc; private final TransactionTemplate transactions; private final Environment env;
    // Requiring this guarded local-only bean enforces the existing local profile and loopback checks.
    public LocalTransportProvisioning(JdbcTemplate jdbc, TransactionTemplate transactions, LocalOutbox localOnly, Environment env) { this.jdbc=jdbc; this.transactions=transactions; this.env=env; }
    @Override public void run(ApplicationArguments args) {
        if (!args.containsOption("campusride.provision-transport")) return;
        String email=required("CAMPUSRIDE_DEMO_EMAIL").strip().toLowerCase(Locale.ROOT);
        String zone=required("CAMPUSRIDE_DEMO_TIMEZONE");
        if (!LocalDemoSafety.fictionalEmail(email) || !ZoneId.getAvailableZoneIds().contains(zone)) throw new IllegalArgumentException("A fictional .test account and valid IANA time zone are required");
        transactions.executeWithoutResult(tx -> {
            LocalDemoSafety.requireDatabase(jdbc);
            var students=jdbc.query("""
                SELECT s.id,s.college_id,c.timezone FROM student_profiles s JOIN users u ON u.id=s.user_id AND u.college_id=s.college_id
                JOIN colleges c ON c.id=s.college_id WHERE u.email=? AND s.eligibility='APPROVED' AND c.status='ACTIVE' AND u.status IN ('ACTIVE','PENDING')
                """,(rs,n)->new Student(rs.getObject("id",UUID.class),rs.getObject("college_id",UUID.class),rs.getString("timezone")),email);
            if (students.size()!=1) throw new IllegalArgumentException("No approved fictional student found");
            Student student=students.getFirst();
            LocalDemoSafety.requireCollege(jdbc,student.college());
            if(student.timezone()!=null && !student.timezone().equals(zone)) throw new IllegalArgumentException("College already has a different time zone");
            jdbc.update("UPDATE colleges SET timezone=? WHERE id=? AND timezone IS NULL",zone,student.college());
            String suffix=UUID.randomUUID().toString().substring(0,8);
            UUID bus=UUID.randomUUID();
            jdbc.update("INSERT INTO buses(id,college_id,code,display_name,capacity,status) VALUES(?,?,?,?,40,'ACTIVE')",bus,student.college(),"DEMO-"+suffix,"Fictional college bus");
            createDirection(student,bus,"INBOUND",zone,suffix);
            createDirection(student,bus,"OUTBOUND",zone,suffix);
        });
    }
    private void createDirection(Student student,UUID bus,String direction,String zone,String suffix) {
        UUID route=UUID.randomUUID(), firstStop=UUID.randomUUID(), lastStop=UUID.randomUUID(), firstRouteStop=UUID.randomUUID(), lastRouteStop=UUID.randomUUID();
        String label=direction.equals("INBOUND")?"Morning inbound":"Evening outbound";
        jdbc.update("INSERT INTO routes(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE')",route,student.college(),direction+"-"+suffix,label+" demonstration route");
        jdbc.update("INSERT INTO stops(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE')",firstStop,student.college(),direction+"-FIRST-"+suffix,"Fictional first stop");
        jdbc.update("INSERT INTO stops(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE')",lastStop,student.college(),direction+"-LAST-"+suffix,"Fictional final stop");
        jdbc.update("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,1),(?,?,?,?,2)",firstRouteStop,student.college(),route,firstStop,lastRouteStop,student.college(),route,lastStop);
        jdbc.update("""
            INSERT INTO student_bus_assignments(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from)
            VALUES(?,?,?,?,?,?,?,?,?)
            """,UUID.randomUUID(),student.college(),student.id(),bus,route,firstRouteStop,lastRouteStop,direction,Date.valueOf(LocalDate.now(ZoneId.of(zone))));
    }
    private record Student(UUID id,UUID college,String timezone) {}
    private String required(String name) {String value=env.getProperty(name);if(value==null||value.isBlank())throw new IllegalArgumentException("Missing "+name);return value;}
}
