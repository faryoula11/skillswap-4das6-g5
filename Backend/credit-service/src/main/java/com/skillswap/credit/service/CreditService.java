package com.skillswap.credit.service;

import com.skillswap.credit.dto.*;
import com.skillswap.credit.entity.*;
import com.skillswap.credit.enums.*;
import com.skillswap.credit.exception.*;
import com.skillswap.credit.repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class CreditService {
    private final WalletRepository wallets;
    private final TransactionRepository transactions;
    private final CreditHoldRepository holds;
    private final ProcessedEventRepository events;

    public CreditService(WalletRepository wallets, TransactionRepository transactions,
                         CreditHoldRepository holds, ProcessedEventRepository events) {
        this.wallets = wallets;
        this.transactions = transactions;
        this.holds = holds;
        this.events = events;
    }

    @Transactional
    public WalletResponse myWallet(String userId) {
        if (userId == null || userId.isBlank()) throw new SecurityException("JWT sans identifiant utilisateur");
        Wallet wallet = wallets.findByUserId(userId).orElseGet(() -> {
            try { return wallets.saveAndFlush(Wallet.builder().userId(userId).build()); }
            catch (DataIntegrityViolationException duplicate) {
                return wallets.findByUserId(userId).orElseThrow(() -> duplicate);
            }
        });
        return walletDto(wallet);
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> myTransactions(String userId, TransactionType type, int page, int size) {
        Pageable paging = page(page, size);
        Wallet wallet = wallets.findByUserId(userId).orElse(null);
        if (wallet == null) return Page.empty(paging);
        Page<Transaction> found = type == null ? transactions.findByWalletId(wallet.getId(), paging)
                : transactions.findByWalletIdAndType(wallet.getId(), type, paging);
        return found.map(this::transactionDto);
    }

    @Transactional(readOnly = true)
    public List<HoldResponse> myHolds(String userId) {
        return holds.findForUser(userId).stream().map(this::holdDto).toList();
    }

    @Transactional
    public WalletResponse grant(AdjustmentRequest request) {
        checkPositive(request.amount());
        if (events.existsById(request.eventId())) return walletDto(wallets.findByUserId(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Portefeuille inconnu")));
        Wallet wallet = lockedWallet(request.userId());
        if (events.existsById(request.eventId())) return walletDto(wallet);
        wallet.credit(request.amount());
        transactions.save(tx(wallet, null, TransactionType.ADMIN_ADJUSTMENT, request.amount(),
                "Credit admin: " + Objects.toString(request.description(), "")));
        mark(request.eventId(), "admin.credit");
        return walletDto(wallet);
    }

    @Transactional
    public HoldResponse reserve(HoldRequest request) {
        checkPositive(request.amount());
        if (request.learnerUserId().equals(request.providerUserId()))
            throw new IllegalArgumentException("Un échange exige deux utilisateurs distincts");
        if (events.existsById(request.eventId())) return existingHold(request.exchangeId());
        // Lock both wallets in a deterministic order to avoid deadlocks.
        List<String> ids = new ArrayList<>(List.of(request.learnerUserId(), request.providerUserId()));
        Collections.sort(ids);
        Map<String, Wallet> locked = new HashMap<>();
        for (String id : ids) locked.put(id, lockedWallet(id));
        if (holds.existsByExchangeId(request.exchangeId())) throw new ConflictException("Crédits déjà réservés pour cet échange");
        Wallet learner = locked.get(request.learnerUserId());
        Wallet provider = locked.get(request.providerUserId());
        if (provider.getStatus() != WalletStatus.ACTIVE) throw new ConflictException("Formateur inactif");
        learner.debit(request.amount());
        CreditHold hold = holds.save(CreditHold.builder().exchangeId(request.exchangeId()).learnerWallet(learner)
                .providerWallet(provider).amount(request.amount()).build());
        transactions.save(tx(learner, request.exchangeId(), TransactionType.HOLD, request.amount(), "Réservation de crédits"));
        mark(request.eventId(), "exchange.accepted");
        return holdDto(hold);
    }

    @Transactional
    public HoldResponse release(Long exchangeId, String eventId) {
        if (events.existsById(eventId)) return existingHold(exchangeId);
        CreditHold hold = holds.findWithLockByExchangeId(exchangeId)
                .orElseThrow(() -> new ResourceNotFoundException("Réservation introuvable"));
        if (hold.getStatus() != HoldStatus.HELD) throw new ConflictException("Réservation déjà résolue");
        Wallet provider = lockedWallet(hold.getProviderWallet().getUserId());
        provider.credit(hold.getAmount());
        transactions.save(tx(provider, exchangeId, TransactionType.TRANSFER_IN, hold.getAmount(), "Séance terminée"));
        hold.setStatus(HoldStatus.RELEASED);
        hold.setResolvedAt(LocalDateTime.now());
        mark(eventId, "exchange.completed");
        return holdDto(hold);
    }

    @Transactional
    public HoldResponse refund(Long exchangeId, String eventId) {
        if (events.existsById(eventId)) return existingHold(exchangeId);
        CreditHold hold = holds.findWithLockByExchangeId(exchangeId)
                .orElseThrow(() -> new ResourceNotFoundException("Réservation introuvable"));
        if (hold.getStatus() != HoldStatus.HELD) throw new ConflictException("Réservation déjà résolue");
        Wallet learner = lockedWallet(hold.getLearnerWallet().getUserId());
        learner.refund(hold.getAmount());
        transactions.save(tx(learner, exchangeId, TransactionType.REFUND, hold.getAmount(), "Remboursement échange"));
        hold.setStatus(HoldStatus.REFUNDED);
        hold.setResolvedAt(LocalDateTime.now());
        mark(eventId, "exchange.cancelled");
        return holdDto(hold);
    }

    private HoldResponse existingHold(Long exchangeId) {
        return holdDto(holds.findByExchangeId(exchangeId)
                .orElseThrow(() -> new ResourceNotFoundException("Réservation introuvable")));
    }
    private Wallet lockedWallet(String userId) {
        return wallets.findWithLockByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Portefeuille introuvable pour utilisateur " + userId));
    }
    private void mark(String id, String eventType) {
        if (id == null || id.isBlank() || id.length() > 64) throw new IllegalArgumentException("eventId invalide (1..64)");
        events.save(ProcessedEvent.builder().eventId(id).eventType(eventType).build());
    }
    private void checkPositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2)
            throw new IllegalArgumentException("Montant positif avec au plus 2 décimales attendu");
    }
    private Pageable page(int number, int size) {
        if (number < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Pagination invalide");
        return PageRequest.of(number, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
    }
    private Transaction tx(Wallet w, Long exchangeId, TransactionType type, BigDecimal amount, String description) {
        return Transaction.builder().wallet(w).exchangeId(exchangeId).type(type).amount(amount)
                .balanceAfter(w.getBalance()).status(TransactionStatus.COMPLETED).description(description).build();
    }
    private WalletResponse walletDto(Wallet w) {
        return new WalletResponse(w.getId(), w.getUserId(), w.getBalance(), w.getTotalEarned(), w.getTotalSpent(), w.getStatus());
    }
    private TransactionResponse transactionDto(Transaction t) {
        return new TransactionResponse(t.getId(), t.getExchangeId(), t.getType(), t.getAmount(),
                t.getBalanceAfter(), t.getStatus(), t.getDescription(), t.getCreatedAt());
    }
    private HoldResponse holdDto(CreditHold h) {
        return new HoldResponse(h.getExchangeId(), h.getLearnerWallet().getUserId(),
                h.getProviderWallet().getUserId(), h.getAmount(), h.getStatus());
    }
}
