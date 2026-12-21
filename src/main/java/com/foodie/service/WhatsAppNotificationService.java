package com.foodie.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
@SuppressWarnings({"rawtypes", "unchecked"})
public class WhatsAppNotificationService {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppNotificationService.class);

    private final RestTemplate restTemplate;
    private final boolean enabled;
    private final String baseUrl;
    private final String apiVersion;
    private final String phoneNumberId;
    private final String accessToken;

    public WhatsAppNotificationService(
            @Value("${whatsapp.enabled:false}") boolean enabled,
            @Value("${whatsapp.api.base-url:https://graph.facebook.com}") String baseUrl,
            @Value("${whatsapp.api.version:v26.0}") String apiVersion,
            @Value("${whatsapp.api.phone-number-id:1445468781990981}") String phoneNumberId,
            @Value("${whatsapp.api.access-token:}") String accessToken) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(3000);
        this.restTemplate = new RestTemplate(factory);
        this.enabled = enabled;
        this.baseUrl = baseUrl;
        this.apiVersion = apiVersion;
        this.phoneNumberId = phoneNumberId;
        this.accessToken = accessToken;
    }

    public void sendOrderConfirmationToWhatsApp(
            String customerMobile,
            Long orderId,
            String shopName,
            String items,
            String deliveryAddress,
            double amount,
            String transactionId) {
        try {
            List params = List.of(
                    textParam(String.valueOf(orderId)),
                    textParam(shopName != null ? shopName : "Partner Shop"),
                    textParam(items != null ? items : "Food Items"),
                    textParam(deliveryAddress != null ? deliveryAddress : "Ichapuram"),
                    textParam(String.format("%.2f", amount)),
                    textParam(transactionId != null ? transactionId : "N/A")
            );
            triggerTemplateMessage(customerMobile, "foodiee_order_confirmed", "en_US", params);
        } catch (Exception e) {
            log.error("Failed to queue WhatsApp order confirmation for orderId={}", orderId, e);
        }
    }

    public void sendOtpToWhatsApp(String customerMobile, String otp, Long orderId) {
        try {
            List params = List.of(
                    textParam(otp),
                    textParam(String.valueOf(orderId))
            );
            triggerTemplateMessage(customerMobile, "foodiee_delivery_otp", "en_US", params);
        } catch (Exception e) {
            log.error("Failed to queue WhatsApp delivery OTP for orderId={}", orderId, e);
        }
    }

    public void sendAdminOtpToWhatsApp(String adminMobile, String otp) {
        try {
            List params = List.of(textParam(otp));
            triggerTemplateMessage(adminMobile, "foodiee_admin_otp", "en_US", params);
        } catch (Exception e) {
            log.error("Failed to queue WhatsApp admin OTP", e);
        }
    }

    @Async
    public void triggerTemplateMessage(
            String mobile,
            String templateName,
            String languageCode,
            List bodyParameters) {
        try {
            if (!enabled) {
                log.info("WhatsApp disabled (whatsapp.enabled=false). Skipping template {}", templateName);
                return;
            }

            if (mobile == null || mobile.trim().isEmpty()) {
                log.warn("WhatsApp Error: Mobile number is null or empty");
                return;
            }

            if (phoneNumberId == null || phoneNumberId.isBlank() || accessToken == null || accessToken.isBlank()) {
                log.warn("WhatsApp Error: phoneNumberId or accessToken is missing");
                return;
            }

            String cleanPhone = mobile.replaceAll("[^0-9]", "");
            String formattedPhone = cleanPhone.length() == 10 ? "91" + cleanPhone : cleanPhone;
            String url = String.format("%s/%s/%s/messages", baseUrl, apiVersion, phoneNumberId);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(accessToken);

            Map templateMap = new LinkedHashMap();
            templateMap.put("name", templateName);
            templateMap.put("language", Map.of("code", languageCode));
            if (bodyParameters != null && !bodyParameters.isEmpty()) {
                templateMap.put("components", List.of(
                        Map.of("type", "body", "parameters", bodyParameters)
                ));
            }

            Map payload = new LinkedHashMap();
            payload.put("messaging_product", "whatsapp");
            payload.put("recipient_type", "individual");
            payload.put("to", formattedPhone);
            payload.put("type", "template");
            payload.put("template", templateMap);

            HttpEntity requestEntity = new HttpEntity(payload, headers);
            ParameterizedTypeReference responseType = new ParameterizedTypeReference<>() {};

            ResponseEntity response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    requestEntity,
                    responseType
            );
            log.info("WhatsApp Cloud API response for template {}: {}", templateName, response.getBody());
        } catch (Exception e) {
            log.error("Error calling WhatsApp Cloud API for template {}", templateName, e);
        }
    }

    private Map textParam(String value) {
        return Map.of("type", "text", "text", value);
    }
}