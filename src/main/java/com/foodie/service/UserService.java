package com.foodie.service;

import com.foodie.model.User;
import com.foodie.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    @Autowired
    private UserRepository userRepository;

    @Transactional
    public User registerUser(User user) {
        if (user == null) {
            return null;
        }

        String digits = user.getMobile() == null ? "" : user.getMobile().replaceAll("\\D", "");
        if (!digits.isEmpty()) {
            user.setMobile(digits.length() > 10 ? digits.substring(digits.length() - 10) : digits);
        }

        User existing = (user.getMobile() != null && !user.getMobile().isBlank())
                ? userRepository.findByMobile(user.getMobile())
                : null;

        // 1. User own referralCode (e.g. FOOD + last 5 digits)
        if (user.getReferralCode() == null || user.getReferralCode().isBlank()) {
            String existingCode = existing != null ? existing.getReferralCode() : null;
            if (existingCode != null && !existingCode.isBlank()) {
                user.setReferralCode(existingCode);
            } else {
                String suffix = digits.length() >= 5 ? digits.substring(digits.length() - 5) : digits;
                user.setReferralCode("FOOD" + suffix);
            }
        } else {
            user.setReferralCode(user.getReferralCode().trim().toUpperCase());
        }

        // 2. Preserve already-saved referredByCode & reward state if user already exists
        if (existing != null) {
            if (existing.getReferredByCode() != null && !existing.getReferredByCode().isBlank()) {
                user.setReferredByCode(existing.getReferredByCode());
            }
            user.setReferralRewardClaimed(existing.isReferralRewardClaimed());
            if (existing.getWalletBalance() != null && (user.getWalletBalance() == null || user.getWalletBalance() == 0.0)) {
                user.setWalletBalance(existing.getWalletBalance());
            }
        }

        // 3. Validate & save incoming referredByCode (block self-referral & invalid code)
        if ((user.getReferredByCode() == null || user.getReferredByCode().isBlank())
                && user.getReferralCode() != null) {
            // Note: if your AuthController sends referral code in a separate DTO field, set it on user.setReferredByCode(...) before calling registerUser
        }

        String incomingRef = user.getReferredByCode();
        if (incomingRef != null && !incomingRef.isBlank()) {
            String normalizedRef = incomingRef.trim().toUpperCase();
            if (normalizedRef.equals(user.getReferralCode())) {
                user.setReferredByCode(null);
            } else {
                User referrer = userRepository.findByReferralCode(normalizedRef);
                if (referrer != null && !normalizedRef.equals(referrer.getReferralCode())) {
                    user.setReferredByCode(null);
                } else if (referrer != null) {
                    user.setReferredByCode(normalizedRef);
                } else {
                    user.setReferredByCode(null);
                }
            }
        }

        if (user.getWalletBalance() == null) {
            user.setWalletBalance(0.0);
        }

        return userRepository.save(user);
    }

    @Transactional
    public void creditReferralBonusOnFirstOrder(String buyerMobile, double rewardAmount) {
        if (buyerMobile == null || buyerMobile.isBlank()) {
            return;
        }
        String cleanBuyerMob = buyerMobile.replaceAll("\\D", "");
        if (cleanBuyerMob.length() > 10) {
            cleanBuyerMob = cleanBuyerMob.substring(cleanBuyerMob.length() - 10);
        }

        User buyer = userRepository.findByMobile(cleanBuyerMob);
        if (buyer == null || buyer.isReferralRewardClaimed()) {
            return;
        }
        String refCode = buyer.getReferredByCode();
        if (refCode == null || refCode.isBlank()) {
            return;
        }

        User referrer = userRepository.findByReferralCode(refCode.trim().toUpperCase());
        if (referrer == null || cleanBuyerMob.equals(referrer.getMobile())) {
            return;
        }

        double bonus = rewardAmount > 0 ? rewardAmount : 20.0;
        double buyerBal = buyer.getWalletBalance() == null ? 0.0 : buyer.getWalletBalance();
        double refBal = referrer.getWalletBalance() == null ? 0.0 : referrer.getWalletBalance();

        buyer.setWalletBalance(buyerBal + bonus);
        buyer.setReferralRewardClaimed(true);
        referrer.setWalletBalance(refBal + bonus);

        userRepository.save(buyer);
        userRepository.save(referrer);
    }
}
