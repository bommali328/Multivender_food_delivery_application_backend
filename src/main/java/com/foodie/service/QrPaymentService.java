package com.foodie.service;

import com.foodie.model.Order;
import com.foodie.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

@Service
public class QrPaymentService {

    private final OrderRepository orderRepository;

    public QrPaymentService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional
    public Map<String, Object> submitUtr(Long id, String rawUtr) {
        if (rawUtr == null) {
            throw new IllegalArgumentException("UTR number is required");
        }
        String utr = rawUtr.trim();

        if (!utr.matches("^[A-Za-z0-9]{12}$")) {
            throw new IllegalArgumentException("Enter a valid 12-character UTR / UPI Ref number");
        }

        if (orderRepository.existsByUtrNumber(utr)) {
            throw new IllegalStateException("This UTR number has already been used");
        }

        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + id));

        order.setPaymentMethod("STATIC_QR");
        order.setUtrNumber(utr);
        order.setTransactionId(utr);
        order.setUtrSubmittedAt(LocalDateTime.now());
        order.setPaymentStatus("PENDING_VERIFICATION");
        orderRepository.save(order);

        return Map.of(
                "id", order.getId(),
                "orderId", order.getOrderId() != null ? order.getOrderId() : String.valueOf(order.getId()),
                "paymentStatus", "PENDING_VERIFICATION",
                "message", "UTR submitted. Payment verification is in progress."
        );
    }

    @Transactional
    public Map<String, Object> approvePayment(Long id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + id));

        order.setPaymentStatus("PAID");
        order.setStatus("CONFIRMED");
        orderRepository.save(order);

        return Map.of(
                "id", order.getId(),
                "paymentStatus", "PAID",
                "status", "CONFIRMED",
                "message", "Payment verified and approved."
        );
    }
}