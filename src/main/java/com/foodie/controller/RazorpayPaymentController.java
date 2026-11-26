package com.foodie.controller;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class RazorpayPaymentController {

    @Value("${RAZORPAY_KEY_ID}")
    private String keyId;

    @Value("${RAZORPAY_KEY_SECRET}")
    private String keySecret;

    @PostMapping({"/create-order", "/payments/create-order"})
    public ResponseEntity<?> createOrder(@RequestBody Map<String, Object> payload) {
        try {
            if (keyId == null || keyId.isBlank() || keySecret == null || keySecret.isBlank()) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "Razorpay credentials not configured"));
            }

            long amountPaise;
            if (payload.get("amountPaise") != null) {
                amountPaise = ((Number) payload.get("amountPaise")).longValue();
            } else if (payload.get("amount") != null) {
                double rawAmt = ((Number) payload.get("amount")).doubleValue();
                // Support callers passing paise (>= 100 integer) or INR rupees
                amountPaise = payload.containsKey("isRupees") && Boolean.TRUE.equals(payload.get("isRupees"))
                        ? Math.round(rawAmt * 100)
                        : Math.round(rawAmt);
            } else {
                return ResponseEntity.badRequest().body(Map.of("error", "Amount is required"));
            }

            if (amountPaise < 100) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Minimum amount is 100 paise (₹1.00)"));
            }

            String currency = payload.get("currency") != null ? payload.get("currency").toString() : "INR";
            String receipt = payload.get("receipt") != null
                    ? payload.get("receipt").toString()
                    : "rcpt_" + System.currentTimeMillis();

            RazorpayClient client = new RazorpayClient(keyId, keySecret);
            JSONObject orderRequest = new JSONObject();
            orderRequest.put("amount", amountPaise);
            orderRequest.put("currency", currency);
            orderRequest.put("receipt", receipt);

            Order order = client.orders.create(orderRequest);
            String orderId = order.get("id");

            return ResponseEntity.ok(Map.of(
                    "order_id", orderId,
                    "orderId", orderId,
                    "amount", order.get("amount"),
                    "amountPaise", order.get("amount"),
                    "currency", order.get("currency"),
                    "keyId", keyId
            ));
        } catch (RazorpayException ex) {
            String msg = ex.getMessage() != null ? ex.getMessage().toLowerCase() : "";
            if (msg.contains("authentication") || msg.contains("unauthorized") || msg.contains("key")) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "Razorpay authentication failed"));
            }
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to create Razorpay order: " + ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Server error while creating order"));
        }
    }

    @PostMapping({"/verify-payment", "/payments/verify"})
    public ResponseEntity<?> verifyPayment(@RequestBody Map<String, Object> body) {
        String orderId = str(body.get("razorpay_order_id"));
        String paymentId = str(body.get("razorpay_payment_id"));
        String signature = str(body.get("razorpay_signature"));

        if (orderId.isEmpty() || paymentId.isEmpty() || signature.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("verified", false, "error", "Missing razorpay_order_id, razorpay_payment_id, or razorpay_signature"));
        }

        try {
            String expectedSignature = hmacSha256(orderId + "|" + paymentId, keySecret);
            if (!constantTimeEquals(expectedSignature, signature)) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(Map.of("verified", false, "error", "Payment signature mismatch"));
            }

            return ResponseEntity.ok(Map.of(
                    "verified", true,
                    "status", "PAID",
                    "orderId", orderId,
                    "transactionId", paymentId
            ));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("verified", false, "error", "Signature verification error"));
        }
    }

    private String hmacSha256(String data, String secret) throws Exception {
        Mac sha256Hmac = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        sha256Hmac.init(secretKey);
        byte[] hashBytes = sha256Hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder hexString = new StringBuilder(2 * hashBytes.length);
        for (byte b : hashBytes) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) hexString.append('0');
            hexString.append(hex);
        }
        return hexString.toString();
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int result = 0;
        for (int i = 0; i < a.length(); i++) {
            result |= a.charAt(i) ^ b.charAt(i);
        }
        return result == 0;
    }

    private String str(Object val) {
        return val == null ? "" : val.toString().trim();
    }
}