package com.skillswap.credit.service;

import com.skillswap.credit.config.CreditRules;
import com.skillswap.credit.dto.*;
import com.skillswap.credit.entity.*;
import com.skillswap.credit.enums.*;
import com.skillswap.credit.exception.*;
import com.skillswap.credit.mapper.CreditMapper;
import com.skillswap.credit.messaging.event.*;
import com.skillswap.credit.repository.*;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class CreditService {

    private final WalletRepository wallets;
    private final TransactionRepository transactions;
    private final CreditHoldRepository holds;
    private final ProcessedEventRepository events;
    private final CreditMapper mapper;
    private final ApplicationEventPublisher domainEvents;
    /** Bonus de bienvenue et seuil de solde faible, rechargeables à chaud (Config Server + /actuator/refresh). */
    private final CreditRules rules;

    @Autowired
    public CreditService(
            WalletRepository wallets,
            TransactionRepository transactions,
            CreditHoldRepository holds,
            ProcessedEventRepository events,
            CreditMapper mapper,
            ApplicationEventPublisher domainEvents,
            CreditRules rules
    ) {
        this.wallets = wallets;
        this.transactions = transactions;
        this.holds = holds;
        this.events = events;
        this.mapper = mapper;
        this.domainEvents = domainEvents;
        this.rules = rules;
    }

    /** Constructeur des tests unitaires : règles fixes, sans Spring. */
    public CreditService(
            WalletRepository wallets,
            TransactionRepository transactions,
            CreditHoldRepository holds,
            ProcessedEventRepository events,
            CreditMapper mapper,
            ApplicationEventPublisher domainEvents,
            BigDecimal welcomeBonus,
            BigDecimal lowBalanceThreshold
    ) {
        this(wallets, transactions, holds, events, mapper, domainEvents,
                new CreditRules(welcomeBonus, lowBalanceThreshold, "Welcome to SkillSwap Credit Service", 168));
    }

    @Transactional
    public WalletResponse myWallet(String userId) {
        Wallet wallet = getOrCreateWallet(userId, rules.welcomeBonus(), "Bonus de bienvenue SkillSwap");
        return mapper.toWalletResponse(wallet);
    }

    @Transactional
    public WalletSummaryResponse myWalletSummary(String userId) {
        Wallet wallet = getOrCreateWallet(userId, rules.welcomeBonus(), "Bonus de bienvenue SkillSwap");
        BigDecimal held = holds.sumActiveHeldAmountForLearner(userId);
        long activeCount = holds.countByLearnerWalletUserIdAndStatus(userId, HoldStatus.HELD);
        return mapper.toWalletSummaryResponse(wallet, held, rules.lowBalanceThreshold(), activeCount);
    }

    @Transactional
    public BalanceCheckResponse checkMyBalance(String userId, BigDecimal requiredAmount) {
        checkPositive(requiredAmount);
        Wallet wallet = getOrCreateWallet(userId, rules.welcomeBonus(), "Bonus de bienvenue SkillSwap");
        return new BalanceCheckResponse(
                userId,
                requiredAmount,
                wallet.getBalance(),
                wallet.canDebit(requiredAmount),
                wallet.isActive()
        );
    }

    @Transactional(readOnly = true)
    public CreditStatsResponse getCreditStatistics() {
        return new CreditStatsResponse(
                wallets.count(),
                wallets.countByStatus(WalletStatus.ACTIVE),
                wallets.countByStatus(WalletStatus.FROZEN),
                wallets.countByStatus(WalletStatus.CLOSED),
                wallets.sumAllBalances(),
                holds.sumAllActiveHeldAmount(),
                holds.countByStatus(HoldStatus.HELD),
                transactions.count()
        );
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> myTransactions(
            String userId,
            TransactionType type,
            Long exchangeId,
            LocalDate startDate,
            LocalDate endDate,
            int page,
            int size
    ) {
        assertValidUserId(userId);
        Pageable paging = page(page, size);
        Wallet wallet = wallets.findByUserId(userId).orElse(null);
        if (wallet == null) {
            return Page.empty(paging);
        }
        return findWalletTransactions(wallet.getId(), type, exchangeId, startDate, endDate, paging);
    }

    @Transactional(readOnly = true)
    public List<HoldResponse> myHolds(String userId, HoldStatus status) {
        assertValidUserId(userId);
        List<CreditHold> found = status == null
                ? holds.findForUser(userId)
                : holds.findForUserByStatus(userId, status);
        return found.stream().map(mapper::toHoldResponse).toList();
    }

    @Transactional(readOnly = true)
    public HoldResponse getHoldByExchangeId(Long exchangeId, String callerUserId, boolean isAdmin) {
        CreditHold hold = holds.findByExchangeId(exchangeId)
                .orElseThrow(() -> new ResourceNotFoundException("Réservation introuvable pour l'échange " + exchangeId));
        assertHoldAccess(hold, callerUserId, isAdmin);
        return mapper.toHoldResponse(hold);
    }

    // ---- CRUD Administration ----

    @Transactional(readOnly = true)
    public Page<WalletResponse> listWallets(WalletStatus status, String search, int page, int size) {
        Pageable paging = page(page, size);
        String query = search == null ? "" : search.trim();
        Page<Wallet> result;
        if (status != null && !query.isEmpty()) {
            result = wallets.findByStatusAndUserIdContainingIgnoreCase(status, query, paging);
        } else if (status != null) {
            result = wallets.findByStatus(status, paging);
        } else if (!query.isEmpty()) {
            result = wallets.findByUserIdContainingIgnoreCase(query, paging);
        } else {
            result = wallets.findAll(paging);
        }
        return result.map(mapper::toWalletResponse);
    }

    @Transactional
    public WalletResponse createWallet(CreateWalletRequest request) {
        assertValidUserId(request.userId());
        if (wallets.existsByUserId(request.userId())) {
            throw new ConflictException("Un portefeuille existe déjà pour l'utilisateur " + request.userId());
        }
        BigDecimal initial = request.initialCredits() != null ? request.initialCredits() : rules.welcomeBonus();
        Wallet wallet = createWalletInternal(request.userId(), initial,
                request.initialCredits() != null ? "Initialisation administrateur" : "Bonus de bienvenue SkillSwap");
        return mapper.toWalletResponse(wallet);
    }

    @Transactional(readOnly = true)
    public WalletResponse getWalletByUserId(String userId) {
        assertValidUserId(userId);
        Wallet wallet = wallets.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Portefeuille introuvable pour utilisateur " + userId));
        return mapper.toWalletResponse(wallet);
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getWalletTransactions(
            String userId,
            TransactionType type,
            Long exchangeId,
            LocalDate startDate,
            LocalDate endDate,
            int page,
            int size
    ) {
        assertValidUserId(userId);
        Wallet wallet = wallets.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Portefeuille introuvable pour utilisateur " + userId));
        return findWalletTransactions(wallet.getId(), type, exchangeId, startDate, endDate, page(page, size));
    }

    @Transactional
    public WalletResponse updateWalletStatus(String userId, WalletStatus status, String reason) {
        assertValidUserId(userId);
        if (status == null) {
            throw new IllegalArgumentException("Le statut est obligatoire");
        }
        Wallet wallet = lockedWallet(userId);
        switch (status) {
            case ACTIVE -> wallet.unfreeze();
            case FROZEN -> wallet.freeze();
            case CLOSED -> wallet.close();
        }
        return mapper.toWalletResponse(wallets.save(wallet));
    }

    @Transactional
    public void closeWallet(String userId) {
        assertValidUserId(userId);
        Wallet wallet = lockedWallet(userId);
        wallet.close();
        wallets.save(wallet);
    }

    @Transactional
    public WalletResponse grant(AdjustmentRequest request) {
        checkPositive(request.amount());
        if (events.existsById(request.eventId())) {
            return mapper.toWalletResponse(wallets.findByUserId(request.userId())
                    .orElseThrow(() -> new ResourceNotFoundException("Portefeuille inconnu")));
        }
        Wallet wallet = lockedWallet(request.userId());
        wallet.credit(request.amount());
        transactions.save(tx(wallet, null, TransactionType.ADMIN_ADJUSTMENT, request.amount(),
                formatAdminDesc("Crédit admin", request.description())));
        mark(request.eventId(), "admin.credit");
        return mapper.toWalletResponse(wallet);
    }

    @Transactional
    public WalletResponse topup(String userId, AdminTopupRequest request) {
        String eventId = (request.eventId() != null && !request.eventId().isBlank())
                ? request.eventId()
                : "topup-" + UUID.randomUUID();
        return grant(new AdjustmentRequest(userId, request.amount(), eventId, request.description()));
    }

    @Transactional
    public WalletResponse deduct(String userId, AdminTopupRequest request) {
        checkPositive(request.amount());
        String eventId = (request.eventId() != null && !request.eventId().isBlank())
                ? request.eventId()
                : "deduct-" + UUID.randomUUID();
        if (events.existsById(eventId)) {
            return mapper.toWalletResponse(wallets.findByUserId(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Portefeuille inconnu")));
        }
        Wallet wallet = lockedWallet(userId);
        wallet.debit(request.amount());
        transactions.save(tx(wallet, null, TransactionType.ADMIN_ADJUSTMENT, request.amount(),
                formatAdminDesc("Débit admin", request.description())));
        mark(eventId, "admin.debit");
        publishLowBalanceIfNeeded(wallet);
        return mapper.toWalletResponse(wallet);
    }

    // ---- Escrow (Blocage / Libération / Remboursement) ----

    @Transactional
    public HoldResponse reserve(HoldRequest request) {
        checkPositive(request.amount());
        if (request.learnerUserId().equals(request.providerUserId())) {
            throw new IllegalArgumentException("Un échange exige deux utilisateurs distincts");
        }
        if (events.existsById(request.eventId())) {
            return existingHold(request.exchangeId());
        }
        // Verrouillage dans un ordre déterministe pour éviter tout deadlock.
        List<String> ids = new ArrayList<>(List.of(request.learnerUserId(), request.providerUserId()));
        Collections.sort(ids);
        Map<String, Wallet> locked = new HashMap<>();
        for (String id : ids) {
            locked.put(id, lockedWallet(id));
        }
        if (holds.existsByExchangeId(request.exchangeId())) {
            throw new ConflictException("Crédits déjà réservés pour cet échange");
        }
        Wallet learner = locked.get(request.learnerUserId());
        Wallet provider = locked.get(request.providerUserId());
        if (provider.getStatus() != WalletStatus.ACTIVE) {
            throw new ConflictException("Formateur inactif");
        }
        learner.debit(request.amount());
        CreditHold hold = holds.save(CreditHold.builder()
                .exchangeId(request.exchangeId())
                .learnerWallet(learner)
                .providerWallet(provider)
                .amount(request.amount())
                .build());
        transactions.save(tx(learner, request.exchangeId(), TransactionType.HOLD, request.amount(),
                "Réservation de crédits pour l'échange #" + request.exchangeId()));
        mark(request.eventId(), "exchange.accepted");
        publishLowBalanceIfNeeded(learner);
        return mapper.toHoldResponse(hold);
    }

    @Transactional
    public HoldResponse release(Long exchangeId, String eventId) {
        return releaseAuthorized(exchangeId, eventId, null, true);
    }

    @Transactional
    public HoldResponse releaseAuthorized(Long exchangeId, String eventId, String callerUserId, boolean isAdmin) {
        if (events.existsById(eventId)) {
            HoldResponse existing = existingHold(exchangeId);
            if (!isAdmin && !existing.learnerUserId().equals(callerUserId) && !existing.providerUserId().equals(callerUserId)) {
                throw new SecurityException("Vous n'êtes pas autorisé à libérer cette réservation");
            }
            return existing;
        }
        CreditHold hold = holds.findWithLockByExchangeId(exchangeId)
                .orElseThrow(() -> new ResourceNotFoundException("Réservation introuvable"));
        assertHoldAccess(hold, callerUserId, isAdmin);
        if (hold.getStatus() != HoldStatus.HELD) {
            throw new ConflictException("Réservation déjà résolue");
        }
        Wallet learner = hold.getLearnerWallet();
        Wallet provider = lockedWallet(hold.getProviderWallet().getUserId());
        provider.credit(hold.getAmount());
        transactions.save(tx(learner, exchangeId, TransactionType.TRANSFER_OUT, hold.getAmount(),
                "Transfert confirmé vers l'enseignant (échange #" + exchangeId + ")"));
        transactions.save(tx(provider, exchangeId, TransactionType.TRANSFER_IN, hold.getAmount(),
                "Crédits reçus pour séance terminée (échange #" + exchangeId + ")"));
        hold.setStatus(HoldStatus.RELEASED);
        hold.setResolvedAt(LocalDateTime.now());
        mark(eventId, "exchange.completed");
        domainEvents.publishEvent(new CreditTransferredEvent(
                UUID.randomUUID().toString(),
                exchangeId,
                learner.getUserId(),
                provider.getUserId(),
                hold.getAmount(),
                Instant.now()
        ));
        return mapper.toHoldResponse(hold);
    }

    @Transactional
    public HoldResponse refund(Long exchangeId, String eventId) {
        return refundAuthorized(exchangeId, eventId, null, true);
    }

    @Transactional
    public HoldResponse refundAuthorized(Long exchangeId, String eventId, String callerUserId, boolean isAdmin) {
        if (events.existsById(eventId)) {
            HoldResponse existing = existingHold(exchangeId);
            if (!isAdmin && !existing.learnerUserId().equals(callerUserId) && !existing.providerUserId().equals(callerUserId)) {
                throw new SecurityException("Vous n'êtes pas autorisé à rembourser cette réservation");
            }
            return existing;
        }
        CreditHold hold = holds.findWithLockByExchangeId(exchangeId)
                .orElseThrow(() -> new ResourceNotFoundException("Réservation introuvable"));
        assertHoldAccess(hold, callerUserId, isAdmin);
        if (hold.getStatus() != HoldStatus.HELD) {
            throw new ConflictException("Réservation déjà résolue");
        }
        Wallet learner = lockedWallet(hold.getLearnerWallet().getUserId());
        learner.refund(hold.getAmount());
        transactions.save(tx(learner, exchangeId, TransactionType.REFUND, hold.getAmount(),
                "Remboursement échange annulé #" + exchangeId));
        hold.setStatus(HoldStatus.REFUNDED);
        hold.setResolvedAt(LocalDateTime.now());
        mark(eventId, "exchange.cancelled");
        domainEvents.publishEvent(new CreditRefundedEvent(
                UUID.randomUUID().toString(),
                exchangeId,
                learner.getUserId(),
                hold.getAmount(),
                Instant.now()
        ));
        return mapper.toHoldResponse(hold);
    }

    // ---- Traitement des événements RabbitMQ entrants ----

    @Transactional
    public void handleUserRegistered(UserRegisteredEvent event) {
        String eventId = normalizeEventId(event.eventId());
        if (events.existsById(eventId)) {
            return;
        }
        String userId = event.resolvedUserId();
        assertValidUserId(userId);
        getOrCreateWallet(userId, rules.welcomeBonus(), "Bonus de bienvenue SkillSwap");
        mark(eventId, "user.registered");
    }

    @Transactional
    public void handleUserDeleted(UserDeletedEvent event) {
        String eventId = normalizeEventId(event.eventId());
        if (events.existsById(eventId)) {
            return;
        }
        String userId = event.resolvedUserId();
        if (userId != null && !userId.isBlank()) {
            wallets.findWithLockByUserId(userId).ifPresent(w -> {
                w.close();
                wallets.save(w);
            });
        }
        mark(eventId, "user.deleted");
    }

    @Transactional
    public void handleExchangeCompleted(ExchangeCompletedEvent event) {
        String eventId = normalizeEventId(event.eventId());
        if (events.existsById(eventId) || event.exchangeId() == null) {
            return;
        }
        Optional<CreditHold> opt = holds.findWithLockByExchangeId(event.exchangeId());
        if (opt.isEmpty() || opt.get().getStatus() != HoldStatus.HELD) {
            mark(eventId, "exchange.completed");
            return;
        }
        release(event.exchangeId(), eventId);
    }

    @Transactional
    public void handleExchangeCancelled(ExchangeCancelledEvent event) {
        String eventId = normalizeEventId(event.eventId());
        if (events.existsById(eventId) || event.exchangeId() == null) {
            return;
        }
        Optional<CreditHold> opt = holds.findWithLockByExchangeId(event.exchangeId());
        if (opt.isEmpty() || opt.get().getStatus() != HoldStatus.HELD) {
            mark(eventId, "exchange.cancelled");
            return;
        }
        refund(event.exchangeId(), eventId);
    }

    private void publishLowBalanceIfNeeded(Wallet wallet) {
        if (isLowBalance(wallet)) {
            domainEvents.publishEvent(new CreditLowBalanceEvent(
                    UUID.randomUUID().toString(),
                    wallet.getUserId(),
                    wallet.getBalance(),
                    rules.lowBalanceThreshold(),
                    Instant.now()
            ));
        }
    }

    private String normalizeEventId(String eventId) {
        return (eventId != null && !eventId.isBlank()) ? eventId : UUID.randomUUID().toString();
    }

    // ---- Helpers privés ----

    public boolean isLowBalance(Wallet wallet) {
        return wallet != null && wallet.getBalance().compareTo(rules.lowBalanceThreshold()) <= 0;
    }

    public Wallet getOrCreateWallet(String userId, BigDecimal initialCredits, String welcomeDescription) {
        assertValidUserId(userId);
        return wallets.findByUserId(userId).orElseGet(() -> {
            try {
                return createWalletInternal(userId, initialCredits, welcomeDescription);
            } catch (DataIntegrityViolationException duplicate) {
                return wallets.findByUserId(userId).orElseThrow(() -> duplicate);
            }
        });
    }

    private Wallet createWalletInternal(String userId, BigDecimal initialCredits, String description) {
        BigDecimal safeInitial = initialCredits != null ? initialCredits : BigDecimal.ZERO;
        Wallet wallet = Wallet.builder()
                .userId(userId)
                .balance(safeInitial)
                .totalEarned(safeInitial)
                .build();
        Wallet saved = wallets.saveAndFlush(wallet);
        if (safeInitial.signum() > 0) {
            transactions.save(tx(saved, null, TransactionType.WELCOME_BONUS, safeInitial, description));
        }
        return saved;
    }

    private Page<TransactionResponse> findWalletTransactions(
            Long walletId,
            TransactionType type,
            Long exchangeId,
            LocalDate startDate,
            LocalDate endDate,
            Pageable paging
    ) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("La date de début doit précéder la date de fin");
        }
        Specification<Transaction> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("wallet").get("id"), walletId));
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            if (exchangeId != null) {
                predicates.add(cb.equal(root.get("exchangeId"), exchangeId));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startDate.atStartOfDay()));
            }
            if (endDate != null) {
                if (endDate.equals(LocalDate.MAX)) {
                    throw new IllegalArgumentException("Date de fin invalide");
                }
                predicates.add(cb.lessThan(root.get("createdAt"), endDate.plusDays(1).atStartOfDay()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return transactions.findAll(spec, paging).map(mapper::toTransactionResponse);
    }

    private void assertHoldAccess(CreditHold hold, String callerUserId, boolean isAdmin) {
        if (isAdmin) {
            return;
        }
        String learnerId = hold.getLearnerWallet().getUserId();
        String providerId = hold.getProviderWallet().getUserId();
        if (callerUserId == null || (!callerUserId.equals(learnerId) && !callerUserId.equals(providerId))) {
            throw new SecurityException("Accès refusé à cette réservation de crédits");
        }
    }

    private void assertValidUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new SecurityException("JWT sans identifiant utilisateur");
        }
    }

    private HoldResponse existingHold(Long exchangeId) {
        return mapper.toHoldResponse(holds.findByExchangeId(exchangeId)
                .orElseThrow(() -> new ResourceNotFoundException("Réservation introuvable")));
    }

    private Wallet lockedWallet(String userId) {
        return wallets.findWithLockByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Portefeuille introuvable pour utilisateur " + userId));
    }

    private void mark(String id, String eventType) {
        if (id == null || id.isBlank() || id.length() > 64) {
            throw new IllegalArgumentException("eventId invalide (1..64)");
        }
        events.save(ProcessedEvent.builder().eventId(id).eventType(eventType).build());
    }

    private void checkPositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2) {
            throw new IllegalArgumentException("Montant positif avec au plus 2 décimales attendu");
        }
    }

    private Pageable page(int number, int size) {
        if (number < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Pagination invalide (page >= 0, 1 <= size <= 100)");
        }
        return PageRequest.of(number, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
    }

    private String formatAdminDesc(String prefix, String description) {
        return (description == null || description.isBlank()) ? prefix : prefix + " : " + description.trim();
    }

    private Transaction tx(Wallet w, Long exchangeId, TransactionType type, BigDecimal amount, String description) {
        return Transaction.builder()
                .wallet(w)
                .exchangeId(exchangeId)
                .type(type)
                .amount(amount)
                .balanceAfter(w.getBalance())
                .status(TransactionStatus.COMPLETED)
                .description(description)
                .build();
    }
}
