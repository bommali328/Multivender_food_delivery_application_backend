package com.foodie.controller;

import com.foodie.model.Order;
import com.foodie.model.User;
import com.foodie.repository.CustomerRepository;
import com.foodie.repository.DeliveryPartnerRepository;
import com.foodie.repository.OrderRepository;
import com.foodie.repository.ShopRepository;
import com.foodie.repository.UserRepository;
import com.foodie.service.FirebaseMessagingService;
import com.foodie.service.NotificationService;
import com.foodie.service.OrderService;
import com.foodie.service.WalletService;
import com.foodie.service.WhatsAppNotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
@CrossOrigin(origins = "*")
public class OrderController {

	@Autowired
	private OrderRepository orderRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DeliveryPartnerRepository deliveryPartnerRepository;

	@Autowired
	private SimpMessagingTemplate messagingTemplate;

	@Autowired
	private WhatsAppNotificationService whatsAppNotificationService;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private NotificationService notificationService;

	@Autowired
	private FirebaseMessagingService firebaseMessagingService;

	@Autowired
	private OrderService orderAssignmentService;

	@Autowired
	private ShopRepository shopRepository;

	@Autowired
	private WalletService walletService;

	// కొత్త ఆర్డర్ క్రియేట్ చేయడానికి / ప్లేస్ చేయడానికి (POST API)
	@PostMapping({ "/create", "/place" })
	public ResponseEntity<Order> createOrder(@RequestBody Order order) {

		// 🛡️ 1. డెలివరీ అడ్రస్ లేకపోతే (Null లేదా Empty అయితే) ఆర్డర్ రిజెక్ట్ చేయడం
		if (order.getDeliveryAddress() == null || order.getDeliveryAddress().trim().isEmpty()) {
			System.err.println("❌ Order Creation Failed: Delivery Address is missing!");
			return ResponseEntity.status(400).body(null);
		}

		if (order.getStatus() == null) {
			order.setStatus("Pending");
		}

		// 🏪 2. షాప్ ఐడీ ఉండి, డేటాబేస్ నుండి కరెక్ట్ షాప్ పేరు తెచ్చి సెట్ చేయడం
		if (order.getShopId() != null) {
			com.foodie.model.Shop shop = shopRepository.findById(order.getShopId()).orElse(null);
			if (shop != null && shop.getShopName() != null && !shop.getShopName().trim().isEmpty()) {
				order.setShopName(shop.getShopName().trim());
			} else {
				System.err.println("❌ Order Failed: Valid Shop not found for Shop ID: " + order.getShopId());
				return ResponseEntity.status(400).body(null);
			}
		} else {
			System.err.println("❌ Order Failed: Shop ID is missing!");
			return ResponseEntity.status(400).body(null);
		}

		// కస్టమర్ పేరు లేకపోతే యూజర్ రిపాజిటరీ నుండి ఫెచ్ చేసి సెట్ చేయడం
		String normalizedCustomerMobile = normalizeMobile10(order.getCustomerMobile());
		if (!normalizedCustomerMobile.isEmpty()) {
			order.setCustomerMobile(normalizedCustomerMobile);
		}

		if (order.getCustomerName() == null || order.getCustomerName().trim().isEmpty()) {
			User existingUser = userRepository.findFirstByMobile(order.getCustomerMobile());
			if (existingUser != null && existingUser.getName() != null) {
				order.setCustomerName(existingUser.getName());
			} else {
				order.setCustomerName("Guest Customer");
			}
		}

		// 3. మొదటి ఆర్డర్ అయితే డెలివరీ ఫీజు ఫ్రీ చేయడం, లేదంటే దూరం ఆధారంగా ఫీజు లెక్కించడం
		String customerMobile = order.getCustomerMobile();
		long previousOrdersCount = orderRepository.countByCustomerMobile(customerMobile);

		if (previousOrdersCount == 0) {
			order.setDeliveryFee(0.0);
		} else {
			double shopLat = order.getShopLat();
			double shopLng = order.getShopLng();
			double customerLat = order.getCustomerLat();
			double customerLng = order.getCustomerLng();

			if (shopLat != 0.0 && shopLng != 0.0 && customerLat != 0.0 && customerLng != 0.0) {
				double earthRadius = 6371;
				double dLat = Math.toRadians(customerLat - shopLat);
				double dLon = Math.toRadians(customerLng - shopLng);
				double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
						+ Math.cos(Math.toRadians(shopLat)) * Math.cos(Math.toRadians(customerLat))
								* Math.sin(dLon / 2) * Math.sin(dLon / 2);
				double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
				double distanceKm = earthRadius * c;

				double calculatedFee = 20.0;
				if (distanceKm > 2.0) {
					calculatedFee = 20.0 + Math.ceil(distanceKm - 2.0) * 10.0;
				}
				order.setDeliveryFee(calculatedFee);
			} else {
				order.setDeliveryFee(20.0);
			}
		}

		// 4. ప్రోమో కోడ్ వాలిడేషన్
		String promoCode = order.getPromoCode();
		if (promoCode != null && !promoCode.trim().isEmpty()) {
			String cleanPromo = promoCode.trim().toUpperCase();
			order.setPromoCode(cleanPromo);

			boolean alreadyUsed = orderRepository.existsByCustomerMobileAndPromoCode(customerMobile, cleanPromo);
			if (alreadyUsed) {
				return ResponseEntity.status(400).body(null);
			}
		}

		// 5. 4-అంకెల డెలివరీ OTP ఆటోమేటిక్‌గా క్రియేట్ అవ్వడం
		if (order.getDeliveryOtp() == null || order.getDeliveryOtp().trim().isEmpty()) {
			String randomOtp = String.format("%04d", (int) (Math.random() * 10000));
			order.setDeliveryOtp(randomOtp);
		}

		// 6. ఆర్డర్‌ని డేటాబేస్‌లో సేవ్ చేయడం
		Order savedOrder = orderRepository.save(order);

		try {
			notificationService.sendOrderStatusNotification(
					savedOrder.getId(),
					savedOrder.getCustomerMobile(),
					savedOrder.getStatus(),
					savedOrder.getImageUrl()
			);
		} catch (Exception e) {
			System.err.println("Customer order placed push error: " + e.getMessage());
		}

		// 📱 వాట్సాప్ ఆటోమేటిక్ నోటిఫికేషన్స్ & OTP (Async)
		try {
			whatsAppNotificationService.sendOrderConfirmationToWhatsApp(
					savedOrder.getCustomerMobile(),
					savedOrder.getId(),
					savedOrder.getShopName(),
					savedOrder.getItems(),
					savedOrder.getDeliveryAddress(),
					savedOrder.getTotalAmount(),
					savedOrder.getTransactionId()
			);

			if (savedOrder.getDeliveryOtp() != null) {
				whatsAppNotificationService.sendOtpToWhatsApp(
						savedOrder.getCustomerMobile(),
						savedOrder.getDeliveryOtp(),
						savedOrder.getId()
				);
			}

			com.foodie.model.Shop targetShop = shopRepository.findById(savedOrder.getShopId()).orElse(null);
			if (targetShop != null && targetShop.getMobile() != null && !targetShop.getMobile().isBlank()) {
				String digitsOnly = targetShop.getMobile().replaceAll("\\D", "");
				String formattedShopPhone = digitsOnly.length() == 10 ? "91" + digitsOnly : digitsOnly;

				whatsAppNotificationService.sendOrderConfirmationToWhatsApp(
						formattedShopPhone,
						savedOrder.getId(),
						savedOrder.getShopName(),
						savedOrder.getItems(),
						savedOrder.getDeliveryAddress(),
						savedOrder.getTotalAmount(),
						savedOrder.getTransactionId()
				);
			}
		} catch (Exception e) {
			System.err.println("WhatsApp background trigger warning: " + e.getMessage());
		}

		// 🚀 SMART 1-BY-1 DELIVERY PARTNER ASSIGNMENT
		try {
			orderAssignmentService.assignOrderToAppropriatePartner(savedOrder.getId());
		} catch (Exception e) {
			System.err.println("Smart partner assignment failed: " + e.getMessage());
		}

		// షాప్ ఓనర్‌కి పాప్-అప్ & FCM నోటిఫికేషన్
		if (savedOrder.getShopId() != null) {
			messagingTemplate.convertAndSend("/topic/shop/" + savedOrder.getShopId(), savedOrder);
			messagingTemplate.convertAndSend("/topic/shop/orders/" + savedOrder.getShopId(), savedOrder);

			com.foodie.model.Shop shop = shopRepository.findById(savedOrder.getShopId()).orElse(null);
			if (shop != null && shop.getFcmToken() != null && !shop.getFcmToken().isEmpty()) {
				String shopTitle = "🔔 𝙁𝙤𝙤𝙙𝙞𝙚𝙚 • New Order Received! 🚀";
				String shopBody = "📦 Order #" + (savedOrder.getOrderId() != null ? savedOrder.getOrderId() : savedOrder.getId()) + " has arrived! Tap to accept.";
				notificationService.sendPushNotificationToCustomer(shop.getFcmToken(), shopTitle, shopBody, savedOrder.getImageUrl());
			}
		}

		return ResponseEntity.ok(savedOrder);
	}

	@GetMapping("/customer/{mobile}")
	public ResponseEntity<List<Order>> getOrdersByCustomer(@PathVariable String mobile) {
		List<Order> orders = orderRepository.findByCustomerMobileOrderByIdDesc(mobile);
		return ResponseEntity.ok(orders);
	}

	@GetMapping("/partner/history/{partnerId}")
	public ResponseEntity<List<Order>> getPartnerOrderHistory(@PathVariable Long partnerId) {
		List<Order> partnerOrders = orderRepository.findByDeliveryPartnerId(partnerId);
		return ResponseEntity.ok(partnerOrders);
	}

	@GetMapping("/shop/{shopId}")
	public ResponseEntity<List<Order>> getOrdersByShop(@PathVariable Long shopId) {
		List<Order> orders = orderRepository.findByShopIdOrderByIdDesc(shopId);
		return ResponseEntity.ok(orders);
	}

	@GetMapping({ "/all", "/admin/all" })
	public ResponseEntity<List<Order>> getAllOrdersForAdmin() {
		List<Order> allOrders = orderRepository.findAll();
		return ResponseEntity.ok(allOrders);
	}

	@PostMapping("/accept/{id}")
	public ResponseEntity<Order> acceptOrder(@PathVariable Long id,
			@RequestBody(required = false) Order deliveryPayload) {
		Order order = orderRepository.findById(id).orElse(null);
		if (order != null) {
			order.setStatus("ACCEPTED");

			if (deliveryPayload != null) {
				if (deliveryPayload.getDeliveryFee() > 0) {
					order.setDeliveryFee(deliveryPayload.getDeliveryFee());
				}
				if (deliveryPayload.getDeliveryPartnerId() != null) {
					order.setDeliveryPartnerId(deliveryPayload.getDeliveryPartnerId());
				}
			}

			Order updatedOrder = orderRepository.save(order);
			messagingTemplate.convertAndSend("/topic/order/status/" + id, "ACCEPTED");
			notificationService.sendOrderStatusNotification(
					updatedOrder.getId(),
					updatedOrder.getCustomerMobile(),
					"ACCEPTED",
					updatedOrder.getImageUrl()
			);
			return ResponseEntity.ok(updatedOrder);
		}
		return ResponseEntity.notFound().build();
	}

	@GetMapping("/customer-history/{mobile}")
	public ResponseEntity<?> getCustomerOrderHistory(@PathVariable String mobile) {
		try {
			List<Order> orders = orderRepository.findByCustomerMobile(mobile);
			return ResponseEntity.ok(orders);
		} catch (Exception e) {
			return ResponseEntity.badRequest().body(List.of());
		}
	}

	@GetMapping("/pending-delivery/{partnerId}")
	public ResponseEntity<List<Order>> getPendingDeliveriesForPartner(@PathVariable Long partnerId) {
		try {
			List<Order> pendingOrders = orderRepository.findAll()
					.stream()
					.filter(o -> partnerId.equals(o.getDeliveryPartnerId())
							&& ("Pending".equalsIgnoreCase(o.getStatus())
									|| "Ready".equalsIgnoreCase(o.getStatus())
									|| "Pending Approval".equalsIgnoreCase(o.getStatus())
									|| "Assigned".equalsIgnoreCase(o.getStatus())
									|| "Accepted by Delivery Partner".equalsIgnoreCase(o.getStatus())))
					.toList();
			return ResponseEntity.ok(pendingOrders);
		} catch (Exception e) {
			return ResponseEntity.ok(List.of());
		}
	}

	@PostMapping("/verify-delivery/{id}")
	public ResponseEntity<?> verifyAndCompleteDelivery(@PathVariable Long id, @RequestBody Map<String, String> payload) {
		Order order = orderRepository.findById(id).orElse(null);
		if (order == null) {
			return ResponseEntity.status(404).body("Order not found");
		}

		String enteredOtp = payload.get("otp");
		String partnerIdStr = payload.get("partnerId");

		if (enteredOtp != null && enteredOtp.equals(order.getDeliveryOtp())) {
			order.setStatus("Delivered");

			if (partnerIdStr != null && !partnerIdStr.isEmpty()) {
				order.setDeliveryPartnerId(Long.valueOf(partnerIdStr));
			}

			orderRepository.save(order);
			processReferralRewardIfEligible(order);

			messagingTemplate.convertAndSend("/topic/order/status/" + id, "Delivered");
			notificationService.sendOrderStatusNotification(
					order.getId(),
					order.getCustomerMobile(),
					"Delivered",
					order.getImageUrl()
			);

			return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Delivery completed successfully!"));
		} else {
			return ResponseEntity.badRequest().body(Map.of("status", "FAILED", "message", "Invalid Delivery OTP!"));
		}
	}

	@PostMapping("/decline/{id}")
	public ResponseEntity<?> declineOrder(@PathVariable Long id, @RequestBody Map<String, Long> payload) {
		Order order = orderRepository.findById(id).orElse(null);
		if (order != null) {
			order.setDeliveryPartnerId(null);
			order.setStatus("Declined");
			orderRepository.save(order);
			return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Order declined successfully"));
		}
		return ResponseEntity.status(404).body("Order not found");
	}

	@PutMapping({ "/status/{orderId}", "/update-status/{orderId}" })
	public ResponseEntity<?> updateOrderStatus(@PathVariable Long orderId, @RequestParam String status) {
		Order order = orderRepository.findById(orderId).orElse(null);
		if (order == null) {
			return ResponseEntity.status(404).body(Map.of("error", "Order not found"));
		}

		order.setStatus(status);
		orderRepository.save(order);
		processReferralRewardIfEligible(order);

		messagingTemplate.convertAndSend("/topic/order/status/" + orderId, status);
		notificationService.sendOrderStatusNotification(
				orderId,
				order.getCustomerMobile(),
				status,
				order.getImageUrl()
		);

		return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Order status updated & notification sent"));
	}

	private synchronized void processReferralRewardIfEligible(Order order) {
		if (order == null) return;

		String status = order.getStatus();
		boolean isDelivered = "Delivered".equalsIgnoreCase(status) || "COMPLETED".equalsIgnoreCase(status);
		if (!isDelivered) return;

		if (order.getTotalAmount() < 199.0) return;

		String buyerMobile = normalizeMobile10(order.getCustomerMobile());
		if (buyerMobile.isEmpty()) return;

		User customer = userRepository.findFirstByMobile(buyerMobile);
		if (customer == null) {
			customer = userRepository.findFirstByMobile(order.getCustomerMobile().trim());
		}
		if (customer == null || customer.isReferralRewardClaimed()) return;

		String refCode = customer.getReferredByCode();
		if (refCode == null || refCode.trim().isEmpty()) return;

		User referrer = userRepository.findByReferralCode(refCode.trim().toUpperCase());
		if (referrer == null || referrer.getMobile() == null) return;

		String referrerMobile = normalizeMobile10(referrer.getMobile());
		if (referrerMobile.isEmpty() || referrerMobile.equals(buyerMobile)) return;

		try {
			customer.setReferralRewardClaimed(true);
			userRepository.saveAndFlush(customer);

			double bonus = 20.0;
			String nowStr = LocalDateTime.now().toString();
			String orderRef = order.getOrderId() != null && !order.getOrderId().isBlank()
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
			System.err.println("Referral wallet credit error: " + e.getMessage());
		}
	}

	private String normalizeMobile10(String raw) {
		if (raw == null) return "";
		String digits = raw.replaceAll("\\D", "");
		return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
	}
}
