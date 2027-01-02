package com.foodie.controller;

import com.foodie.model.UserWallet;
import com.foodie.service.WalletService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/wallet")
@CrossOrigin(origins = "*")
public class WalletController {

    @Autowired
    private WalletService walletService;

    private boolean isValidMobile(String mobile) {
        return mobile != null && mobile.trim().matches("^\\d{10}$");
    }

    // 1. మొబైల్ నంబర్ ద్వారా వాలెట్ వివరాలు పొందడానికి GET API
    @GetMapping("/{mobile}")
    public ResponseEntity<?> getWallet(@PathVariable String mobile) {
        String cleanMobile = mobile != null ? mobile.trim() : "";
        if (!isValidMobile(cleanMobile)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Valid 10-digit mobile number is required"));
        }

        try {
            UserWallet wallet = walletService.getWalletByMobile(cleanMobile);
            return ResponseEntity.ok(wallet);
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to fetch wallet details"));
        }
    }

    // 2. మనీ యాడ్ చేయడానికి లేదా డిడెక్ట్ చేయడానికి POST API
    @PostMapping("/update")
    public ResponseEntity<?> updateWallet(@RequestBody WalletRequest request) {
        if (request == null || !isValidMobile(request.getMobile())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Valid 10-digit mobile number is required"));
        }

        try {
            UserWallet updatedWallet = walletService.updateWallet(
                    request.getMobile().trim(),
                    request.getAmount(),
                    request.getTransactionDetails()
            );
            return ResponseEntity.ok(updatedWallet);
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to update wallet"));
        }
    }

    // 3. ఆర్డర్/చెల్లింపు కోసం వాలెట్ నుండి అమౌంట్ డిడెక్ట్ చేయడానికి POST API
    @PostMapping("/debit")
    public ResponseEntity<?> debitWallet(@RequestBody DebitRequest request) {
        if (request == null || !isValidMobile(request.getMobile())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Valid 10-digit mobile number is required"));
        }
        if (request.getAmount() <= 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Debit amount must be greater than zero"));
        }

        try {
            UserWallet updatedWallet = walletService.debitWallet(
                    request.getMobile().trim(),
                    request.getAmount(),
                    request.getReason(),
                    request.getReferenceId()
            );
            return ResponseEntity.ok(updatedWallet);
        } catch (IllegalStateException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to debit wallet"));
        }
    }

    public static class WalletRequest {
        private String mobile;
        private double amount;
        private String transactionDetails;

        public String getMobile() { return mobile; }
        public void setMobile(String mobile) { this.mobile = mobile; }

        public double getAmount() { return amount; }
        public void setAmount(double amount) { this.amount = amount; }

        public String getTransactionDetails() { return transactionDetails; }
        public void setTransactionDetails(String transactionDetails) { this.transactionDetails = transactionDetails; }
    }

    public static class DebitRequest {
        private String mobile;
        private double amount;
        private String reason;
        private String referenceId;

        public String getMobile() { return mobile; }
        public void setMobile(String mobile) { this.mobile = mobile; }

        public double getAmount() { return amount; }
        public void setAmount(double amount) { this.amount = amount; }

        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }

        public String getReferenceId() { return referenceId; }
        public void setReferenceId(String referenceId) { this.referenceId = referenceId; }
    }
}