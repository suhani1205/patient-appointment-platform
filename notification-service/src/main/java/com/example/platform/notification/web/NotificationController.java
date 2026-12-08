package com.example.platform.notification.web;

import com.example.platform.notification.domain.NotificationRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/notifications")
public class NotificationController {

    private final NotificationRepository repository;

    public NotificationController(NotificationRepository repository) {
        this.repository = repository;
    }

    /** GET /api/notifications?patientId={uuid} */
    @GetMapping
    public List<NotificationResponse> getByPatient(@RequestParam UUID patientId) {
        return repository.findByPatientIdOrderBySentAtDesc(patientId)
                .stream()
                .map(NotificationResponse::from)
                .toList();
    }
}
