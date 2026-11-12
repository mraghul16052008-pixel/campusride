package com.campusride.system;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SystemStatusController {
    @GetMapping("/api/v1/system/status")
    public Status status() {
        return new Status("CampusRide", "UP");
    }

    record Status(String service, String status) {}
}
