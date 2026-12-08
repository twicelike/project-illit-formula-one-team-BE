package project.illit.smedia.wallet.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.wallet.dto.JellyPackResponse;
import project.illit.smedia.wallet.dto.TopupRequest;
import project.illit.smedia.wallet.dto.TopupResponse;
import project.illit.smedia.wallet.dto.TransactionResponse;
import project.illit.smedia.wallet.dto.WalletResponse;
import project.illit.smedia.wallet.service.WalletService;

import java.util.List;

@RestController
@RequestMapping("/api/v1/wallet")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    @RateLimit(limit = 60, windowSeconds = 60, name = "wallet-me")
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<WalletResponse>> getMyWallet(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(walletService.getMyWallet(principal.getId())));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "wallet-packs")
    @GetMapping("/packs")
    public ResponseEntity<ApiResponse<List<JellyPackResponse>>> getOfficialPacks() {
        return ResponseEntity.ok(ApiResponse.ok(walletService.getOfficialPacks()));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "wallet-topup")
    @PostMapping("/topup")
    public ResponseEntity<ApiResponse<TopupResponse>> topup(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            @Valid @RequestBody TopupRequest request
    ) {
        TopupResponse result = walletService.topup(principal.getId(), request, headerIdempotencyKey);
        return ResponseEntity.ok(ApiResponse.ok("Jelly top-up completed", result));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "wallet-transactions")
    @GetMapping("/transactions")
    public ResponseEntity<ApiResponse<PageResponse<TransactionResponse>>> getMyTransactions(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        return ResponseEntity.ok(ApiResponse.ok(
                walletService.getMyTransactions(principal.getId(), type, pageable)
        ));
    }
}
