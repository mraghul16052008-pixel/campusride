package com.campusride.students;

import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentTransportService {
    private final JdbcTemplate jdbc;
    private final Clock clock = Clock.systemUTC();
    public StudentTransportService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public record Profile(String name, String studentNumber, String collegeName) {}
    public record Bus(String code,String name,String status,int capacity) {}
    public record Stop(String code,String name,int order) {}
    public record Route(String code,String name,List<Stop> stops) {}
    public record Assignment(String direction, Bus bus, Route route, Stop boardingStop, Stop alightingStop, LocalDate validFrom, LocalDate validThrough) {}
    public record Assignments(LocalDate serviceDate,String timezone,Assignment inbound,Assignment outbound) {}
    private record Context(UUID profileId,UUID collegeId,String timezone,Profile profile) {}
    private record Raw(UUID routeId,String direction,Bus bus,String routeCode,String routeName,Stop boarding,Stop alighting,LocalDate from,LocalDate through) {}
    private Context context(UUID userId) {
        return jdbc.query("""
            SELECT s.id,s.college_id,c.timezone,s.display_name,s.student_number,c.name AS college_name
            FROM student_profiles s JOIN colleges c ON c.id=s.college_id
            WHERE s.user_id=? AND s.eligibility='APPROVED' AND c.status='ACTIVE'
            """,(rs,n)->new Context(rs.getObject("id",UUID.class),rs.getObject("college_id",UUID.class),rs.getString("timezone"),new Profile(rs.getString("display_name"),rs.getString("student_number"),rs.getString("college_name"))),userId)
            .stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
    public Profile profile(UUID userId) { return context(userId).profile(); }
    private LocalDate serviceDate(String zone) {
        if (zone==null || !ZoneId.getAvailableZoneIds().contains(zone)) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"College time zone is not configured");
        return LocalDate.now(clock.withZone(ZoneId.of(zone)));
    }
    public Assignments assignments(UUID userId) {
        Context ctx=context(userId); LocalDate date=serviceDate(ctx.timezone());
        var rows=jdbc.query("""
            SELECT a.route_id,a.direction,a.valid_from,a.valid_through,
                   b.code bus_code,b.display_name bus_name,b.status bus_status,b.capacity,
                   r.code route_code,r.name route_name,
                   bs.code board_code,bs.name board_name,br.stop_order board_order,
                   als.code alight_code,als.name alight_name,ar.stop_order alight_order
            FROM student_bus_assignments a
            JOIN buses b ON b.college_id=a.college_id AND b.id=a.bus_id
            JOIN routes r ON r.college_id=a.college_id AND r.id=a.route_id
            JOIN route_stops br ON br.college_id=a.college_id AND br.route_id=a.route_id AND br.id=a.boarding_route_stop_id
            JOIN stops bs ON bs.college_id=br.college_id AND bs.id=br.stop_id
            JOIN route_stops ar ON ar.college_id=a.college_id AND ar.route_id=a.route_id AND ar.id=a.alighting_route_stop_id
            JOIN stops als ON als.college_id=ar.college_id AND als.id=ar.stop_id
            WHERE a.college_id=? AND a.student_profile_id=? AND a.cancelled_at IS NULL AND a.valid_from<=? AND (a.valid_through IS NULL OR a.valid_through>=?)
            """,(rs,n)->new Raw(rs.getObject("route_id",UUID.class),rs.getString("direction"),new Bus(rs.getString("bus_code"),rs.getString("bus_name"),rs.getString("bus_status"),rs.getInt("capacity")),rs.getString("route_code"),rs.getString("route_name"),new Stop(rs.getString("board_code"),rs.getString("board_name"),rs.getInt("board_order")),new Stop(rs.getString("alight_code"),rs.getString("alight_name"),rs.getInt("alight_order")),rs.getDate("valid_from").toLocalDate(),rs.getDate("valid_through")==null?null:rs.getDate("valid_through").toLocalDate()),ctx.collegeId(),ctx.profileId(),Date.valueOf(date),Date.valueOf(date));
        Assignment inbound=null,outbound=null;
        for (Raw row:rows) {
            List<Stop> stops=jdbc.query("SELECT s.code,s.name,rs.stop_order FROM route_stops rs JOIN stops s ON s.college_id=rs.college_id AND s.id=rs.stop_id WHERE rs.college_id=? AND rs.route_id=? ORDER BY rs.stop_order",(rs,n)->new Stop(rs.getString("code"),rs.getString("name"),rs.getInt("stop_order")),ctx.collegeId(),row.routeId());
            var assignment=new Assignment(row.direction(),row.bus(),new Route(row.routeCode(),row.routeName(),stops),row.boarding(),row.alighting(),row.from(),row.through());
            if (row.direction().equals("INBOUND")) inbound=assignment; else outbound=assignment;
        }
        return new Assignments(date,ctx.timezone(),inbound,outbound);
    }
}
