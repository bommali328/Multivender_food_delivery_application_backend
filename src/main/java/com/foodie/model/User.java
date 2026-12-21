package com.foodie.model;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class User {

    @Id
    @Column(unique = true, nullable = false)
    private String mobile; // మొబైల్ నంబర్‌ని ప్రైమరీ కీగా వాడటం

    private String name;
    private String email;
    private String password; // ⭐ పాస్‌వర్డ్ లాగిన్ కోసం కొత్తగా యాడ్ చేసిన ఫీల్డ్
    private String role; // "Customer", "ShopOwner", "DeliveryPartner"

    @Column(columnDefinition = "LONGTEXT") // ప్రొఫైల్ ఫోటో బేస్64 లేదా URL సేవ్ చేయడానికి
    private String profilePhoto;

    private String otp; // ఒకవేళ OTP లాగిన్ కూడా ఉంచాలనుకుంటే ఇది పనిచేస్తుంది

    private String referralCode;
    private String referredByCode;
    private boolean referralRewardClaimed = false;

    // కస్టమర్ యాప్ కోసం ఫీల్డ్స్:
    private String deliveryAddress; // యూజర్ సేవ్ చేసుకున్న చివరి అడ్రస్
    private Double latitude;        // మ్యాప్ కోసం లైవ్ లాటిట్యూడ్
    private Double longitude;       // మ్యాప్ కోసం లైవ్ లాంగిట్యూడ్

    private Boolean isActive = true; // యూజర్ స్టేటస్ (Active/Blocked)

    // 🌟 కొత్తగా యాడ్ చేయవలసిన ఫీల్డ్ (అడ్మిన్ యాప్ & వాలెట్ సింక్ కోసం)
    private Double walletBalance = 0.0;

    // 🌟 కొత్తగా యాడ్ చేయవలసిన FCM Token ఫీల్డ్
    @Column(length = 500)
    private String fcmToken;

    // --- Getters and Setters ---

    public String getFcmToken() {
        return fcmToken;
    }

    public void setFcmToken(String fcmToken) {
        this.fcmToken = fcmToken;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getProfilePhoto() {
        return profilePhoto;
    }

    public void setProfilePhoto(String profilePhoto) {
        this.profilePhoto = profilePhoto;
    }

    public String getOtp() {
        return otp;
    }

    public void setOtp(String otp) {
        this.otp = otp;
    }

    public String getReferralCode() {
        return referralCode;
    }

    public void setReferralCode(String referralCode) {
        this.referralCode = referralCode;
    }

    public String getReferredByCode() {
        return referredByCode;
    }

    public void setReferredByCode(String referredByCode) {
        this.referredByCode = referredByCode;
    }

    public boolean isReferralRewardClaimed() {
        return referralRewardClaimed;
    }

    public void setReferralRewardClaimed(boolean referralRewardClaimed) {
        this.referralRewardClaimed = referralRewardClaimed;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public Boolean getActive() {
        return isActive;
    }

    public void setActive(Boolean active) {
        isActive = active;
    }

    // 🌟 walletBalance కోసం Getter మరియు Setter
    public Double getWalletBalance() {
        return walletBalance;
    }

    public void setWalletBalance(Double walletBalance) {
        this.walletBalance = walletBalance;
    }
}