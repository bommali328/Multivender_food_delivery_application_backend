package com.foodie.controller;

import com.foodie.model.DeliveryPartner;
import com.foodie.model.PromoCode;
import com.foodie.model.Shop;
import com.foodie.model.User;
import com.foodie.repository.DeliveryPartnerRepository;
import com.foodie.repository.OrderRepository;
import com.foodie.repository.PromoCodeRepository;
import com.foodie.repository.ShopRepository;
import com.foodie.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {

	@Autowired
	private UserRepository userRepository;
	
	@Autowired
	private OrderRepository orderRepository;

	@Autowired
	private ShopRepository shopRepository;

	@Autowired
	private DeliveryPartnerRepository partnerRepository;
	
	@Autowired
	private PromoCodeRepository promoCodeRepository;

	// ✅ 100% Free WhatsApp PIN storage for forgot password
	private final Map<String, String> whatsappPinStorage = new HashMap<>();

	// 1. రిజిస్ట్రేషన్ ఏపీఐ (Register Partner / User / Shop)[cite: 5]
	@PostMapping("/register")
	public ResponseEntity<?> registerUser(@RequestBody AuthRequest request) {
	    try {
	        String mobile = request.getMobile();
	        String role = request.getRole() != null ? request.getRole().toLowerCase() : "customer";

	        if (mobile == null || mobile.trim().isEmpty()) {
	            return ResponseEntity.badRequest().body(Map.of("error", "Mobile number is required"));
	        }

	        if (role.equalsIgnoreCase("partner")) {
	            DeliveryPartner existing = partnerRepository.findByMobile(mobile).orElse(null);
	            if (existing != null) {
	                return ResponseEntity.badRequest().body(Map.of("error", "Mobile number already registered!"));
	            }

	            DeliveryPartner newPartner = new DeliveryPartner();
	            newPartner.setFullName(request.getFullName() != null && !request.getFullName().trim().isEmpty() 
	                                   ? request.getFullName().trim() 
	                                   : "Ichapuram Rider");
	            newPartner.setMobile(mobile);
	            newPartner.setPassword(request.getPassword());
	            newPartner.setVehicleType(request.getVehicleType() != null ? request.getVehicleType() : "Motorcycle");
	            newPartner.setBikeNumber(request.getBikeNumber() != null ? request.getBikeNumber() : "AP30BIKE0000");
	            newPartner.setKycStatus("Pending");
	            newPartner.setLatitude(18.5793);
	            newPartner.setLongitude(84.4452);
	            newPartner.setOnline(false);
	            newPartner.setRainSurgeActive(false);
	            newPartner.setWalletBalance(0.0);
	            newPartner.setCashInHand(0.0);

	            DeliveryPartner saved = partnerRepository.save(newPartner);
	            return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Partner registered successfully", "data", saved));
	        } 
	        else if (role.equalsIgnoreCase("customer")) {
	            String digitsOnly = mobile.replaceAll("\\D", "");
	            String cleanMobile = digitsOnly.length() > 10
	                    ? digitsOnly.substring(digitsOnly.length() - 10)
	                    : digitsOnly;

	            User existing = userRepository.findFirstByMobile(cleanMobile);
	            if (existing == null) {
	                existing = userRepository.findFirstByMobile(mobile.trim());
	            }
	            if (existing != null) {
	                return ResponseEntity.badRequest().body(Map.of("error", "Mobile number already registered!"));
	            }

	            // 🌟 యూజర్ ఎంటర్ చేసిన పేరుని కచ్ఛితంగా తీసుకోవడం (Default పేరు తీసేయబడింది)
	            String customerName = request.getFullName() != null ? request.getFullName() : request.getName();
	            if (customerName == null || customerName.trim().isEmpty()) {
	                return ResponseEntity.badRequest().body(Map.of("error", "Customer name is mandatory"));
	            }

	            String generatedReferralCode = "FOOD" + (cleanMobile.length() >= 5
	                    ? cleanMobile.substring(cleanMobile.length() - 5)
	                    : String.format("%05d", new Random().nextInt(100000)));

	            User newUser = new User();
	            newUser.setName(customerName.trim());
	            newUser.setMobile(cleanMobile);
	            newUser.setPassword(request.getPassword());
	            newUser.setRole("Customer");
	            newUser.setActive(true);
	            newUser.setWalletBalance(0.0);
	            newUser.setReferralRewardClaimed(false);
	            newUser.setReferralCode(generatedReferralCode);

	            String refCodeInput = request.getReferredByCode();
	            if (refCodeInput != null && !refCodeInput.trim().isEmpty()) {
	                String cleanRefCode = refCodeInput.trim().toUpperCase();
	                User referrer = userRepository.findByReferralCode(cleanRefCode);
	                if (referrer != null) {
	                    String refMobileDigits = referrer.getMobile() == null
	                            ? ""
	                            : referrer.getMobile().replaceAll("\\D", "");
	                    String cleanRefMobile = refMobileDigits.length() > 10
	                            ? refMobileDigits.substring(refMobileDigits.length() - 10)
	                            : refMobileDigits;
	                    if (!cleanMobile.equals(cleanRefMobile)) {
	                        newUser.setReferredByCode(cleanRefCode);
	                    }
	                }
	            }

	            User saved = userRepository.save(newUser);
	            return ResponseEntity.ok(Map.of(
	                    "status", "SUCCESS",
	                    "message", "Customer registered successfully",
	                    "referralCode", saved.getReferralCode(),
	                    "data", saved
	            ));
	        }
	        else if (role.equalsIgnoreCase("shop")) {
	            Shop existing = shopRepository.findByMobile(mobile);
	            if (existing != null) {
	                return ResponseEntity.badRequest().body(Map.of("error", "Mobile number already registered!"));
	            }

	            Shop newShop = new Shop();
	            newShop.setShopName(request.getFullName() != null && !request.getFullName().trim().isEmpty() 
	                                ? request.getFullName().trim() 
	                                : "Ichapuram Shop");
	            newShop.setMobile(mobile);
	            newShop.setPassword(request.getPassword());
	            
	            String selectedCategory = request.getCategory() != null ? request.getCategory() : 
	                                      (request.getBikeNumber() != null ? request.getBikeNumber() : "FOOD");
	            newShop.setCategory(selectedCategory);
	            
	            if(request.getVehicleType() != null && !request.getVehicleType().isEmpty()) {
	                newShop.setAddress(request.getVehicleType());
	            }

	            Shop saved = shopRepository.save(newShop);
	            return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Shop registered successfully", "data", saved));
	        }

	        return ResponseEntity.badRequest().body(Map.of("error", "Invalid Role for Registration"));
	    } catch (Exception e) {
	        e.printStackTrace();
	        return ResponseEntity.status(500).body(Map.of("error", "Server error: " + e.getMessage()));
	    }
	}


	@PostMapping("/login")
	public ResponseEntity<?> loginWithPassword(@RequestBody AuthRequest request) {
		try {
			String mobile = request.getMobile();
			String password = request.getPassword();
			String role = request.getRole() != null ? request.getRole().toLowerCase() : "customer";

			if (mobile == null || mobile.isEmpty() || password == null || password.isEmpty()) {
				return ResponseEntity.badRequest().body(Map.of("error", "Mobile number and password are required"));
			}

			if (role.equalsIgnoreCase("customer")) {
				User user = userRepository.findFirstByMobile(mobile);
				if (user == null) {
					return ResponseEntity.status(404).body(Map.of("error", "Mobile number not registered! Please register first."));
				}
				if (user.getPassword() != null && user.getPassword().trim().equals(password.trim())) {
					return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Login successful", "data", user));
				} else {
					return ResponseEntity.status(401).body(Map.of("error", "Incorrect password!"));
				}
			} 
			else if (role.equalsIgnoreCase("shop")) {
				Shop shop = shopRepository.findByMobile(mobile);
				if (shop == null) {
					return ResponseEntity.status(404).body(Map.of("error", "Shop not registered! Please register first."));
				}
				if (shop.getPassword() != null && shop.getPassword().trim().equals(password.trim())) {
					return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Login successful", "data", shop));
				} else {
					return ResponseEntity.status(401).body(Map.of("error", "Incorrect password!"));
				}
			} 
			else if (role.equalsIgnoreCase("partner")) {
				DeliveryPartner partner = partnerRepository.findByMobile(mobile).orElse(null);
				if (partner == null) {
					return ResponseEntity.status(404).body(Map.of("error", "Partner not registered! Please register first."));
				}
				if (partner.getPassword() != null && partner.getPassword().trim().equals(password.trim())) {
					return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Login successful", "data", partner));
				} else {
					return ResponseEntity.status(401).body(Map.of("error", "Incorrect password!"));
				}
			}

			return ResponseEntity.status(400).body(Map.of("error", "Invalid role"));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.status(500).body(Map.of("error", "Server error: " + e.getMessage()));
		}
	}

	// 3. ఫర్గాట్ పాస్‌వర్డ్ - డేటాబేస్‌లో పిన్ సేవ్ చేయడానికి
		@PostMapping("/forgot-password")
		public ResponseEntity<?> forgotPassword(@RequestBody AuthRequest request) {
			try {
				String mobile = request.getMobile();
				String role = request.getRole() != null ? request.getRole().toLowerCase() : "customer";

				if (mobile == null || mobile.isEmpty()) {
					return ResponseEntity.badRequest().body(Map.of("error", "Mobile number is required"));
				}

				// 4 అంకెల పిన్ జనరేట్ చేయడం (0000 - 9999)
				String pin = String.format("%04d", new Random().nextInt(10000));

				boolean found = false;
				if (role.equalsIgnoreCase("customer")) {
					User user = userRepository.findFirstByMobile(mobile);
					if (user != null) {
						user.setOtp(pin); // డేటాబేస్‌లో పిన్ సేవ్ చేస్తున్నాం
						userRepository.save(user);
						found = true;
					}
				} else if (role.equalsIgnoreCase("shop")) {
					Shop shop = shopRepository.findByMobile(mobile);
					if (shop != null) {
						shop.setOtp(pin); // డేటాబేస్‌లో పిన్ సేవ్ చేస్తున్నాం
						shopRepository.save(shop);
						found = true;
					}
				} else if (role.equalsIgnoreCase("partner")) {
					DeliveryPartner partner = partnerRepository.findByMobile(mobile).orElse(null);
					if (partner != null) {
						partner.setOtp(pin); // డేటాబేస్‌‌లో పిన్ సేవ్ చేస్తున్నాం
						partnerRepository.save(partner);
						found = true;
					}
				}

				if (!found) {
					return ResponseEntity.status(404).body(Map.of("error", "Mobile number not registered!"));
				}

				// ఉచిత వాట్సాప్ లింక్ (Click to chat)
				String whatsappUrl = "https://wa.me/91" + mobile + "?text=Your%20Foodiee%20Password%20Reset%20PIN%20is:%20" + pin;

				return ResponseEntity.ok(Map.of(
					"status", "SUCCESS",
					"message", "4-digit PIN generated and saved successfully!",
					"whatsappRedirectUrl", whatsappUrl,
					"debugPin", pin 
				));

			} catch (Exception e) {
				e.printStackTrace();
				return ResponseEntity.status(500).body(Map.of("error", "Server error: " + e.getMessage()));
			}
		}
		
		// 4. డేటాబేస్ నుండి పిన్ వెరిఫై చేసి కొత్త పాస్‌వర్డ్ సెట్ చేయడానికి (Reset Password)
		@PostMapping("/reset-password")
		public ResponseEntity<?> resetPassword(@RequestBody AuthRequest request) {
			try {
				String mobile = request.getMobile();
				String pin = request.getOtp(); // 4-digit PIN
				String newPassword = request.getNewPassword();
				String role = request.getRole() != null ? request.getRole().toLowerCase() : "customer";

				if (mobile == null || mobile.isEmpty() || pin == null || pin.isEmpty() || newPassword == null || newPassword.isEmpty()) {
					return ResponseEntity.badRequest().body(Map.of("error", "Mobile, PIN and new password are required"));
				}

				if (newPassword.trim().length() < 4) {
					return ResponseEntity.badRequest().body(Map.of("error", "Password must be at least 4 characters long."));
				}

				boolean verified = false;

				if (role.equalsIgnoreCase("customer")) {
					User user = userRepository.findFirstByMobile(mobile);
					if (user == null) {
						return ResponseEntity.status(404).body(Map.of("error", "Mobile number not registered!"));
					}
					if (user.getOtp() != null && user.getOtp().equals(pin)) {
						user.setPassword(newPassword.trim());
						user.setOtp(null); // వాడిన పిన్‌ను క్లియర్ చేయడం
						userRepository.save(user);
						verified = true;
					}
				} 
				else if (role.equalsIgnoreCase("shop")) {
					Shop shop = shopRepository.findByMobile(mobile);
					if (shop == null) {
						return ResponseEntity.status(404).body(Map.of("error", "Shop not registered!"));
					}
					if (shop.getOtp() != null && shop.getOtp().equals(pin)) {
						shop.setPassword(newPassword.trim());
						shop.setOtp(null); // వాడిన పిన్‌ను క్లియర్ చేయడం
						shopRepository.save(shop);
						verified = true;
					}
				} 
				else if (role.equalsIgnoreCase("partner")) {
					DeliveryPartner partner = partnerRepository.findByMobile(mobile).orElse(null);
					if (partner == null) {
						return ResponseEntity.status(404).body(Map.of("error", "Partner not registered!"));
					}
					if (partner.getOtp() != null && partner.getOtp().equals(pin)) {
						partner.setPassword(newPassword.trim());
						partner.setOtp(null); // వాడిన పిన్‌ను క్లియర్ చేయడం
						partnerRepository.save(partner);
						verified = true;
					}
				}

				if (!verified) {
					return ResponseEntity.badRequest().body(Map.of("error", "Invalid or expired 4-digit PIN!"));
				}

				return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Password updated successfully in database via PIN!"));

			} catch (Exception e) {
				e.printStackTrace();
				return ResponseEntity.status(500).body(Map.of("error", "Server error: " + e.getMessage()));
			}
		}

	@PostMapping("/send-otp")
	public ResponseEntity<?> sendOtp(@RequestBody AuthRequest request) {
		String mobile = request.getMobile();
		String role = request.getRole();

		if (mobile == null || mobile.isEmpty()) {
			return ResponseEntity.badRequest().body(Map.of("error", "Mobile number is required"));
		}

		if (role == null || role.isEmpty()) {
			role = "customer";
		}

		String generatedOtp = String.format("%04d", new Random().nextInt(10000));

		if (role.equalsIgnoreCase("customer")) {
			User user = userRepository.findFirstByMobile(mobile);
			if (user == null) {
				return ResponseEntity.status(404).body(Map.of("status", "NOT_REGISTERED", "error", "User not registered. Please register first."));
			}
			user.setOtp(generatedOtp);
			userRepository.save(user);

		} else if (role.equalsIgnoreCase("shop")) {
			Shop shop = shopRepository.findByMobile(mobile);
			if (shop == null) {
				return ResponseEntity.status(404).body(Map.of("status", "NOT_REGISTERED", "error", "Shop not registered. Please register first."));
			}
			shop.setOtp(generatedOtp);
			shopRepository.save(shop);

		} else if (role.equalsIgnoreCase("partner")) {
			DeliveryPartner partner = partnerRepository.findByMobile(mobile).orElse(null);
			if (partner == null) {
				return ResponseEntity.status(404).body(Map.of("status", "NOT_REGISTERED", "error", "Partner not registered. Please register first."));
			}
			partner.setOtp(generatedOtp);
			partnerRepository.save(partner);
		}

		return ResponseEntity.ok(new OtpResponse("OTP sent successfully", generatedOtp));
	}
	
	@PostMapping("/promos/apply")
	public ResponseEntity<?> applyPromoCode(@RequestBody Map<String, String> request) {
		String code = request.get("code");
		String customerMobile = request.get("mobile"); // 👈 కస్టమర్ మొబైల్ నంబర్‌ను తీసుకోవడం
		
		if (code == null || code.trim().isEmpty()) {
			return ResponseEntity.badRequest().body(Map.of("error", "దయచేసి కూపన్ కోడ్ ఎంటర్ చేయండి."));
		}

		String cleanPromo = code.trim().toUpperCase();

		// 1. ఈ కస్టమర్ ఆల్రెడీ ఈ ప్రోమో కోడ్‌ని గతంలో వాడేశారా లేదా అని చెక్ చేయడం
		if (customerMobile != null && !customerMobile.trim().isEmpty()) {
			boolean alreadyUsedByThisCustomer = orderRepository.existsByCustomerMobileAndPromoCode(customerMobile.trim(), cleanPromo);
			if (alreadyUsedByThisCustomer) {
				return ResponseEntity.badRequest().body(Map.of("error", "ఈ ప్రోమో కోడ్ మీరు ఇప్పటికే ఒకసారి వాడుకున్నారు!"));
			}
		}

		Optional<PromoCode> promoOpt = promoCodeRepository.findByCode(cleanPromo);

		if (promoOpt.isPresent()) {
			PromoCode promo = promoOpt.get();

			// 2. కూపన్ జనరల్‌గా యాక్టివ్‌గా ఉందా లేదా చెక్ చేయడం
			if (!promo.isActive()) {
				return ResponseEntity.badRequest().body(Map.of("error", "ఈ కూపన్ ఎక్స్‌పైర్ అయింది లేదా యాక్టివ్‌లో లేదు."));
			}

			// గమనిక: ఇక్కడ promo.setUsed(true) పెట్టకూడదు. 
			// ఎందుకంటే ఇది గ్లోబల్ గ్లోబల్ అయిపోతుంది. కస్టమర్ ఆర్డర్ ప్లేస్ చేసినప్పుడు 
			// OrderRepository ద్వారా ఆటోమేటిక్‌గా ట్రాక్ చేయబడుతుంది.

			return ResponseEntity.ok(Map.of(
				"status", "success",
				"message", "కూపన్ విజయవంతంగా వర్తింపజేయబడింది!",
				"discount", promo.getDiscount()
			));
		}

		return ResponseEntity.status(404).body(Map.of("error", "తప్పు కూపన్ కోడ్ (Invalid Promo Code)."));
	}

	@PostMapping("/verify-otp")
	public ResponseEntity<?> verifyOtp(@RequestBody AuthRequest request) {
		try {
			String mobile = request.getMobile();
			String otp = request.getOtp();
			String role = request.getRole();

			if (mobile == null || mobile.isEmpty()) {
				return ResponseEntity.badRequest().body(Map.of("error", "Mobile number is required"));
			}

			if (otp == null || otp.isEmpty()) {
				return ResponseEntity.badRequest().body(Map.of("error", "OTP is required"));
			}

			if (role == null || role.isEmpty()) {
				role = "customer";
			}

			if (role.equalsIgnoreCase("partner")) {
				DeliveryPartner partner = partnerRepository.findByMobile(mobile).orElse(null);
				if (partner == null) {
					return ResponseEntity.status(404).body(Map.of("error", "Partner not found. Please register first."));
				}
				
				if (partner.getOtp() == null || !partner.getOtp().equals(otp)) {
					return ResponseEntity.status(400).body(Map.of("error", "Invalid OTP!"));
				}

				partner.setOtp(null);
				DeliveryPartner savedPartner = partnerRepository.save(partner);
				return ResponseEntity.ok(savedPartner);
			}
			else if (role.equalsIgnoreCase("customer")) {
				User user = userRepository.findFirstByMobile(mobile);
				if (user == null) {
					return ResponseEntity.status(404).body(Map.of("error", "User not found. Please register first."));
				}

				if (user.getOtp() == null || !user.getOtp().equals(otp)) {
					return ResponseEntity.status(400).body(Map.of("error", "Invalid OTP!"));
				}

				user.setOtp(null);
				User savedUser = userRepository.save(user);
				return ResponseEntity.ok(savedUser);

			} else if (role.equalsIgnoreCase("shop")) {
				Shop shop = shopRepository.findByMobile(mobile);
				if (shop == null) {
					return ResponseEntity.status(404).body(Map.of("error", "Shop not found. Please register first."));
				}

				if (shop.getOtp() == null || !shop.getOtp().equals(otp)) {
					return ResponseEntity.status(400).body(Map.of("error", "Invalid OTP!"));
				}

				shop.setOtp(null);
				Shop savedShop = shopRepository.save(shop);
				return ResponseEntity.ok(savedShop);
			}

			return ResponseEntity.status(401).body(Map.of("error", "Invalid Role"));

		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.status(500).body(Map.of("error", "Internal Error: " + e.getMessage()));
		}
	}
	private String normalizeMobile10(String raw) {
		if (raw == null) return "";
		String digits = raw.replaceAll("\\D", "");
		return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
	}
}

class AuthRequest {
	private String mobile;
	private String otp;
	private String role;
	private String fullName;
	private String name;
	private String vehicleType;
	private String bikeNumber;
	private String password;
	private String newPassword;
	private String category;
	private String referredByCode;

	public String getMobile() { return mobile; }
	public void setMobile(String mobile) { this.mobile = mobile; }

	public String getOtp() { return otp; }
	public void setOtp(String otp) { this.otp = otp; }

	public String getRole() { return role; }
	public void setRole(String role) { this.role = role; }

	public String getFullName() { return fullName; }
	public void setFullName(String fullName) { this.fullName = fullName; }

	public String getName() { return name; }
	public void setName(String name) { this.name = name; }

	public String getVehicleType() { return vehicleType; }
	public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }

	public String getBikeNumber() { return bikeNumber; }
	public void setBikeNumber(String bikeNumber) { this.bikeNumber = bikeNumber; }

	public String getPassword() { return password; }
	public void setPassword(String password) { this.password = password; }

	public String getNewPassword() {
		return newPassword != null ? newPassword : password;
	}
	public void setNewPassword(String newPassword) { this.newPassword = newPassword; }

	public String getCategory() { return category; }
	public void setCategory(String category) { this.category = category; }

	public String getReferredByCode() { return referredByCode; }
	public void setReferredByCode(String referredByCode) { this.referredByCode = referredByCode; }
}

class OtpResponse {
	public String message;
	public String otp;

	public OtpResponse(String message, String otp) {
		this.message = message;
		this.otp = otp;
	}
}