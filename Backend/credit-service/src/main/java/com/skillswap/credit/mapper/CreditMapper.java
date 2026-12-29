package com.skillswap.credit.mapper;

import com.skillswap.credit.dto.HoldResponse;
import com.skillswap.credit.dto.TransactionResponse;
import com.skillswap.credit.dto.WalletResponse;
import com.skillswap.credit.dto.WalletSummaryResponse;
import com.skillswap.credit.entity.CreditHold;
import com.skillswap.credit.entity.Transaction;
import com.skillswap.credit.entity.Wallet;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class CreditMapper {

    public WalletResponse toWalletResponse(Wallet wallet) {
        return new WalletResponse(
                wallet.getId(),
                wallet.getUserId(),
                wallet.getBalance(),
                wallet.getTotalEarned(),
                wallet.getTotalSpent(),
                wallet.getStatus(),
                wallet.getCreatedAt(),
                wallet.getUpdatedAt()
        );
    }

    public WalletSummaryResponse toWalletSummaryResponse(
            Wallet wallet,
            BigDecimal heldBalance,
            BigDecimal lowBalanceThreshold,
            long activeHoldsCount
    ) {
        BigDecimal safeHeld = heldBalance != null ? heldBalance : BigDecimal.ZERO;
        BigDecimal available = wallet.getBalance();
        boolean isLow = available.compareTo(lowBalanceThreshold) <= 0;
        return new WalletSummaryResponse(
                wallet.getId(),
                wallet.getUserId(),
                available,
                safeHeld,
                available.add(safeHeld),
                wallet.getTotalEarned(),
                wallet.getTotalSpent(),
                wallet.getStatus(),
                isLow,
                lowBalanceThreshold,
                activeHoldsCount,
                wallet.getCreatedAt(),
                wallet.getUpdatedAt()
        );
    }

    public TransactionResponse toTransactionResponse(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getWallet().getId(),
                transaction.getExchangeId(),
                transaction.getType(),
                transaction.getAmount(),
                transaction.getBalanceAfter(),
                transaction.getStatus(),
                transaction.getDescription(),
                transaction.getCreatedAt()
        );
    }

    public HoldResponse toHoldResponse(CreditHold hold) {
        return new HoldResponse(
                hold.getId(),
                hold.getExchangeId(),
                hold.getLearnerWallet().getUserId(),
                hold.getProviderWallet().getUserId(),
                hold.getAmount(),
                hold.getStatus(),
                hold.getCreatedAt(),
                hold.getResolvedAt()
        );
    }
}
