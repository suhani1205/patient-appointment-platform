package com.example.platform.billing.web;

import com.example.platform.billing.domain.InvoiceRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/invoices")
public class InvoiceController {

    private final InvoiceRepository repository;

    public InvoiceController(InvoiceRepository repository) {
        this.repository = repository;
    }

    /** GET /api/invoices?patientId={uuid} */
    @GetMapping
    public List<InvoiceResponse> getByPatient(@RequestParam UUID patientId) {
        return repository.findByPatientIdOrderByCreatedAtDesc(patientId)
                .stream().map(InvoiceResponse::from).toList();
    }

    /** GET /api/invoices/appointment/{appointmentId} */
    @GetMapping("/appointment/{appointmentId}")
    public ResponseEntity<InvoiceResponse> getByAppointment(@PathVariable UUID appointmentId) {
        return repository.findByAppointmentId(appointmentId)
                .map(InvoiceResponse::from)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
