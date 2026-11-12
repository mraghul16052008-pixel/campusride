package com.campusride.students;

import com.campusride.identity.PrincipalState;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/students/me")
public class StudentController {
    private final StudentTransportService service;
    public StudentController(StudentTransportService service) { this.service=service; }
    private PrincipalState principal(Authentication authentication) { return (PrincipalState) authentication.getPrincipal(); }
    @GetMapping public StudentTransportService.Profile profile(Authentication authentication) { return service.profile(principal(authentication).userId()); }
    @GetMapping("/assignments") public StudentTransportService.Assignments assignments(Authentication authentication) { return service.assignments(principal(authentication).userId()); }
    @GetMapping("/route") public StudentTransportService.Route route(Authentication authentication,@RequestParam String direction) {
        String selected=direction.toUpperCase(Locale.ROOT);
        if (!selected.equals("INBOUND") && !selected.equals("OUTBOUND")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var result=service.assignments(principal(authentication).userId());
        var assignment=selected.equals("INBOUND")?result.inbound():result.outbound();
        if (assignment==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return assignment.route();
    }
}
