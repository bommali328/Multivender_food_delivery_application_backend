package com.foodie.service;

import com.foodie.model.UserWallet;
import com.foodie.repository.WalletRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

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

    // చెల్లుబాటు అయ్యే 10-అంకెల మొబైల్ నంబర్‌తో వాలెట్ తెచ్చుకోవడం (లేకపోతే కొత్తది క్రియేట్ చేయడం)
    public UserWallet getWalletByMobile(String mobile) {
        String cleanMobile = validateAndNormalizeMobile(mobile);

        Optional<UserWallet> optionalWallet = walletRepository.findByMobile(cleanMobile);
        if (optionalWallet.isPresent()) {
            UserWallet existing = optionalWallet.get();
            if (existing.getTransactions() == null) {
                existing.setTransactions(new ArrayList<>());
            }
            return existing;
        }

        UserWallet newWallet = new UserWallet();
        newWallet.setMobile(cleanMobile);
        newWallet.setWalletBalance(0.0);
        newWallet.setTransactions(new ArrayList<>());
        return walletRepository.save(newWallet);
    }

    // వాలెట్ బ్యాలెన్స్ మరియు ట్రాన్సాక్షన్ అప్‌డేట్ చేయడం
    public UserWallet updateWallet(String mobile, double amount, String transactionDetail) {
        UserWallet wallet = getWalletByMobile(mobile);

        // బ్యాలెన్స్ అప్‌డేట్
        wallet.setWalletBalance(wallet.getWalletBalance() + amount);

        if (wallet.getTransactions() == null) {
            wallet.setTransactions(new ArrayList<>());
        }

        if (transactionDetail != null && !transactionDetail.isBlank()) {
            wallet.getTransactions().add(transactionDetail.trim());
        }

        return walletRepository.save(wallet);
    }
}