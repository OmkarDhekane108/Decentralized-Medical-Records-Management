package com.medvault.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger("SecureMedChain.Mail");

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.from:noreply@securemedchain.io}")
    private String fromAddress;

    @Value("${spring.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${brevo.api-key:}")
    private String brevoApiKey;

    public void sendOtpEmail(String toEmail, String otp) {
        String subject = "SecureMedChain — Your OTP Code";
        String body =
            "Hello,\n\n" +
            "Your SecureMedChain verification OTP is:\n\n" +
            "   " + otp + "\n\n" +
            "This OTP is valid for 5 minutes. Do not share it with anyone.\n\n" +
            "— SecureMedChain Security Team";
        sendUpdateEmail(toEmail, subject, body);
    }

    public void sendCredentialsEmail(String toEmail, String username, String password) {
        sendCredentialsEmail(toEmail, username, password, "TXN-MED-150");
    }

    public void sendCredentialsEmail(String toEmail, String username, String password, String txnId) {
        String subject = "SecureMedChain — Registration & ₹150 Fee Receipt";
        String body =
            "Welcome to SecureMedChain!\n\n" +
            "Platform Status : Fee Paid (₹150) ✓ — Blockchain Lifetime Active\n" +
            "Transaction ID  : " + (txnId != null ? txnId : "TXN-MED-150") + "\n\n" +
            "Your account has been activated. Here are your login credentials:\n\n" +
            "   Username : " + username + "\n" +
            "   Password : " + password + "\n\n" +
            "Login at: https://omkardhekane108.github.io/Decentralized-Medical-Records-Management/login.html\n\n" +
            "— SecureMedChain Team";
        sendUpdateEmail(toEmail, subject, body);
    }

    /** Sends any account, record, prescription, or appointment update to the user's email asynchronously. */
    public void sendUpdateEmail(String toEmail, String subject, String body) {
        if (toEmail == null || toEmail.isBlank()) return;
        if (brevoApiKey != null && !brevoApiKey.isBlank()) {
            java.util.concurrent.CompletableFuture.runAsync(() -> sendViaBrevo(toEmail, subject, body));
            return;
        }
        if (mailEnabled && mailSender != null) {
            java.util.concurrent.CompletableFuture.runAsync(() -> {
                try {
                    SimpleMailMessage msg = new SimpleMailMessage();
                    msg.setFrom(fromAddress);
                    msg.setTo(toEmail);
                    msg.setSubject(subject);
                    msg.setText(body);
                    mailSender.send(msg);
                    log.info("[SecureMedChain.Mail] SMTP email dispatched ({}) to: {}", subject, mask(toEmail));
                } catch (Exception e) {
                    log.warn("[SecureMedChain.Mail] SMTP failed for {}: {}", mask(toEmail), e.getMessage());
                }
            });
        } else {
            log.info("[SecureMedChain.Mail] Mail not configured (set BREVO_API_KEY or MAIL_ENABLED=true). Skipped '{}' for {}", subject, mask(toEmail));
        }
    }

    private void sendViaBrevo(String toEmail, String subject, String body) {
        try {
            String json = String.format(
                "{\"sender\":{\"name\":\"SecureMedChain\",\"email\":\"%s\"},\"to\":[{\"email\":\"%s\"}],\"subject\":\"%s\",\"textContent\":\"%s\"}",
                escapeJson(fromAddress), escapeJson(toEmail), escapeJson(subject), escapeJson(body)
            );
            java.net.http.HttpClient client = java.net.http.HttpClient.newHttpClient();
            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create("https://api.brevo.com/v3/smtp/email"))
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .header("api-key", brevoApiKey)
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(json))
                    .build();
            java.net.http.HttpResponse<String> resp = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                log.info("[SecureMedChain.Mail] Brevo email dispatched ({}) to: {}", subject, mask(toEmail));
            } else {
                log.warn("[SecureMedChain.Mail] Brevo HTTP {}: {}", resp.statusCode(), resp.body());
            }
        } catch (Exception e) {
            log.warn("[SecureMedChain.Mail] Brevo failed for {}: {}", mask(toEmail), e.getMessage());
        }
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    private String mask(String s) {
        if (s == null || s.length() < 4) return "****";
        int at = s.indexOf('@');
        if (at > 1) return s.substring(0, 2) + "****" + s.substring(at);
        return s.substring(0, 2) + "****";
    }
}