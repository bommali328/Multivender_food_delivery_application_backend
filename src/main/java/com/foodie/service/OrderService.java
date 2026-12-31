package com.foodie.service;

import com.foodie.model.DeliveryPartner;
import com.foodie.model.Order;
import com.foodie.model.User;
import com.foodie.repository.DeliveryPartnerRepository;
import com.foodie.repository.OrderRepository;
import com.foodie.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
public class OrderService {

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private DeliveryPartnerRepository partnerRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WalletService walletService;

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    // 30 seconds timeout kosam scheduler
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(5);

    public Order placeOrder(Order order) {
        order.setOrderId("#ORD-" + (int) (Math.random() * 9000 + 1000));
        order.setStatus("Pending"); // మొదట Pending లో ఉండాలి
        Order savedOrder = orderRepository.save(order);

        // లొకేషన్ ఆధారంగా ఖాళీగా ఉన్న ఒక రైడర్‌కి మాత్రమే అసైన్ చేయడం
        assignOrderToAppropriatePartner(savedOrder.getId());

        // Shop owner ki live alert
        if (savedOrder.getShopId() != null) {
            Map<String, String> payload = new HashMap<>();
            payload.put("title", "New Order Received!");
            payload.put("message", "New order " + savedOrder.getOrderId() + " placed.");
            messagingTemplate.convertAndSend("/topic/shop/" + savedOrder.getShopId(), payload);
        }

        return savedOrder;
    }

    /**
     * Online లో ఉండి, busy గా లేని (isBusy = false) సరైన ఒక delivery partner కి మాత్రమే assign చేస్తుంది.
     */
    public void assignOrderToAppropriatePartner(Long orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || !"Pending".equals(order.getStatus())) {
            return;
        }

        List<DeliveryPartner> availablePartners = partnerRepository.findByIsOnlineTrueAndIsBusyFalse()
                .stream()
                .filter(DeliveryPartner::isAdminApproved)
                .collect(Collectors.toList());

        if (availablePartners.isEmpty()) {
            order.setStatus("No Partner Available");
            orderRepository.save(order);
            return;
        }

        DeliveryPartner selectedPartner = findNearestPartner(availablePartners, order.getShopLat(), order.getShopLng());

        order.setDeliveryPartnerId(selectedPartner.getId());
        order.setStatus("Assigned");
        orderRepository.save(order);

        Map<String, String> payload = new HashMap<>();
        payload.put("title", "New Delivery Request 🚀");
        payload.put("message", "Order #" + order.getOrderId() + " assigned to you.");
        messagingTemplate.convertAndSend("/topic/partner/" + selectedPartner.getMobile(), payload);

        // 30 seconds లో accept చేయకపోతే automatic గా వేరే partner కి reassign చేయడం
        scheduler.schedule(() -> checkTimeoutAndReassign(orderId, selectedPartner.getId()), 30, TimeUnit.SECONDS);
    }

    /**
     * Partner order ని accept లేదా reject చేసినప్పుడు
     */
    public boolean handlePartnerResponse(Long orderId, Long partnerId, String action) {
        Order order = orderRepository.findById(orderId).orElse(null);
        DeliveryPartner partner = partnerRepository.findById(partnerId).orElse(null);

        if (order == null || partner == null) return false;

        if (!"Assigned".equals(order.getStatus())
                || (order.getDeliveryPartnerId() != null && !order.getDeliveryPartnerId().equals(partnerId))) {
            return false;
        }

        if ("ACCEPT".equalsIgnoreCase(action)) {
            order.setStatus("Accepted");
            orderRepository.save(order);

            partner.setBusy(true);
            partnerRepository.save(partner);

            updateOrderStatus(order.getId(), "Accepted", order.getCustomerId(), order.getShopId(), partnerId);
            return true;
        } else if ("REJECT".equalsIgnoreCase(action)) {
            order.setDeliveryPartnerId(null);
            order.setStatus("Pending");
            orderRepository.save(order);

            assignOrderToAppropriatePartner(orderId);
            return false;
        }
        return false;
    }

    private void checkTimeoutAndReassign(Long orderId, Long partnerId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order != null
                && "Assigned".equals(order.getStatus())
                && order.getDeliveryPartnerId() != null
                && order.getDeliveryPartnerId().equals(partnerId)) {
            order.setDeliveryPartnerId(null);
            order.setStatus("Pending");
            orderRepository.save(order);

            assignOrderToAppropriatePartner(orderId);
        }
    }

    // Order complete అయ్యాక partner ని free చేయడం & eligible referral bonus credit చేయడం
    public void completeOrder(Long orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order != null) {
            order.setStatus("Delivered");
            orderRepository.save(order);

            if (order.getDeliveryPartnerId() != null) {
                DeliveryPartner partner = partnerRepository.findById(order.getDeliveryPartnerId()).orElse(null);
                if (partner != null) {
                    partner.setBusy(false);
                    partnerRepository.save(partner);
                }
            }

            creditReferralIfEligibleFromService(order);
        }
    }

    private synchronized void creditReferralIfEligibleFromService(Order order) {
        if (order == null || order.getTotalAmount() < 199.0) return;

        String rawBuyer = order.getCustomerMobile();
        if (rawBuyer == null || rawBuyer.isBlank()) return;

        String buyerMobile = normalizeMobile10(rawBuyer);
        if (buyerMobile.isEmpty()) return;

        User buyer = userRepository.findFirstByMobile(buyerMobile);
        if (buyer == null) {
            buyer = userRepository.findFirstByMobile(rawBuyer.trim());
        }
        if (buyer == null || buyer.isReferralRewardClaimed()) return;

        String refCode = buyer.getReferredByCode();
        if (refCode == null || refCode.isBlank()) return;

        User referrer = userRepository.findByReferralCode(refCode.trim().toUpperCase());
        if (referrer == null || referrer.getMobile() == null) return;

        String referrerMobile = normalizeMobile10(referrer.getMobile());
        if (referrerMobile.isEmpty() || referrerMobile.equals(buyerMobile)) return;

        try {
            buyer.setReferralRewardClaimed(true);
            userRepository.saveAndFlush(buyer);

            double bonus = 20.0;
            String nowStr = LocalDateTime.now().toString();
            String orderRef = (order.getOrderId() != null && !order.getOrderId().isBlank())
                    ? order.getOrderId()
                    : "#" + order.getId();

            walletService.updateWallet(
                    buyerMobile,
                    bonus,
                    "🎁 Referral Bonus (+₹20) on Order " + orderRef + " at " + nowStr
            );
            walletService.updateWallet(
                    referrerMobile,
                    bonus,
                    "🎁 Referral Bonus (+₹20) from " + buyerMobile + " on " + nowStr
            );
        } catch (Exception e) {
            System.err.println("Referral wallet credit error in OrderService: " + e.getMessage());
        }
    }

    private String normalizeMobile10(String raw) {
        if (raw == null) return "";
        String digits = raw.replaceAll("\\D", "");
        return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
    }

    private DeliveryPartner findNearestPartner(List<DeliveryPartner> partners, double shopLat, double shopLng) {
        DeliveryPartner nearest = partners.get(0);
        double minDistance = Double.MAX_VALUE;

        for (DeliveryPartner p : partners) {
            if (p.getLatitude() == null || p.getLongitude() == null) continue;
            double dist = Math.pow(p.getLatitude() - shopLat, 2) + Math.pow(p.getLongitude() - shopLng, 2);
            if (dist < minDistance) {
                minDistance = dist;
                nearest = p;
            }
        }
        return nearest;
    }

    public List<Order> getOrdersByCustomerMobile(String mobile) {
        return orderRepository.findByCustomerMobile(mobile);
    }

    public List<Order> getAvailableOrdersForDelivery() {
        return orderRepository.findAll().stream()
                .filter(o -> "Ready".equalsIgnoreCase(o.getStatus())
                        || "Preparing".equalsIgnoreCase(o.getStatus())
                        || "Out for Delivery".equalsIgnoreCase(o.getStatus()))
                .collect(Collectors.toList());
    }

    public void updateOrderStatus(Long orderId, String newStatus, Long customerId, Long shopId, Long partnerId) {
        if (customerId != null) {
            Map<String, String> payload = new HashMap<>();
            payload.put("title", "Order Status Update");
            payload.put("message", "Your order #" + orderId + " status is now: " + newStatus);
            messagingTemplate.convertAndSend("/topic/customer/" + customerId, payload);
        }

        if (shopId != null) {
            Map<String, String> payload = new HashMap<>();
            payload.put("title", "Order Alert");
            payload.put("message", "Order #" + orderId + " status updated to: " + newStatus);
            messagingTemplate.convertAndSend("/topic/shop/" + shopId, payload);
        }

        if (partnerId != null) {
            Map<String, String> payload = new HashMap<>();
            payload.put("title", "Delivery Assignment");
            payload.put("message", "Order status: " + newStatus);
            messagingTemplate.convertAndSend("/topic/partner/" + partnerId, payload);
        }
    }
}
