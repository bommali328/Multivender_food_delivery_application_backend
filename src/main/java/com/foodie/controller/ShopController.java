package com.foodie.controller;

import com.foodie.model.MenuItem;
import com.foodie.model.Shop;
import org.springframework.http.MediaType;
import com.foodie.repository.ShopRepository;
import com.foodie.service.ShopService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/shop")
@CrossOrigin(origins = "*")
public class ShopController {

	@Autowired
	private ShopRepository shopRepository;

	@Autowired
	private ShopService shopService;
	
	@Autowired
    private com.foodie.repository.MenuRepository menuRepository;

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

	private static final String UPLOAD_DIR = "uploads/";

	// 1. కొత్త షాప్ రిజిస్ట్రేషన్ (GPS కోఆర్డినేట్స్ & అడ్రస్‌తో సహా)
	@PostMapping("/register")
	public ResponseEntity<?> registerShop(@RequestBody Shop shop, @RequestParam(required = false) Long ownerId) {
		try {
			if (shop.getMobile() == null || shop.getMobile().trim().isEmpty()) {
				return ResponseEntity.badRequest().body("Mobile number is required");
			}

			// మొబైల్ నంబర్ ఇప్పటికే రిజిస్టర్ అయిందా లేదా చెక్ చేయడం
			Shop existingShop = shopRepository.findByMobile(shop.getMobile());
			if (existingShop != null) {
				return ResponseEntity.badRequest().body("ఈ మొబైల్ నంబర్తో ఇప్పటికే షాప్ రిజిస్టర్ చేయబడింది.");
			}

			// ఒకవేళ category నల్ గా వస్తే బై డిఫాల్ట్ 'FOOD' సెట్ చేయడం
			if (shop.getCategory() == null || shop.getCategory().trim().isEmpty()) {
				shop.setCategory("FOOD");
			}

			Shop savedShop = shopService.registerShop(shop);
			return ResponseEntity.ok(savedShop);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.status(500).body("Registration Error: " + e.getMessage());
		}
	}

	// 2. అన్ని షాప్స్‌ను కస్టమర్ యాప్‌కి పంపడానికి (సర్వీస్ ద్వారా కాల్ చేయబడుతుంది)
	// 2. అన్ని షాప్స్‌ను (లేదా page/size ఇస్తే ఫాస్ట్ బ్యాచ్‌ను) కస్టమర్ యాప్‌కి పంపడానికి
		@GetMapping(value = "/all", produces = MediaType.APPLICATION_JSON_VALUE)
		public ResponseEntity<?> getAllShops(
				@RequestParam(required = false) String category,
				@RequestParam(required = false) Integer page,
				@RequestParam(required = false) Integer size) {

			List<Shop> shops = shopService.getAllShops();

			if (category != null && !category.isBlank() && !category.equalsIgnoreCase("ALL")) {
				String targetCategory = category.trim();
				List<Shop> filtered = new ArrayList<>();
				for (Shop s : shops) {
					if (s.getCategory() != null && s.getCategory().equalsIgnoreCase(targetCategory)) {
						filtered.add(s);
					}
				}
				shops = filtered;
			}

			// page మరియు size పంపకపోతే మునుపటిలాగే పూర్తి List<Shop> రిటర్న్ అవుతుంది
			if (page == null && size == null) {
				return ResponseEntity.ok(shops);
			}

			int safePage = Math.max(0, page != null ? page : 0);
			int safeSize = Math.min(Math.max(1, size != null ? size : 8), 50);

			int fromIndex = safePage * safeSize;
			if (fromIndex >= shops.size()) {
				return ResponseEntity.ok(Map.of(
						"shops", List.of(),
						"page", safePage,
						"size", safeSize,
						"total", shops.size(),
						"hasMore", false
				));
			}

			int toIndex = Math.min(fromIndex + safeSize, shops.size());
			List<Shop> pageShops = shops.subList(fromIndex, toIndex);
			boolean hasMore = toIndex < shops.size();

			return ResponseEntity.ok(Map.of(
					"shops", pageShops,
					"page", safePage,
					"size", safeSize,
					"total", shops.size(),
					"hasMore", hasMore
			));
		}

	// 3. షాప్ ఐడీ ద్వారా ప్రొఫైల్ వివరాలు పొందడానికి
	@GetMapping("/{id}")
	public ResponseEntity<?> getShopProfile(@PathVariable Long id) {
		Optional<Shop> shop = shopService.getShopById(id);
		if (shop.isPresent()) {
			return ResponseEntity.ok(shop.get());
		}
		return ResponseEntity.status(404).body("Shop not found");
	}

	// 4. బ్యాంక్ & UPI వివరాలు అప్‌డేట్ చేయడానికి
	@PutMapping("/bank-details/{id}")
	public ResponseEntity<?> updateBankDetails(@PathVariable Long id, @RequestBody Shop bankDetails) {
		Shop updated = shopService.updateBankDetails(id, bankDetails);
		if (updated != null) {
			return ResponseEntity.ok(updated);
		}
		return ResponseEntity.status(404).body("Shop not found");
	}
	
	// 2b. ఫాస్ట్ ఫస్ట్-బ్యాచ్ షాప్స్ కోసం (/api/shop/fast)
    @GetMapping(value = "/fast", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> getFastShops(
            @RequestParam(required = false) String category,
            @RequestParam(required = false, defaultValue = "0") Integer page,
            @RequestParam(required = false, defaultValue = "8") Integer size) {
        return getAllShops(category, page, size);
    }

	// 5. షాప్ ప్రొఫైల్ ఎడిట్ / అప్‌డేట్ చేయడానికి
	@PutMapping("/profile/{id}")
	public ResponseEntity<?> updateShopProfile(@PathVariable Long id, @RequestBody Shop updatedDetails) {
		Optional<Shop> shopOpt = shopRepository.findById(id);
		if (shopOpt.isPresent()) {
			Shop shop = shopOpt.get();

			if (updatedDetails.getShopName() != null)
				shop.setShopName(updatedDetails.getShopName());
			if (updatedDetails.getOwnerName() != null)
				shop.setOwnerName(updatedDetails.getOwnerName());
			if (updatedDetails.getMobile() != null)
				shop.setMobile(updatedDetails.getMobile());
			if (updatedDetails.getCategory() != null)
				shop.setCategory(updatedDetails.getCategory());
			if (updatedDetails.getAddress() != null)
				shop.setAddress(updatedDetails.getAddress());
			if (updatedDetails.getFssaiLicense() != null)
				shop.setFssaiLicense(updatedDetails.getFssaiLicense());
			if (updatedDetails.getImageUrl() != null)
				shop.setImageUrl(updatedDetails.getImageUrl());

			Shop savedShop = shopRepository.save(shop);
			return ResponseEntity.ok(savedShop);
		}
		return ResponseEntity.status(404).body("Shop not found");
	}

	// 6. షాప్ ఫోటోలు అప్‌లోడ్ చేయడానికి
	@PostMapping("/update-images/{id}")
	public ResponseEntity<?> updateShopImages(@PathVariable Long id,
			@RequestParam(value = "mainImage", required = false) MultipartFile mainImage,
			@RequestParam(value = "galleryImages", required = false) List<MultipartFile> galleryImages) {

		Optional<Shop> shopOpt = shopRepository.findById(id);
		if (!shopOpt.isPresent()) {
			return ResponseEntity.status(404).body("Shop not found");
		}

		Shop shop = shopOpt.get();

		try {
			File directory = new File(UPLOAD_DIR);
			if (!directory.exists()) {
				directory.mkdirs();
			}

			// మెయిನ್ కవర్ ఇమేజ్ సేవ్ చేయడం
			if (mainImage != null && !mainImage.isEmpty()) {
				String mainFileName = System.currentTimeMillis() + "_" + mainImage.getOriginalFilename();
				Path mainPath = Paths.get(UPLOAD_DIR + mainFileName);
				Files.write(mainPath, mainImage.getBytes());
				shop.setImageUrl("/uploads/" + mainFileName);
			}

			// గ్యాలరీ ఫోటోలను సేవ్ చేయడం
			if (galleryImages != null && !galleryImages.isEmpty()) {
				List<String> imageUrls = shop.getAdditionalImages();
				if (imageUrls == null) {
					imageUrls = new ArrayList<>();
				}

				for (MultipartFile file : galleryImages) {
					if (!file.isEmpty()) {
						String fileName = System.currentTimeMillis() + "_" + file.getOriginalFilename();
						Path path = Paths.get(UPLOAD_DIR + fileName);
						Files.write(path, file.getBytes());
						imageUrls.add("/uploads/" + fileName);
					}
				}
				shop.setAdditionalImages(imageUrls);
			}

			Shop savedShop = shopRepository.save(shop);
			return ResponseEntity.ok(savedShop);

		} catch (Exception e) {
			return ResponseEntity.status(500).body("Error uploading images: " + e.getMessage());
		}
	}
	
	// 7. షాప్ ఓపెన్ లేదా క్లోజ్ స్టేటస్ మార్చడానికి (Toggle Shop Open/Close)
	@PutMapping("/status/toggle/{id}")
	public ResponseEntity<?> toggleShopOpenStatus(@PathVariable Long id, @RequestParam boolean shopOpen) {
		Optional<Shop> shopOpt = shopRepository.findById(id);
		if (shopOpt.isPresent()) {
			Shop shop = shopOpt.get();
			shop.setShopOpen(shopOpen);
			shopRepository.save(shop);
			return ResponseEntity.ok(Map.of(
				"status", "success", 
				"message", "Shop open status updated successfully",
				"shopOpen", shop.isShopOpen()
			));
		}
		return ResponseEntity.status(404).body("Shop not found");
	}
	
	// 8. షాప్ ఓనర్ FCM టోకెన్ అప్‌డేట్ చేయడానికి (Fixed Path)
	@PostMapping("/update-fcm-token")
	public ResponseEntity<?> updateShopFcmToken(@RequestBody Map<String, Object> payload) {
	    try {
	        Object rawShopId = payload.get("shopId");
	        String mobile = payload.get("mobile") != null ? payload.get("mobile").toString().trim() : "";
	        String fullMobile = payload.get("fullMobile") != null ? payload.get("fullMobile").toString().trim() : "";
	        String fcmToken = payload.get("fcmToken") != null ? payload.get("fcmToken").toString().trim() : "";

	        if (fcmToken.isEmpty()) {
	            return ResponseEntity.badRequest().body(Map.of("error", "fcmToken is required"));
	        }

	        Optional<Shop> shopOpt = Optional.empty();
	        if (rawShopId != null && !rawShopId.toString().isBlank()) {
	            Long parsedId = Long.parseLong(rawShopId.toString().trim());
	            shopOpt = shopRepository.findById(parsedId);
	        }

	        Shop targetShop = shopOpt.orElse(null);
	        if (targetShop == null && !fullMobile.isEmpty()) {
	            targetShop = shopRepository.findByMobile(fullMobile);
	        }
	        if (targetShop == null && !mobile.isEmpty()) {
	            targetShop = shopRepository.findByMobile("+91" + mobile);
	            if (targetShop == null) {
	                targetShop = shopRepository.findByMobile(mobile);
	            }
	        }

	        if (targetShop == null) {
	            return ResponseEntity.status(404).body(Map.of("error", "Shop not found for FCM token update"));
	        }

	        targetShop.setFcmToken(fcmToken);
	        shopRepository.save(targetShop);
	        System.out.println("✅ Saved FCM token for Shop ID " + targetShop.getId() + " (" + targetShop.getShopName() + ")");

	        return ResponseEntity.ok(Map.of(
	            "status", "success",
	            "shopId", targetShop.getId(),
	            "message", "Shop FCM token updated successfully"
	        ));
	    } catch (Exception e) {
	        e.printStackTrace();
	        return ResponseEntity.status(500).body(Map.of("error", "Failed to update FCM token: " + e.getMessage()));
	    }
	}

	// ==========================================
	// 🛡️ ADMIN PANEL ENDPOINTS
	// ==========================================

	// 10. అడ్మిన్ ప్యానెల్ కోసం: షాప్ యాక్టివ్ / డియాక్టివ్ స్టేటస్ మార్చడానికి
	@PutMapping("/admin/status/{id}")
	public ResponseEntity<?> adminToggleShopStatus(@PathVariable Long id, @RequestParam boolean active) {
		Optional<Shop> shopOpt = shopRepository.findById(id);
		if (shopOpt.isPresent()) {
			Shop shop = shopOpt.get();
			shop.setActive(active);
			shopRepository.save(shop);
			return ResponseEntity
					.ok(java.util.Map.of("status", "success", "message", "Shop active status updated to: " + active));
		}
		return ResponseEntity.status(404).body("Shop not found");
	}
}