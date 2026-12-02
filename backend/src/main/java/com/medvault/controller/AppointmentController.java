package com.medvault.controller;
import com.medvault.dto.AppointmentDtos.*;
import com.medvault.entity.Appointment;
import com.medvault.repository.AppUserRepository;
import com.medvault.service.AppointmentService;
import com.medvault.service.MailService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
    private final AppointmentService appointmentService;
    private final AppUserRepository userRepository;
    private final MailService mailService;
    public AppointmentController(AppointmentService appointmentService, AppUserRepository userRepository, MailService mailService) {
        this.appointmentService = appointmentService;
        this.userRepository = userRepository;
        this.mailService = mailService;
    }
    @PostMapping("/book")
    public ResponseEntity<?> book(@RequestBody BookRequest req) {
        if (req.patientUsername == null || req.patientUsername.isBlank()) {
            return ResponseEntity.status(400).body(new ErrorResponse("patientUsername is required."));
        }
        if (req.slotId == null) {
            return ResponseEntity.status(400).body(new ErrorResponse("slotId is required."));
        }
        try {
            Appointment appointment = appointmentService.book(req.patientUsername, req.slotId, req.reason);
            userRepository.findByUsername(req.patientUsername).ifPresent(u ->
                mailService.sendUpdateEmail(
                    u.getEmail(),
                    "SecureMedChain — Appointment Confirmed",
                    "Hello " + u.getFullName() + ",\n\nYour appointment (#" + appointment.getId() + ") has been confirmed.\nReason: " + (req.reason != null ? req.reason : "Consultation") + "\n\n— SecureMedChain"
                )
            );
            return ResponseEntity.ok(appointment);
        } catch (RuntimeException e) {
            return ResponseEntity.status(400).body(new ErrorResponse(e.getMessage()));
        }
    }
    @GetMapping("/patient/{username}")
    public ResponseEntity<List<Appointment>> getForPatient(@PathVariable String username) {
        return ResponseEntity.ok(appointmentService.getForPatient(username));
    }
    @PutMapping("/{id}/cancel")
    public ResponseEntity<?> cancel(@PathVariable Long id) {
        try {
            Appointment cancelled = appointmentService.cancel(id);
            userRepository.findByUsername(cancelled.getPatientUsername()).ifPresent(u ->
                mailService.sendUpdateEmail(
                    u.getEmail(),
                    "SecureMedChain — Appointment Cancelled",
                    "Hello " + u.getFullName() + ",\n\nYour appointment (#" + cancelled.getId() + ") has been cancelled.\n\n— SecureMedChain"
                )
            );
            return ResponseEntity.ok(cancelled);
        } catch (RuntimeException e) {
            return ResponseEntity.status(404).body(new ErrorResponse(e.getMessage()));
        }
    }
}
