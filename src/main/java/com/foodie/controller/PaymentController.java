package com.foodie.controller;

import com.foodie.model.Payment;
import com.foodie.model.User;
import com.foodie.repository.PaymentRepository;
import com.foodie.repository.UserRepository;
import com.foodie.service.PaymentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
@CrossOrigin(origins = "*")
public class PaymentController {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private UserRepository userRepository;

    @PostMapping("/process")
    public ResponseEntity<?> processPayment(@RequestBody Payment payment) {
        Payment savedPayment = paymentService.savePayment(payment);

        try {
            String normalizedMobile = normalizeMobile(payment.getCustomerMobile());
            double amount = payment.getTotalAmount();

            if (!normalizedMobile.isEmpty() && amount > 0) {
                User user = userRepository.findFirstByMobile(normalizedMobile);
                if (user != null) {
                    double currentWallet = user.getWalletBalance();
                    user.setWalletBalance(currentWallet + amount);
                    userRepository.save(user);
                }
            }
        } catch (Exception e) {
            System.err.println("Wallet balance update failed: " + e.getMessage());
        }

        return ResponseEntity.ok(savedPayment);
    }

    @GetMapping("/shop/{shopId}")
    public ResponseEntity<List<Payment>> getPaymentsByShop(@PathVariable Long shopId) {
        List<Payment> payments = paymentService.getPaymentsByShop(shopId);
        return ResponseEntity.ok(payments);
    }

    @GetMapping("/customer/{mobile}")
    public ResponseEntity<List<Payment>> getPaymentsByCustomer(@PathVariable String mobile) {
        String normalizedMobile = normalizeMobile(mobile);
        List<Payment> payments = paymentService.getPaymentsByCustomer(
                normalizedMobile.isEmpty() ? mobile : normalizedMobile
        );
        return ResponseEntity.ok(payments);
    }

    @GetMapping("/admin/all")
    public ResponseEntity<List<Payment>> getAllPaymentsForAdmin() {
        List<Payment> allPayments = paymentRepository.findAll();
        return ResponseEntity.ok(allPayments);
    }

    private String normalizeMobile(String rawMobile) {
        if (rawMobile == null) return "";
        String digitsOnly = rawMobile.replaceAll("\\D", "");
        if (digitsOnly.length() > 10) {
            digitsOnly = digitsOnly.substring(digitsOnly.length() - 10);
        }
        return digitsOnly.length() == 10 ? digitsOnly : "";
    }
}