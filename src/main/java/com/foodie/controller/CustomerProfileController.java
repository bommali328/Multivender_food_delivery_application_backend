package com.foodie.controller;

import com.foodie.model.User;
import com.foodie.repository.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class CustomerProfileController {

    private final UserRepository userRepository;

    public CustomerProfileController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    private String normalizeMobile10(String raw) {
        if (raw == null) return "";
        String digits = raw.replaceAll("\\D", "");
        return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
    }

    @RequestMapping(value = "/customer/profile", method = {
            RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT
    })
    public ResponseEntity<?> getCustomerProfile(
            @RequestParam(required = false) String mobile,
            @RequestHeader(value = "X-User-Mobile", required = false) String headerMobile,
            @RequestBody(required = false) Map<String, Object> reqBody
    ) {
        String raw = mobile;
        if ((raw == null || raw.isBlank()) && reqBody != null && reqBody.get("mobile") != null) {
            raw = String.valueOf(reqBody.get("mobile"));
        }
        if (raw == null || raw.isBlank()) {
            raw = headerMobile;
        }

        String norm = normalizeMobile10(raw);
        if (norm.length() != 10) {
            return ResponseEntity.badRequest().body(Map.of("error", "Valid 10-digit mobile is required"));
        }

        User u = userRepository.findFirstByMobile(norm);
        if (u == null) {
            u = userRepository.findFirstByMobile("+91" + norm);
        }
        if (u == null) {
            return ResponseEntity.status(404).body(Map.of("error", "Customer not found"));
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", u.getMobile());
        body.put("name", u.getName());
        body.put("mobile", norm);
        body.put("walletBalance", u.getWalletBalance());
        body.put("referralCode", u.getReferralCode());
        body.put("referredByCode", u.getReferredByCode());
        return ResponseEntity.ok(body);
    }


    @GetMapping("/scratch-cards/customer/{mobile}")
    public ResponseEntity<?> getCustomerScratchCards(@PathVariable String mobile) {
        String norm = normalizeMobile10(mobile);
        if (norm.length() != 10) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        return ResponseEntity.ok(Collections.emptyList());
    }
}
