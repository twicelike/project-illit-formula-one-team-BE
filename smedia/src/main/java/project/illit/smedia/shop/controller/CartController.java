package project.illit.smedia.shop.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.shop.dto.AddCartItemRequest;
import project.illit.smedia.shop.dto.CartResponse;
import project.illit.smedia.shop.dto.MergeCartRequest;
import project.illit.smedia.shop.dto.UpdateCartItemRequest;
import project.illit.smedia.shop.service.CartService;

@RestController
@RequestMapping("/api/v1/shop/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    @RateLimit(limit = 60, windowSeconds = 60, name = "shop-cart-get")
    @GetMapping
    public ResponseEntity<ApiResponse<CartResponse>> getMyCart(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(cartService.getMyCart(principal.getId())));
    }

    @RateLimit(limit = 40, windowSeconds = 60, name = "shop-cart-add")
    @PostMapping("/items")
    public ResponseEntity<ApiResponse<CartResponse>> addItem(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody AddCartItemRequest request
    ) {
        CartResponse cart = cartService.addItem(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Item added to cart", cart));
    }

    @RateLimit(limit = 40, windowSeconds = 60, name = "shop-cart-update")
    @PatchMapping("/items/{itemId}")
    public ResponseEntity<ApiResponse<CartResponse>> updateItem(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long itemId,
            @Valid @RequestBody UpdateCartItemRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Cart item updated",
                cartService.updateItemQuantity(principal.getId(), itemId, request)
        ));
    }

    @RateLimit(limit = 40, windowSeconds = 60, name = "shop-cart-remove")
    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<ApiResponse<CartResponse>> removeItem(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long itemId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Item removed from cart",
                cartService.removeItem(principal.getId(), itemId)
        ));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "shop-cart-clear")
    @DeleteMapping
    public ResponseEntity<ApiResponse<CartResponse>> clearCart(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Cart cleared",
                cartService.clearCart(principal.getId())
        ));
    }

    @RateLimit(limit = 15, windowSeconds = 60, name = "shop-cart-merge")
    @PostMapping("/merge")
    public ResponseEntity<ApiResponse<CartResponse>> mergeGuestCart(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody MergeCartRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Cart merged successfully",
                cartService.mergeGuestCart(principal.getId(), request)
        ));
    }
}
