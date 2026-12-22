package com.foodie.model;

import jakarta.persistence.*;

@Entity
@Table(name = "menu_items")
public class MenuItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String itemName;
    private Double price;
    private Double price1Kg;
    private Double price500g;
    private Double price250g;
    private Double price100g;
    private Double halfPlatePrice;
    private Boolean hasCustomVariants;

    private String category;
    @Column(length = 500)
    private String description;
    @Column(columnDefinition = "LONGTEXT")
    private String imageUrl;
    private boolean available = true;

    private Long shopId;

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }

    public Double getPrice() { return price; }
    public void setPrice(Double price) { this.price = price; }

    public Double getPrice1Kg() { return price1Kg; }
    public void setPrice1Kg(Double price1Kg) { this.price1Kg = price1Kg; }

    public Double getPrice500g() { return price500g; }
    public void setPrice500g(Double price500g) { this.price500g = price500g; }

    public Double getPrice250g() { return price250g; }
    public void setPrice250g(Double price250g) { this.price250g = price250g; }

    public Double getPrice100g() { return price100g; }
    public void setPrice100g(Double price100g) { this.price100g = price100g; }

    public Double getHalfPlatePrice() { return halfPlatePrice; }
    public void setHalfPlatePrice(Double halfPlatePrice) { this.halfPlatePrice = halfPlatePrice; }

    public Boolean getHasCustomVariants() { return hasCustomVariants; }
    public void setHasCustomVariants(Boolean hasCustomVariants) { this.hasCustomVariants = hasCustomVariants; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }

    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
}
