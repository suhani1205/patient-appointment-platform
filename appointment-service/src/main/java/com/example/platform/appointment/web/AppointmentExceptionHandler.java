package com.example.platform.appointment.web;

import com.example.platform.appointment.service.exception.AppointmentNotFoundException;
import com.example.platform.appointment.service.exception.SlotUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;

/**
 * Translates domain exceptions to RFC 7807 ProblemDetail responses.
 *
 * <p>Validation errors (400) are handled automatically by the framework because
 * {@code spring.mvc.problemdetails.enabled=true} is set in application.yml.
 */
@RestControllerAdvice
public class AppointmentExceptionHandler extends ResponseEntityExceptionHandler {

    private static final URI NOT_FOUND_TYPE =
            URI.create("https://example.com/problems/appointment-not-found");
    private static final URI CONFLICT_TYPE =
            URI.create("https://example.com/problems/slot-already-booked");
    private static final URI OPTIMISTIC_LOCK_TYPE =
            URI.create("https://example.com/problems/concurrent-modification");

    @ExceptionHandler(AppointmentNotFoundException.class)
    ProblemDetail handleNotFound(AppointmentNotFoundException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        pd.setTitle("Appointment Not Found");
        pd.setType(NOT_FOUND_TYPE);
        return pd;
    }

    @ExceptionHandler(SlotUnavailableException.class)
    ProblemDetail handleConflict(SlotUnavailableException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        pd.setTitle("Slot Already Booked");
        pd.setType(CONFLICT_TYPE);
        return pd;
    }

    /** Concurrent cancel race — optimistic lock lost; ask the client to retry. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "The appointment was modified concurrently — please retry.");
        pd.setTitle("Concurrent Modification");
        pd.setType(OPTIMISTIC_LOCK_TYPE);
        return pd;
    }
}
