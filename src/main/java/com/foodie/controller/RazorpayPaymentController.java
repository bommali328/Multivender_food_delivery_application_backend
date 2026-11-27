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

    @Value("${RAZORPAY_KEY_ID:}")
    private String keyId;

    @Value("${RAZORPAY_KEY_SECRET:}")
    private String keySecret;

    @PostMapping({"/create-order", "/payments/create-order"})
    public ResponseEntity<?> createOrder(@RequestBody Map<String, Object> payload) {
        try {
            String cleanKeyId = keyId == null ? "" : keyId.trim();
            String cleanKeySecret = keySecret == null ? "" : keySecret.trim();

            if (cleanKeyId.isEmpty() || cleanKeySecret.isEmpty()) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "Razorpay credentials not configured on server"));
            }

            long amountPaise = extractAmountPaise(payload);
            if (amountPaise < 100) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Minimum amount is 100 paise (₹1.00)"));
            }

            String currency = payload.get("currency") != null && !payload.get("currency").toString().isBlank()
                    ? payload.get("currency").toString().trim()
                    : "INR";

            String receipt = payload.get("receipt") != null && !payload.get("receipt").toString().isBlank()
                    ? payload.get("receipt").toString().trim()
                    : "rcpt_" + System.currentTimeMillis();
            if (receipt.length() > 40) {
                receipt = receipt.substring(0, 40);
            }

            RazorpayClient client = new RazorpayClient(cleanKeyId, cleanKeySecret);
            JSONObject orderRequest = new JSONObject();
            orderRequest.put("amount", amountPaise);
            orderRequest.put("currency", currency);
            orderRequest.put("receipt", receipt);

            Order order = client.orders.create(orderRequest);
            JSONObject orderJson = order.toJson();

            String orderId = orderJson.optString("id", "");
            long respAmount = orderJson.optLong("amount", amountPaise);
            String respCurrency = orderJson.optString("currency", currency);

            if (orderId.isEmpty()) {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(Map.of("error", "Razorpay did not return an order id"));
            }

            return ResponseEntity.ok(Map.of(
                    "order_id", orderId,
                    "orderId", orderId,
                    "amount", respAmount,
                    "amountPaise", respAmount,
                    "currency", respCurrency,
                    "keyId", cleanKeyId
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (RazorpayException ex) {
            ex.printStackTrace();
            String msg = ex.getMessage() != null ? ex.getMessage().toLowerCase() : "";
            if (msg.contains("authentication") || msg.contains("unauthorized") || msg.contains("key")) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "Razorpay authentication failed"));
            }
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to create Razorpay order: " + ex.getMessage()));
        } catch (Exception ex) {
            ex.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Server error while creating order: " + ex.getMessage()));
        }
    }

    @PostMapping({"/verify-payment", "/payments/verify"})
    public ResponseEntity<?> verifyPayment(@RequestBody Map<String, Object> body) {
        String orderId = str(body.get("razorpay_order_id"));
        String paymentId = str(body.get("razorpay_payment_id"));
        String signature = str(body.get("razorpay_signature")).toLowerCase();

        if (orderId.isEmpty() || paymentId.isEmpty() || signature.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("verified", false, "error", "Missing razorpay_order_id, razorpay_payment_id, or razorpay_signature"));
        }

        String cleanKeySecret = keySecret == null ? "" : keySecret.trim();
        if (cleanKeySecret.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("verified", false, "error", "Razorpay secret not configured on server"));
        }

        try {
            String expectedSignature = hmacSha256(orderId + "|" + paymentId, cleanKeySecret);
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
            ex.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("verified", false, "error", "Signature verification error"));
        }
    }

    private long extractAmountPaise(Map<String, Object> payload) {
        if (payload == null) {
            throw new IllegalArgumentException("Request body is required");
        }
        if (payload.get("amountPaise") != null) {
            return parseLongNumber(payload.get("amountPaise"), "amountPaise");
        }
        if (payload.get("amount") != null) {
            double rawAmt = parseDoubleNumber(payload.get("amount"), "amount");
            boolean isRupees = payload.containsKey("isRupees") && Boolean.TRUE.equals(payload.get("isRupees"));
            return isRupees ? Math.round(rawAmt * 100) : Math.round(rawAmt);
        }
        throw new IllegalArgumentException("Amount is required");
    }

    private long parseLongNumber(Object val, String fieldName) {
        if (val instanceof Number) {
            return ((Number) val).longValue();
        }
        try {
            return Math.round(Double.parseDouble(val.toString().trim()));
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid " + fieldName);
        }
    }

    private double parseDoubleNumber(Object val, String fieldName) {
        if (val instanceof Number) {
            return ((Number) val).doubleValue();
        }
        try {
            return Double.parseDouble(val.toString().trim());
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid " + fieldName);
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