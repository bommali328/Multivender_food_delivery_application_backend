package com.foodie.controller;

import com.foodie.model.Order;
import com.foodie.repository.OrderRepository;
import com.foodie.service.QrPaymentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/payments/qr")
@CrossOrigin(origins = "*")
public class QrPaymentController {

    private final QrPaymentService qrPaymentService;
    private final OrderRepository orderRepository;

    public QrPaymentController(QrPaymentService qrPaymentService, OrderRepository orderRepository) {
        this.qrPaymentService = qrPaymentService;
        this.orderRepository = orderRepository;
    }

    // 1. Customer submits 12-digit UTR after scanning static QR
    @PostMapping("/{orderId}/submit-utr")
    public ResponseEntity<?> submitUtr(
            @PathVariable Long orderId,
            @RequestBody Map<String, String> payload) {
        try {
            String utr = payload.get("utrNumber");
            return ResponseEntity.ok(qrPaymentService.submitUtr(orderId, utr));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // 2. Admin / Shop Owner fetches all orders pending UTR verification
    @GetMapping("/pending")
    public ResponseEntity<List<Order>> getPendingVerifications() {
        return ResponseEntity.ok(orderRepository.findByPaymentStatusOrderByUtrSubmittedAtDesc("PENDING_VERIFICATION"));
    }

    // 3. Admin / Shop Owner approves payment after checking bank/UPI credit
    @PostMapping("/{orderId}/approve")
    public ResponseEntity<?> approvePayment(@PathVariable Long orderId) {
        try {
            return ResponseEntity.ok(qrPaymentService.approvePayment(orderId));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // 4. Admin / Shop Owner rejects fake or mismatched UTR
    @PostMapping("/{orderId}/reject")
    public ResponseEntity<?> rejectPayment(@PathVariable Long orderId) {
        try {
            Order order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + orderId));
            order.setPaymentStatus("REJECTED");
            order.setUtrNumber(null);
            orderRepository.save(order);
            return ResponseEntity.ok(Map.of(
                    "id", order.getId(),
                    "paymentStatus", "REJECTED",
                    "message", "UTR rejected. Customer can submit a valid UTR."
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }
}