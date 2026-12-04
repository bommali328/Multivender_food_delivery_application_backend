package com.foodie.service;

import com.foodie.model.UserWallet;
import com.foodie.repository.WalletRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Optional;

@Service
public class WalletService {

    @Autowired
    private WalletRepository walletRepository;

    private String validateAndNormalizeMobile(String mobile) {
        if (mobile == null) {
            throw new IllegalArgumentException("Mobile number is required");
        }
        String clean = mobile.trim();
        if (!clean.matches("^\\d{10}$")) {
            throw new IllegalArgumentException("Invalid mobile number: must be exactly 10 digits");
        }
        return clean;
    }

    @Transactional
    public UserWallet getWalletByMobile(String mobile) {
        String cleanMobile = validateAndNormalizeMobile(mobile);

        Optional<UserWallet> optionalWallet = walletRepository.findByMobile(cleanMobile);
        if (optionalWallet.isPresent()) {
            UserWallet existing = optionalWallet.get();
            if (existing.getTransactions() == null) {
                existing.setTransactions(new ArrayList<>());
            } else {
                // Lazy collection ను transaction లోపలే initialize చేయడం
                existing.setTransactions(new ArrayList<>(existing.getTransactions()));
            }
            return existing;
        }

        UserWallet newWallet = new UserWallet();
        newWallet.setMobile(cleanMobile);
        newWallet.setWalletBalance(0.0);
        newWallet.setTransactions(new ArrayList<>());
        return walletRepository.save(newWallet);
    }

    @Transactional
    public UserWallet updateWallet(String mobile, double amount, String transactionDetail) {
        UserWallet wallet = getWalletByMobile(mobile);

        double currentBalance = wallet.getWalletBalance();
        double nextBalance = Math.max(0.0, currentBalance + amount);
        wallet.setWalletBalance(nextBalance);

        if (wallet.getTransactions() == null) {
            wallet.setTransactions(new ArrayList<>());
        }

        if (transactionDetail != null && !transactionDetail.isBlank()) {
            wallet.getTransactions().add(transactionDetail.trim());
        }

        UserWallet saved = walletRepository.save(wallet);
        if (saved.getTransactions() != null) {
            saved.setTransactions(new ArrayList<>(saved.getTransactions()));
        }
        return saved;
    }
}