package com.foodie.service;

import com.foodie.model.OtpToken;
import com.foodie.repository.OtpRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Random;

@Service
public class OtpService {

    private final OtpRepository otpRepository;
    private final WhatsAppNotificationService whatsAppNotificationService;
    private final boolean whatsappEnabled;
    private final Random random = new Random();

    public OtpService(
            OtpRepository otpRepository,
            WhatsAppNotificationService whatsAppNotificationService,
            @Value("${whatsapp.enabled:false}") boolean whatsappEnabled) {
        this.otpRepository = otpRepository;
        this.whatsAppNotificationService = whatsAppNotificationService;
        this.whatsappEnabled = whatsappEnabled;
    }

    public String generateAndSaveOtp(String mobile) {
        return generateAndSaveOtp(mobile, false);
    }

    public String generateAndSaveAdminOtp(String mobile) {
        return generateAndSaveOtp(mobile, true);
    }

    // 4-డిజిట్ OTP ని జనరేట్ చేసి సేవ్ చేసే మెథడ్ (1000 - 9999)
    public String generateAndSaveOtp(String mobile, boolean isAdminOtp) {
        String normalizedMobile = normalizeMobile(mobile);
        String otp = String.valueOf(random.nextInt(9000) + 1000);
        LocalDateTime expiryTime = LocalDateTime.now().plusMinutes(5); // 5 నిమిషాల వాలిడిటీ

        OtpToken existing = otpRepository.findByMobile(normalizedMobile)
                .orElseGet(() -> otpRepository.findByMobile(mobile).orElse(null));

        if (existing != null) {
            existing.setMobile(normalizedMobile);
            existing.setOtp(otp);
            existing.setExpiryTime(expiryTime);
            otpRepository.save(existing);
        } else {
            OtpToken newToken = new OtpToken(normalizedMobile, otp, expiryTime);
            otpRepository.save(newToken);
        }

        if (whatsappEnabled) {
            if (isAdminOtp) {
                whatsAppNotificationService.sendAdminOtpToWhatsApp(normalizedMobile, otp);
            } else {
                whatsAppNotificationService.sendOtpToWhatsApp(normalizedMobile, otp, 0L);
            }
        } else {
            System.out.println("[WHATSAPP DISABLED - 131031 LOCK] 4-Digit OTP for " + normalizedMobile + " is: " + otp);
        }

        return otp;
    }

    // OTP ని వెరిఫై చేసే మెథడ్
    public boolean verifyOtp(String mobile, String enteredOtp) {
        String normalizedMobile = normalizeMobile(mobile);
        Optional<OtpToken> optionalOtp = otpRepository.findByMobile(normalizedMobile);
        if (optionalOtp.isEmpty()) {
            optionalOtp = otpRepository.findByMobile(mobile);
        }

        if (optionalOtp.isPresent()) {
            OtpToken otpToken = optionalOtp.get();
            if (otpToken.getOtp().equals(enteredOtp) && LocalDateTime.now().isBefore(otpToken.getExpiryTime())) {
                otpRepository.delete(otpToken); // ఒకసారి వాడాక OTP ని డిలీట్ చేయడం
                return true;
            }
        }
        return false;
    }

    private String normalizeMobile(String mobile) {
        String digits = mobile == null ? "" : mobile.replaceAll("[^0-9]", "");
        return digits.length() == 12 && digits.startsWith("91") ? digits.substring(2) : digits;
    }
}