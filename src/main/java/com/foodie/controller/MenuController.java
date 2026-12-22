package com.foodie.controller;

import com.foodie.model.MenuItem;
import com.foodie.repository.MenuRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/food")
@CrossOrigin(origins = "*")
public class MenuController {

	@Autowired
	private MenuRepository menuRepository;

	// ⭐ కస్టమర్ యాప్ కోసం అన్ని మెనూ ఐటమ్స్ తెచ్చే ఎండ్‌పాయింట్
	@GetMapping("/all")
	public ResponseEntity<List<MenuItem>> getAllMenuItems() {
		List<MenuItem> items = menuRepository.findAll();
		return ResponseEntity.ok(items);
	}
	
	// ⭐ కేటగిరీ / ఐటెమ్స్ కోసం ఫాస్ట్ ఫస్ట్-బ్యాచ్ + బ్యాక్‌గ్రౌండ్ పేజింగ్ ఎండ్‌పాయింట్
	@GetMapping("/fast")
	public ResponseEntity<?>getMenuItemsFast(
			@RequestParam(required = false) String category,
			@RequestParam(required = false) Long shopId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "12") int size) {

		int safePage = Math.max(0, page);
		int safeSize = Math.min(Math.max(1, size), 60);

		List<MenuItem> allItems = (shopId != null)
				? menuRepository.findByShopId(shopId)
				: menuRepository.findAll();

		List<MenuItem> filtered = new java.util.ArrayList<>();
		for (MenuItem item : allItems) {
			if (category == null || category.isBlank() || category.equalsIgnoreCase("ALL")) {
				filtered.add(item);
			} else if (item.getCategory() != null && item.getCategory().equalsIgnoreCase(category.trim())) {
				filtered.add(item);
			}
		}

		int fromIndex = safePage * safeSize;
		if (fromIndex >= filtered.size()) {
			java.util.Map<String, Object> emptyBody = new java.util.LinkedHashMap<>();
			emptyBody.put("items", java.util.List.of());
			emptyBody.put("page", safePage);
			emptyBody.put("size", safeSize);
			emptyBody.put("total", filtered.size());
			emptyBody.put("hasMore", false);
			return ResponseEntity.ok(emptyBody);
		}

		int toIndex = Math.min(fromIndex + safeSize, filtered.size());
		List<MenuItem> pageItems = filtered.subList(fromIndex, toIndex);
		boolean hasMore = toIndex < filtered.size();

		java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
		body.put("items", pageItems);
		body.put("page", safePage);
		body.put("size", safeSize);
		body.put("total", filtered.size());
		body.put("hasMore", hasMore);
		return ResponseEntity.ok(body);
	}
	// ⭐ నిర్దిష్టమైన షాప్‌కి కొత్త ఐటమ్ యాడ్ చేసే ఎండ్‌పాయింట్
	@PostMapping("/add/{shopId}")
	public ResponseEntity<?> addMenuItem(@PathVariable Long shopId, @RequestBody MenuItem item) {
		try {
			item.setShopId(shopId);
			if (item.getItemName() != null && item.getName() == null) {
				item.setName(item.getItemName());
			} else if (item.getName() != null && item.getItemName() == null) {
				item.setItemName(item.getName());
			}
			MenuItem saved = menuRepository.save(item);
			return ResponseEntity.ok(saved);
		} catch (Exception e) {
			return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
		}
	}

	// ⭐ షాప్ ఐడీ ఆధారంగా మెనూ తెచ్చే ఎండ్‌పాయింట్
	@GetMapping("/shop/{shopId}")
	public ResponseEntity<List<MenuItem>> getMenuByShop(@PathVariable Long shopId) {
		List<MenuItem> items = menuRepository.findByShopId(shopId);
		return ResponseEntity.ok(items);
	}

	// ⭐ మెనూ ఐటమ్ ధర, పేరు లేదా అవైలబిలిటీని ఎడిట్/అప్‌డేట్ చేసే ఎండ్‌పాయింట్
	@PutMapping("/update/{id}")
	public ResponseEntity<?> updateMenuItem(@PathVariable Long id, @RequestBody MenuItem updatedItem) {
		Optional<MenuItem> itemOpt = menuRepository.findById(id);
		if (itemOpt.isPresent()) {
			MenuItem item = itemOpt.get();

			if (updatedItem.getName() != null)
				item.setName(updatedItem.getName());
			if (updatedItem.getItemName() != null)
				item.setItemName(updatedItem.getItemName());
			if (updatedItem.getPrice() != null)
				item.setPrice(updatedItem.getPrice());
			if (updatedItem.getCategory() != null)
				item.setCategory(updatedItem.getCategory());
			if (updatedItem.getDescription() != null)
				item.setDescription(updatedItem.getDescription());
			if (updatedItem.getImageUrl() != null)
				item.setImageUrl(updatedItem.getImageUrl());
			item.setAvailable(updatedItem.isAvailable());

			// Variant prices (null ఉంటే clear అవుతుంది)
			item.setPrice1Kg(updatedItem.getPrice1Kg());
			item.setPrice500g(updatedItem.getPrice500g());
			item.setPrice250g(updatedItem.getPrice250g());
			item.setPrice100g(updatedItem.getPrice100g());
			item.setHalfPlatePrice(updatedItem.getHalfPlatePrice());
			item.setHasCustomVariants(
					(updatedItem.getPrice1Kg() != null && updatedItem.getPrice1Kg() > 0) ||
					(updatedItem.getPrice500g() != null && updatedItem.getPrice500g() > 0) ||
					(updatedItem.getPrice250g() != null && updatedItem.getPrice250g() > 0) ||
					(updatedItem.getPrice100g() != null && updatedItem.getPrice100g() > 0) ||
					(updatedItem.getHalfPlatePrice() != null && updatedItem.getHalfPlatePrice() > 0)
			);

			MenuItem saved = menuRepository.save(item);
			return ResponseEntity.ok(saved);
		}
		return ResponseEntity.status(404).body("Menu item not found");
	}


	// ⭐ [NEW - Admin Panel Support] అడ్మిన్ ప్యానెల్ నుండి మెనూ ఐటమ్ డిలీట్
	// చేయడానికి
	@DeleteMapping("/delete/{id}")
	public ResponseEntity<?> deleteMenuItem(@PathVariable Long id) {
		if (menuRepository.existsById(id)) {
			menuRepository.deleteById(id);
			return ResponseEntity.ok(Map.of("status", "success", "message", "Menu item deleted successfully"));
		}
		return ResponseEntity.status(404).body(Map.of("error", "Menu item not found"));
	}
	
	// ✅ షాప్ ఓనర్ యాప్ నుండి వచ్చే ఐటెమ్ ఆన్/ఆఫ్ (Out of Stock / In Stock) రిక్వెస్ట్‌ను డేటాబేస్‌లో పర్మినెంట్‌గా సేవ్ చేసే ఎండ్‌పాయింట్
		@PutMapping("/status/{id}")
		public ResponseEntity<?> updateItemStatusByShop(@PathVariable Long id, @RequestBody Map<String, Object> payload) {
			Optional<MenuItem> optionalItem = menuRepository.findById(id);
			if (optionalItem.isPresent()) {
				MenuItem item = optionalItem.get();
				
				// 1. 'available' (boolean) వాల్యూ ఉంటే సెట్ చేయడం
				if (payload.containsKey("available")) {
					item.setAvailable((Boolean) payload.get("available"));
				} 
				// 2. ఒకవేళ 'status' (ON/OFF) స్ట్రింగ్ వస్తే దాన్ని బట్టి boolean మార్చడం
				else if (payload.containsKey("status")) {
					String status = String.valueOf(payload.get("status"));
					item.setAvailable("ON".equalsIgnoreCase(status) || "true".equalsIgnoreCase(status));
				}
				
				// 💾 డేటాబేస్‌లో పర్మినెంట్‌గా సేవ్ చేయడం
				menuRepository.save(item);

				return ResponseEntity.ok(Map.of(
					"status", "SUCCESS", 
					"message", "Item status updated successfully",
					"itemId", id, 
					"available", item.isAvailable()
				));
			} else {
				return ResponseEntity.status(404).body(Map.of("status", "ERROR", "message", "Menu item not found"));
			}
		}

//ఐటెమ్ స్టాక్ స్టేటస్ అప్‌డేట్ చేయడానికి (Available: true/false)
	@PutMapping("/{id}/availability")
	public ResponseEntity<?> updateItemAvailability(@PathVariable Long id, @RequestParam boolean available) {

		Optional<MenuItem> optionalItem = menuRepository.findById(id);
		if (optionalItem.isPresent()) {
			MenuItem item = optionalItem.get();
			item.setAvailable(available);
			menuRepository.save(item);

			return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Item availability updated successfully",
					"itemId", id, "available", available));
		} else {
			return ResponseEntity.status(404).body(Map.of("status", "ERROR", "message", "Menu item not found"));
		}
	}
}