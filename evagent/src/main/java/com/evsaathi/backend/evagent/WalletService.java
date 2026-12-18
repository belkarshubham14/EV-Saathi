package com.evsaathi.backend.evagent;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

@Service
public class WalletService {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("100000.00");

    private final WalletRepo walletRepo;
    private final WalletTransactionRepo transactionRepo;
    private final WalletPaymentRepo paymentRepo;
    private final WalletRefundRepo refundRepo;
    private final UserRepo userRepo;
    private final boolean demoPaymentsEnabled;

    public WalletService(
            WalletRepo walletRepo,
            WalletTransactionRepo transactionRepo,
            WalletPaymentRepo paymentRepo,
            WalletRefundRepo refundRepo,
            UserRepo userRepo,
            @Value("${app.wallet.demo-payments-enabled:true}") boolean demoPaymentsEnabled) {
        this.walletRepo = walletRepo;
        this.transactionRepo = transactionRepo;
        this.paymentRepo = paymentRepo;
        this.refundRepo = refundRepo;
        this.userRepo = userRepo;
        this.demoPaymentsEnabled = demoPaymentsEnabled;
    }

    @Transactional
    public WalletDashboard dashboard(String email) {
        Wallet wallet = walletFor(email);
        List<WalletTransaction> transactions =
                transactionRepo.findByWalletIdOrderByCreatedAtDesc(wallet.getId());
        BigDecimal added = sumSuccessful(transactions, "MONEY_ADDED");
        BigDecimal spent = sumSuccessful(transactions, "CHARGING_PAYMENT")
                .subtract(sumSuccessful(transactions, "REFUND"))
                .max(BigDecimal.ZERO);
        List<TransactionView> history = transactions.stream()
                .map(this::toTransactionView)
                .toList();
        return new WalletDashboard(wallet.getBalance(), added, spent, history);
    }

    @Transactional
    public PaymentResult addMoney(String email, AddMoneyRequest request, String idempotencyKey) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment details are required.");
        }
        if (!demoPaymentsEnabled) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Demo payments are disabled; a payment provider is not configured.");
        }
        String key = validateIdempotencyKey(idempotencyKey);
        BigDecimal amount = validateAmount(request.amount());
        String method = request.paymentMethod();
        if (!"DEMO_UPI".equals(method) && !"DEMO_CARD".equals(method)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a supported demo payment method.");
        }

        Wallet wallet = walletFor(email);
        WalletPayment priorPayment = paymentRepo
                .findByWalletIdAndIdempotencyKey(wallet.getId(), key)
                .orElse(null);
        if (priorPayment != null) {
            boolean sameRequest = priorPayment.getAmount().compareTo(amount) == 0
                    && priorPayment.getPaymentMethod().equals(method)
                    && "FAILED".equals(priorPayment.getStatus()) == request.simulateFailure();
            if (!sameRequest) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "This payment request key has already been used for another request.");
            }
            return new PaymentResult(
                    priorPayment.getId(),
                    priorPayment.getStatus(),
                    wallet.getBalance(),
                    priorPayment.isDemo(),
                    "SUCCESS".equals(priorPayment.getStatus())
                            ? "Demo payment successful. No real money was charged."
                            : "Demo payment declined. Your wallet balance was not changed.");
        }

        String status = request.simulateFailure() ? "FAILED" : "SUCCESS";
        WalletTransaction transaction = transactionRepo.save(new WalletTransaction(
                wallet,
                "MONEY_ADDED",
                amount,
                status,
                request.simulateFailure() ? "Demo payment declined" : "Money added using demo payment",
                key));
        if (!request.simulateFailure()) {
            wallet.credit(amount);
            walletRepo.save(wallet);
        }
        WalletPayment payment = paymentRepo.save(new WalletPayment(
                wallet, transaction, amount, method, status, true, key));
        return new PaymentResult(
                payment.getId(),
                status,
                wallet.getBalance(),
                true,
                request.simulateFailure()
                        ? "Demo payment declined. Your wallet balance was not changed."
                        : "Demo payment successful. No real money was charged.");
    }

    @Transactional
    public ChargeResult charge(String email, ChargeRequest request, String idempotencyKey) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Charging payment details are required.");
        }
        String key = validateIdempotencyKey(idempotencyKey);
        BigDecimal amount = validateAmount(request.amount());
        String description = request.description() == null || request.description().isBlank()
                ? "EV charging payment"
                : request.description().trim();
        if (description.length() > 160) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Description must be 160 characters or fewer.");
        }

        Wallet wallet = walletFor(email);
        WalletTransaction existing = transactionRepo
                .findByWalletIdAndIdempotencyKey(wallet.getId(), key)
                .orElse(null);
        if (existing != null) {
            if (!"CHARGING_PAYMENT".equals(existing.getType())
                    || existing.getAmount().compareTo(amount) != 0) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "This payment request key has already been used for another request.");
            }
            return new ChargeResult(
                    existing.getId(), existing.getStatus(), existing.getAmount(), wallet.getBalance(),
                    existing.getDescription());
        }

        if (wallet.getBalance().compareTo(amount) < 0) {
            WalletTransaction failed = transactionRepo.save(new WalletTransaction(
                    wallet, "CHARGING_PAYMENT", amount, "FAILED", description, key));
            return new ChargeResult(
                    failed.getId(), "FAILED", amount, wallet.getBalance(), "Insufficient wallet balance.");
        }

        wallet.debit(amount);
        walletRepo.save(wallet);
        WalletTransaction transaction = transactionRepo.save(new WalletTransaction(
                wallet, "CHARGING_PAYMENT", amount, "SUCCESS", description, key));
        return new ChargeResult(
                transaction.getId(), "SUCCESS", amount, wallet.getBalance(), description);
    }

    @Transactional
    public RefundResult refund(RefundRequest request) {
        if (request == null || request.sourceTransactionId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Charging transaction ID is required.");
        }
        WalletTransaction source = transactionRepo.findByIdForUpdate(request.sourceTransactionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Charging transaction not found."));
        if (!"CHARGING_PAYMENT".equals(source.getType()) || !"SUCCESS".equals(source.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Refunds can only be issued against a successful charging payment.");
        }
        if (refundRepo.findBySourceTransactionId(source.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This charging payment has already been refunded.");
        }

        Wallet wallet = walletRepo.findByUserIdForUpdate(source.getWallet().getUser().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Wallet not found."));
        BigDecimal actualAmount = validateRefundAmount(request.actualAmount());
        if (actualAmount.compareTo(source.getAmount()) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Actual charging cost cannot exceed the reserved amount.");
        }

        BigDecimal refundAmount = source.getAmount().subtract(actualAmount);
        wallet.credit(refundAmount);
        walletRepo.save(wallet);
        WalletTransaction refundTransaction = transactionRepo.save(new WalletTransaction(
                wallet,
                "REFUND",
                refundAmount,
                "SUCCESS",
                "Refund for charging transaction #" + source.getId(),
                "refund-" + UUID.randomUUID()));
        WalletRefund refund = refundRepo.save(new WalletRefund(
                source, refundTransaction, actualAmount, refundAmount));
        return new RefundResult(
                refund.getId(), source.getId(), refundAmount, actualAmount, wallet.getBalance(), refund.getStatus());
    }

    private Wallet walletFor(String email) {
        User user = userRepo.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please sign in to use your wallet."));
        return walletRepo.findByUserIdForUpdate(user.getId())
                .orElseGet(() -> walletRepo.save(new Wallet(user)));
    }

    private BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0
                || amount.compareTo(MAX_AMOUNT) > 0 || amount.scale() > 2) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Enter an amount between ₹0.01 and ₹100,000.00 with up to two decimals.");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private BigDecimal validateRefundAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0
                || amount.compareTo(MAX_AMOUNT) > 0 || amount.scale() > 2) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Enter a valid actual charging cost with up to two decimals.");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private String validateIdempotencyKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{8,80}")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A valid idempotency key is required for this transaction.");
        }
        return key;
    }

    private BigDecimal sumSuccessful(List<WalletTransaction> transactions, String type) {
        return transactions.stream()
                .filter(transaction -> type.equals(transaction.getType())
                        && "SUCCESS".equals(transaction.getStatus()))
                .map(WalletTransaction::getAmount)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    private TransactionView toTransactionView(WalletTransaction transaction) {
        return new TransactionView(
                transaction.getId(),
                transaction.getCreatedAt(),
                transaction.getType(),
                transaction.getAmount(),
                transaction.getStatus(),
                transaction.getDescription());
    }

    public record AddMoneyRequest(BigDecimal amount, String paymentMethod, boolean simulateFailure) {}
    public record ChargeRequest(BigDecimal amount, String description) {}
    public record RefundRequest(Long sourceTransactionId, BigDecimal actualAmount) {}
    public record TransactionView(
            Long id, java.time.Instant dateTime, String type, BigDecimal amount, String status, String description) {}
    public record WalletDashboard(
            BigDecimal balance, BigDecimal totalMoneyAdded, BigDecimal totalMoneySpent,
            List<TransactionView> transactions) {}
    public record PaymentResult(
            Long paymentId, String status, BigDecimal balance, boolean demo, String message) {}
    public record ChargeResult(
            Long transactionId, String status, BigDecimal amount, BigDecimal balance, String message) {}
    public record RefundResult(
            Long refundId, Long sourceTransactionId, BigDecimal refundAmount,
            BigDecimal actualAmount, BigDecimal balance, String status) {}
}
