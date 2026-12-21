package com.foodie.controller;

import com.foodie.model.User;
import com.foodie.repository.UserRepository;
import com.foodie.service.OtpService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class WhatsAppOtpController {

    private final OtpService otpService;
    private final UserRepository userRepository;

    public WhatsAppOtpController(OtpService otpService, UserRepository userRepository) {
        this.otpService = otpService;
        this.userRepository = userRepository;
    }

    // 1. WhatsApp OTP పంపడానికి API
    @PostMapping("/send-whatsapp-otp")
    public ResponseEntity<?> sendWhatsAppOtp(@RequestBody Map<String, String> payload) {
        String mobile = payload.get("mobile");
        if (mobile == null || mobile.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Mobile number is required"));
        }

        String normalizedMobile = normalizeTenDigitPhone(mobile);
        if (normalizedMobile.length() != 10) {
            return ResponseEntity.badRequest().body(Map.of("error", "Enter a valid 10-digit mobile number"));
        }

        otpService.generateAndSaveOtp(normalizedMobile);
        return ResponseEntity.ok(Map.of(
                "status", "SUCCESS",
                "message", "OTP sent to WhatsApp successfully!"
        ));
    }

    // 2. OTP వెరిఫై చేసి లాగిన్ అవ్వడానికి API
    @PostMapping("/verify-whatsapp-otp")
    public ResponseEntity<?> verifyWhatsAppOtp(@RequestBody Map<String, String> payload) {
        String mobile = payload.get("mobile");
        String enteredOtp = payload.get("otp");

        if (mobile == null || enteredOtp == null || enteredOtp.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Mobile and OTP are required"));
        }

        String normalizedMobile = normalizeTenDigitPhone(mobile);
        boolean isValid = otpService.verifyOtp(normalizedMobile, enteredOtp.trim());
        if (!isValid) {
            return ResponseEntity.status(400).body(Map.of("error", "Invalid or expired OTP!"));
        }

        User user = userRepository.findFirstByMobile(normalizedMobile);
        if (user == null) {
            user = new User();
            user.setMobile(normalizedMobile);
            user.setName("Foodie Customer");
            user.setRole("Customer");
            user.setActive(true);
            user = userRepository.save(user);
        }

        return ResponseEntity.ok(Map.of(
                "status", "SUCCESS",
                "message", "Login successful",
                "data", user
        ));
    }

    private String normalizeTenDigitPhone(String mobile) {
        String digits = mobile.replaceAll("[^0-9]", "");
        if (digits.length() == 12 && digits.startsWith("91")) {
            return digits.substring(2);
        }
        return digits;
    }
}