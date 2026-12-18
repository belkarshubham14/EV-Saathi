package com.evsaathi.backend.evagent;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping
    public WalletService.WalletDashboard dashboard(Authentication authentication) {
        return walletService.dashboard(authentication.getName());
    }

    @PostMapping("/add-money")
    public ResponseEntity<?> addMoney(
            @RequestBody WalletService.AddMoneyRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {
        WalletService.PaymentResult result =
                walletService.addMoney(authentication.getName(), request, idempotencyKey);
        if ("FAILED".equals(result.status())) {
            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
                    .body(Map.of(
                            "paymentId", result.paymentId(),
                            "status", result.status(),
                            "balance", result.balance(),
                            "demo", result.demo(),
                            "message", result.message()));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @PostMapping("/charge")
    public ResponseEntity<?> charge(
            @RequestBody WalletService.ChargeRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {
        WalletService.ChargeResult result =
                walletService.charge(authentication.getName(), request, idempotencyKey);
        if ("FAILED".equals(result.status())) {
            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
                    .body(Map.of(
                            "transactionId", result.transactionId(),
                            "status", result.status(),
                            "balance", result.balance(),
                            "message", result.message()));
        }
        return ResponseEntity.ok(result);
    }

    @PostMapping("/refunds")
    public WalletService.RefundResult refund(
            @RequestBody WalletService.RefundRequest request,
            Authentication authentication) {
        return walletService.refund(request);
    }
}
