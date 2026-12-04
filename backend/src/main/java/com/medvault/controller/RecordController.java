package com.medvault.controller;

import com.medvault.entity.AppUser;
import com.medvault.entity.MedicalRecord;
import com.medvault.repository.AppUserRepository;
import com.medvault.service.CredentialGeneratorService;
import com.medvault.service.MailService;
import com.medvault.service.MedicalRecordService;
import com.medvault.service.SmsService;
import com.medvault.service.TokenService;
import com.medvault.service.TokenService.Session;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RecordController {

    private final MedicalRecordService recordService;
    private final AppUserRepository userRepository;
    private final TokenService tokenService;
    private final MailService mailService;
    private final SmsService smsService;
    private final CredentialGeneratorService credentialGenerator;
    private final PasswordEncoder passwordEncoder;

    public RecordController(MedicalRecordService recordService,
                            AppUserRepository userRepository,
                            TokenService tokenService,
                            MailService mailService,
                            SmsService smsService,
                            CredentialGeneratorService credentialGenerator,
                            PasswordEncoder passwordEncoder) {
        this.recordService = recordService;
        this.userRepository = userRepository;
        this.tokenService = tokenService;
        this.mailService = mailService;
        this.smsService = smsService;
        this.credentialGenerator = credentialGenerator;
        this.passwordEncoder = passwordEncoder;
    }

    private Session requireSession(String authHeader) {
        Session s = tokenService.validate(authHeader);
        if (s == null) throw new SecurityException("Not authenticated");
        return s;
    }

    // --- Patient Profile ---

    @GetMapping("/patient/profile")
    public ResponseEntity<?> getProfile(@RequestHeader("Authorization") String auth) {
        Session s = requireSession(auth);
        AppUser user = userRepository.findByUsername(s.username()).orElse(null);
        if (user == null) return ResponseEntity.status(404).body("User not found");
        return ResponseEntity.ok(user);
    }

    @PutMapping("/patient/profile")
    public ResponseEntity<?> updateProfile(@RequestHeader("Authorization") String auth, @RequestBody Map<String, Object> body) {
        Session s = requireSession(auth);
        AppUser user = userRepository.findByUsername(s.username()).orElse(null);
        if (user == null) return ResponseEntity.status(404).body("User not found");

        if (body.containsKey("bloodGroup")) user.setBloodGroup((String) body.get("bloodGroup"));
        if (body.containsKey("allergies")) user.setAllergies((String) body.get("allergies"));
        if (body.containsKey("chronicConditions")) user.setChronicConditions((String) body.get("chronicConditions"));
        if (body.containsKey("emergencyContact")) user.setEmergencyContact((String) body.get("emergencyContact"));
        if (body.containsKey("age") && body.get("age") != null) user.setAge(Integer.parseInt(body.get("age").toString()));
        if (body.containsKey("weight") && body.get("weight") != null) user.setWeight(Double.parseDouble(body.get("weight").toString()));

        AppUser saved = userRepository.save(user);
        mailService.sendUpdateEmail(
                saved.getEmail(),
                "SecureMedChain — Health Profile Updated",
                "Hello " + saved.getFullName() + ",\n\nYour SecureMedChain emergency & health profile has been updated.\n\nBlood Group: " + saved.getBloodGroup() + "\nAllergies: " + saved.getAllergies() + "\n\n— SecureMedChain"
        );
        return ResponseEntity.ok(saved);
    }

    // --- Patient: view own records, upload a new one ---

    @GetMapping("/patient/records")
    public ResponseEntity<?> myRecords(@RequestHeader("Authorization") String auth) {
        Session s = requireSession(auth);
        return ResponseEntity.ok(recordService.forPatient(s.username()));
    }

    @PostMapping("/patient/records")
    public ResponseEntity<?> uploadRecord(@RequestHeader("Authorization") String auth, @RequestBody Map<String, String> body) {
        Session s = requireSession(auth);
        String doctorUsername = body.getOrDefault("doctorUsername", "doctor1");
        MedicalRecord record = recordService.createRecord(
                s.username(),
                doctorUsername,
                body.get("diagnosis"),
                body.get("prescription"),
                body.get("attachmentData"),
                body.get("attachmentName"),
                body.get("attachmentType"),
                body.get("status")
        );
        userRepository.findByUsername(s.username()).ifPresent(u ->
            mailService.sendUpdateEmail(
                u.getEmail(),
                "SecureMedChain — New Medical Record Anchored",
                "Hello " + u.getFullName() + ",\n\nA new medical record has been added to your SHA-256 blockchain vault.\n\nDiagnosis: " + record.getDiagnosis() + "\nDoctor: " + record.getDoctorUsername() + "\nStatus: " + record.getStatus() + "\n\n— SecureMedChain"
            )
        );
        return ResponseEntity.ok(record);
    }

    // --- Doctor: view panel records, add/update a diagnosis note ---

    @GetMapping("/doctor/records")
    public ResponseEntity<?> doctorRecords(@RequestHeader("Authorization") String auth) {
        Session s = requireSession(auth);
        return ResponseEntity.ok(recordService.forDoctor(s.username()));
    }

    @GetMapping("/doctor/patients")
    public ResponseEntity<?> patients(@RequestHeader("Authorization") String auth) {
        requireSession(auth);
        List<AppUser> patients = userRepository.findByRoleIgnoreCase("Patient");
        return ResponseEntity.ok(patients);
    }

    @PutMapping("/doctor/records/{id}")
    public ResponseEntity<?> updateDiagnosis(@RequestHeader("Authorization") String auth,
                                              @PathVariable Long id,
                                              @RequestBody Map<String, String> body) {
        requireSession(auth);
        MedicalRecord updated = recordService.updateRecord(
                id,
                body.get("diagnosis"),
                body.get("prescription"),
                body.get("attachmentData"),
                body.get("attachmentName"),
                body.get("attachmentType"),
                body.get("status")
        );
        userRepository.findByUsername(updated.getPatientUsername()).ifPresent(u ->
            mailService.sendUpdateEmail(
                u.getEmail(),
                "SecureMedChain — Clinical Record & Prescription Updated",
                "Hello " + u.getFullName() + ",\n\nYour clinical record (#" + updated.getId() + ") was updated by Dr. " + updated.getDoctorUsername() + ".\n\nDiagnosis: " + updated.getDiagnosis() + "\nPrescription: " + updated.getPrescription() + "\nStatus: " + updated.getStatus() + "\n\n— SecureMedChain"
            )
        );
        return ResponseEntity.ok(updated);
    }

    // --- Admin: view everything, verify chain integrity ---

    @GetMapping("/admin/records")
    public ResponseEntity<?> allRecords(@RequestHeader("Authorization") String auth) {
        requireSession(auth);
        return ResponseEntity.ok(recordService.all());
    }

    @GetMapping("/admin/users")
    public ResponseEntity<?> allUsers(@RequestHeader("Authorization") String auth) {
        requireSession(auth);
        return ResponseEntity.ok(userRepository.findAll());
    }

    @GetMapping("/admin/chain/verify")
    public ResponseEntity<?> verifyChain(@RequestHeader("Authorization") String auth) {
        requireSession(auth);
        return ResponseEntity.ok(Map.of("valid", recordService.verifyChainIntegrity()));
    }

    @PostMapping("/admin/users/{username}/verify")
    public ResponseEntity<?> verifyAndApproveUser(@RequestHeader("Authorization") String auth,
                                                  @PathVariable String username) {
        requireSession(auth);
        AppUser user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return ResponseEntity.status(404).body(Map.of("message", "User not found."));
        }

        String plainPassword = credentialGenerator.generatePassword();
        user.setPasswordHash(passwordEncoder.encode(plainPassword));
        user.setIssuedPassword(plainPassword);
        user.setActive(true);
        userRepository.save(user);

        // 1. Send generated Login ID & Password to the user via Email & SMS
        mailService.sendCredentialsEmail(user.getEmail(), user.getUsername(), plainPassword, user.getTxnId());
        try {
            smsService.sendOtpSms(user.getMobile(),
                    "SecureMedChain Approved! Login ID: " + user.getUsername() + " | Password: " + plainPassword);
        } catch (Exception ignored) {}

        // 2. Send a copy of generated Login ID & Password to Omkar (Admin) via SMS & Email
        String adminMobile = "8766988123";
        String adminEmail = "dhekaneomkar912@gmail.com";
        mailService.sendUpdateEmail(
                adminEmail,
                "SecureMedChain — User Verified & Credentials Generated (" + user.getUsername() + ")",
                "Hello Omkar (Admin),\n\nYou have verified and approved the following user:\n\n" +
                "Full Name : " + user.getFullName() + "\n" +
                "Role      : " + user.getRole() + "\n" +
                "Mobile    : " + user.getMobile() + "\n" +
                "Email     : " + user.getEmail() + "\n" +
                "Fee Status: " + (user.isFeePaid() ? "Fee Paid (₹150) ✓ (" + user.getTxnId() + ")" : "Staff / Waived") + "\n\n" +
                "Generated Credentials:\n" +
                "Login ID  : " + user.getUsername() + "\n" +
                "Password  : " + plainPassword + "\n\n" +
                "Credentials have been dispatched via SMS & Email.\n\n— SecureMedChain"
        );
        try {
            smsService.sendOtpSms(adminMobile,
                    "Verified " + user.getRole() + " " + user.getFullName() + ". ID: " + user.getUsername() + " Pass: " + plainPassword);
        } catch (Exception ignored) {}

        return ResponseEntity.ok(Map.of(
                "message", "User verified! Login ID & Password generated and sent via SMS & Email to user and Omkar.",
                "username", user.getUsername(),
                "password", plainPassword,
                "role", user.getRole(),
                "fullName", user.getFullName()
        ));
    }

    @PostMapping("/admin/users/{username}/reset-password")
    public ResponseEntity<?> resetUserPassword(@RequestHeader("Authorization") String auth,
                                               @PathVariable String username) {
        requireSession(auth);
        AppUser user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return ResponseEntity.status(404).body(Map.of("message", "User not found."));
        }
        String plainPassword = credentialGenerator.generatePassword();
        user.setPasswordHash(passwordEncoder.encode(plainPassword));
        user.setIssuedPassword(plainPassword);
        user.setActive(true);
        userRepository.save(user);

        mailService.sendCredentialsEmail(user.getEmail(), user.getUsername(), plainPassword, user.getTxnId());
        try {
            smsService.sendOtpSms(user.getMobile(),
                    "SecureMedChain Password Reset! Login ID: " + user.getUsername() + " | New Password: " + plainPassword);
        } catch (Exception ignored) {}

        mailService.sendUpdateEmail(
                "dhekaneomkar912@gmail.com",
                "SecureMedChain — Password Reset (" + user.getUsername() + ")",
                "Hello Omkar (Admin),\n\nCredentials regenerated for " + user.getFullName() + " (" + user.getRole() + "):\n" +
                "Login ID : " + user.getUsername() + "\nPassword : " + plainPassword + "\n\n— SecureMedChain"
        );
        try {
            smsService.sendOtpSms("8766988123",
                    "Reset " + user.getUsername() + " | Pass: " + plainPassword);
        } catch (Exception ignored) {}

        return ResponseEntity.ok(Map.of(
                "message", "New password generated & sent via SMS & Email.",
                "username", user.getUsername(),
                "password", plainPassword
        ));
    }

    @DeleteMapping("/admin/users/{username}")
    public ResponseEntity<?> deleteUser(@RequestHeader("Authorization") String auth,
                                        @PathVariable String username) {
        Session s = requireSession(auth);
        if (s.username().equalsIgnoreCase(username)) {
            return ResponseEntity.status(400).body(Map.of("message", "Cannot delete currently logged-in admin."));
        }
        AppUser user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return ResponseEntity.status(404).body(Map.of("message", "User not found."));
        }
        userRepository.delete(user);
        return ResponseEntity.ok(Map.of("message", "User removed successfully.", "username", username));
    }
}
