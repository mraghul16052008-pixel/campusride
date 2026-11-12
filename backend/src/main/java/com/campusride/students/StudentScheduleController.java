package com.campusride.students;
import com.campusride.identity.PrincipalState;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
@RestController
@RequestMapping("/api/v1/students/me")
public class StudentScheduleController {
 private final StudentScheduleService schedules;
 public StudentScheduleController(StudentScheduleService schedules) { this.schedules=schedules; }
 @GetMapping("/schedules") public StudentScheduleService.Schedules current(Authentication authentication) {
  return schedules.schedules(((PrincipalState)authentication.getPrincipal()).userId());
 }
}
