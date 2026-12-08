package com.example.platform.appointment.web;

import com.example.platform.appointment.service.AppointmentService;
import com.example.platform.appointment.service.BookAppointmentCommand;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/appointments")
public class AppointmentController {

    private final AppointmentService service;

    public AppointmentController(AppointmentService service) {
        this.service = service;
    }

    /** POST /appointments — book a new appointment; returns 201 + Location header */
    @PostMapping
    public ResponseEntity<AppointmentResponse> book(@Valid @RequestBody BookAppointmentRequest req) {
        var command = new BookAppointmentCommand(
                req.patientId(), req.doctorId(), req.slotStart(), req.feeCents());

        var saved = service.book(command);
        var response = AppointmentResponse.from(saved);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(saved.getId())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    /** GET /appointments/{id} — fetch by ID */
    @GetMapping("/{id}")
    public AppointmentResponse get(@PathVariable UUID id) {
        return AppointmentResponse.from(service.get(id));
    }

    /** DELETE /appointments/{id} — cancel; returns updated resource */
    @DeleteMapping("/{id}")
    public AppointmentResponse cancel(@PathVariable UUID id) {
        return AppointmentResponse.from(service.cancel(id));
    }
}
