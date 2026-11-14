package com.campusride.students;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class StudentScheduleService {
 private final StudentTransportService transport;
 private final JdbcTemplate jdbc;
 public StudentScheduleService(StudentTransportService transport, JdbcTemplate jdbc) { this.transport=transport; this.jdbc=jdbc; }
 public record TimedStop(String code,String name,int order,LocalTime plannedTime) {}
 public record DirectionSchedule(String state,String reason,StudentTransportService.Assignment assignment,List<TimedStop> stops) {}
 public record Schedules(LocalDate serviceDate,String timezone,DirectionSchedule inbound,DirectionSchedule outbound) {}
 private record ExceptionRow(UUID id,String kind,String reason) {}
 @org.springframework.transaction.annotation.Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
 public Schedules schedules(UUID userId) {
  var assignments=transport.assignments(userId);
  UUID college=jdbc.queryForObject("SELECT college_id FROM student_profiles WHERE user_id=? AND eligibility='APPROVED'",UUID.class,userId);
  return new Schedules(assignments.serviceDate(),assignments.timezone(),forAssignment(college,assignments.inbound(),assignments.serviceDate()),forAssignment(college,assignments.outbound(),assignments.serviceDate()));
 }
 private DirectionSchedule forAssignment(UUID college,StudentTransportService.Assignment assignment,LocalDate date) {
  if (assignment==null) return new DirectionSchedule("NO_ASSIGNMENT",null,null,List.of());
  UUID route=jdbc.queryForObject("SELECT id FROM routes WHERE college_id=? AND code=?",UUID.class,college,assignment.route().code());
  return resolve(college,route,assignment,date);
 }
 // Package-private for controlled-date integration tests; no date override is exposed through HTTP.
 DirectionSchedule resolve(UUID college,UUID route,StudentTransportService.Assignment assignment,LocalDate date) {
  Date day=Date.valueOf(date);
  var closure=jdbc.query("SELECT reason FROM college_service_closures WHERE college_id=? AND service_date=? AND status='PUBLISHED'",(rs,n)->new String[]{rs.getString(1)},college,day);
  if(!closure.isEmpty()) return new DirectionSchedule("CLOSED",closure.getFirst()[0],assignment,List.of());
  var exceptions=jdbc.query("SELECT id,kind,reason FROM transport_schedule_exceptions WHERE college_id=? AND route_id=? AND direction=? AND service_date=? AND status='PUBLISHED' AND (kind='CANCELLED' OR EXISTS(SELECT 1 FROM public.transport_schedules parent WHERE parent.college_id=transport_schedule_exceptions.college_id AND parent.id=transport_schedule_exceptions.schedule_id AND parent.route_id=transport_schedule_exceptions.route_id AND parent.direction=transport_schedule_exceptions.direction AND parent.status='PUBLISHED' AND parent.withdrawn_at IS NULL AND transport_schedule_exceptions.service_date>=parent.effective_from AND (parent.effective_through IS NULL OR transport_schedule_exceptions.service_date<=parent.effective_through))) ORDER BY CASE kind WHEN 'CANCELLED' THEN 0 ELSE 1 END",(rs,n)->new ExceptionRow(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3)),college,route,assignment.direction(),day);
  if(!exceptions.isEmpty()) {
   var exception=exceptions.getFirst();
   if(exception.kind().equals("CANCELLED")) return new DirectionSchedule("CANCELLED",exception.reason(),assignment,List.of());
   return new DirectionSchedule("SPECIAL",exception.reason(),assignment,times(college,route,exception.id(),true,assignment));
  }
  var schedules=jdbc.query("SELECT id FROM transport_schedules WHERE college_id=? AND route_id=? AND direction=? AND status='PUBLISHED' AND withdrawn_at IS NULL AND effective_from<=? AND (effective_through IS NULL OR effective_through>=?)",(rs,n)->rs.getObject(1,UUID.class),college,route,assignment.direction(),day,day);
  if(schedules.isEmpty()) return new DirectionSchedule("NO_SCHEDULE",null,assignment,List.of());
  UUID schedule=schedules.getFirst();
  Boolean service=jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM transport_schedule_days WHERE college_id=? AND schedule_id=? AND weekday=?)",Boolean.class,college,schedule,date.getDayOfWeek().getValue());
  if(!Boolean.TRUE.equals(service)) return new DirectionSchedule("NO_SERVICE",null,assignment,List.of());
  return new DirectionSchedule("PLANNED",null,assignment,times(college,route,schedule,false,assignment));
 }
 private List<TimedStop> times(UUID college,UUID route,UUID id,boolean special,StudentTransportService.Assignment assignment) {
  String sql=special ? "SELECT s.code,t.planned_time FROM transport_schedule_exception_stop_times t JOIN route_stops rs ON (rs.college_id,rs.route_id,rs.id)=(t.college_id,t.route_id,t.route_stop_id) JOIN stops s ON (s.college_id,s.id)=(rs.college_id,rs.stop_id) WHERE t.college_id=? AND t.route_id=? AND t.exception_id=?" : "SELECT s.code,t.planned_time FROM transport_schedule_stop_times t JOIN route_stops rs ON (rs.college_id,rs.route_id,rs.id)=(t.college_id,t.route_id,t.route_stop_id) JOIN stops s ON (s.college_id,s.id)=(rs.college_id,rs.stop_id) WHERE t.college_id=? AND t.route_id=? AND t.schedule_id=?";
  Map<String,LocalTime> times=jdbc.query(sql,(rs,n)->Map.entry(rs.getString(1),rs.getObject(2,LocalTime.class)),college,route,id).stream().collect(Collectors.toMap(Map.Entry::getKey,Map.Entry::getValue));
  return assignment.route().stops().stream().map(stop->new TimedStop(stop.code(),stop.name(),stop.order(),times.get(stop.code()))).toList();
 }
}
