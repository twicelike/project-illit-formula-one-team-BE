package project.illit.smedia.shop.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.shop.config.ShopProperties;
import project.illit.smedia.shop.dto.AddCartItemRequest;
import project.illit.smedia.shop.dto.CartItemResponse;
import project.illit.smedia.shop.dto.CartResponse;
import project.illit.smedia.shop.dto.MergeCartRequest;
import project.illit.smedia.shop.dto.UpdateCartItemRequest;
import project.illit.smedia.shop.entity.Cart;
import project.illit.smedia.shop.entity.CartItem;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.entity.SaleType;
import project.illit.smedia.shop.repository.CartItemRepository;
import project.illit.smedia.shop.repository.CartRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductSkuRepository skuRepository;
    private final UserRepository userRepository;
    private final FandomMemberRepository fandomMemberRepository;
    private final ShopProperties shopProperties;

    @Transactional(readOnly = true)
    public CartResponse getMyCart(Integer userId) {
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        List<CartItem> items = cart != null
                ? cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId)
                : List.of();
        return toCartResponse(userId, cart, items);
    }

    @Transactional
    public CartResponse addItem(Integer userId, AddCartItemRequest request) {
        ProductSku sku = requirePurchasableSku(request.skuId(), userId);
        Product product = sku.getProduct();

        Cart cart = getOrCreateCart(userId);
        List<CartItem> existingItems = cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId);

        CartItem existingForSku = null;
        int currentProductQty = 0;
        for (CartItem item : existingItems) {
            if (item.getSku() != null && item.getSku().getId().equals(sku.getId())) {
                existingForSku = item;
            }
            if (item.getSku() != null
                    && item.getSku().getProduct() != null
                    && item.getSku().getProduct().getId().equals(product.getId())) {
                currentProductQty += safeQty(item.getQuantity());
            }
        }

        int currentSkuQty = existingForSku != null ? safeQty(existingForSku.getQuantity()) : 0;
        int nextSkuQty = currentSkuQty + request.quantity();
        int nextProductQty = currentProductQty + request.quantity();

        validateQuantityLimits(product, sku, nextSkuQty, nextProductQty);

        if (existingForSku != null) {
            existingForSku.setQuantity(nextSkuQty);
            cartItemRepository.save(existingForSku);
        } else {
            cartItemRepository.save(CartItem.builder()
                    .cart(cart)
                    .sku(sku)
                    .quantity(nextSkuQty)
                    .build());
        }

        cart.setUpdatedAt(LocalDateTime.now());
        cartRepository.save(cart);

        List<CartItem> refreshed = cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId);
        return toCartResponse(userId, cart, refreshed);
    }

    @Transactional
    public CartResponse updateItemQuantity(Integer userId, Long itemId, UpdateCartItemRequest request) {
        CartItem target = cartItemRepository.findByIdAndCart_UserId(itemId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found: " + itemId));

        ProductSku sku = requirePurchasableSku(target.getSku().getId(), userId);
        Product product = sku.getProduct();

        List<CartItem> existingItems = cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId);
        int otherProductQty = 0;
        for (CartItem item : existingItems) {
            if (!item.getId().equals(target.getId())
                    && item.getSku() != null
                    && item.getSku().getProduct() != null
                    && item.getSku().getProduct().getId().equals(product.getId())) {
                otherProductQty += safeQty(item.getQuantity());
            }
        }

        int nextSkuQty = request.quantity();
        int nextProductQty = otherProductQty + nextSkuQty;
        validateQuantityLimits(product, sku, nextSkuQty, nextProductQty);

        target.setQuantity(nextSkuQty);
        cartItemRepository.save(target);

        Cart cart = target.getCart();
        cart.setUpdatedAt(LocalDateTime.now());
        cartRepository.save(cart);

        List<CartItem> refreshed = cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId);
        return toCartResponse(userId, cart, refreshed);
    }

    @Transactional
    public CartResponse removeItem(Integer userId, Long itemId) {
        CartItem target = cartItemRepository.findByIdAndCart_UserId(itemId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found: " + itemId));
        Cart cart = target.getCart();
        cartItemRepository.delete(target);

        if (cart != null) {
            cart.setUpdatedAt(LocalDateTime.now());
            cartRepository.save(cart);
        }

        List<CartItem> refreshed = cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId);
        return toCartResponse(userId, cart, refreshed);
    }

    @Transactional
    public CartResponse clearCart(Integer userId) {
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        if (cart != null) {
            cartItemRepository.deleteAllByCart_UserId(userId);
            cart.setUpdatedAt(LocalDateTime.now());
            cartRepository.save(cart);
        }
        return toCartResponse(userId, cart, List.of());
    }

    @Transactional
    public CartResponse mergeGuestCart(Integer userId, MergeCartRequest request) {
        if (request.items() == null || request.items().isEmpty()) {
            return getMyCart(userId);
        }

        Map<Integer, Integer> requestedBySku = new LinkedHashMap<>();
        for (AddCartItemRequest reqItem : request.items()) {
            if (reqItem.skuId() != null && reqItem.quantity() != null && reqItem.quantity() > 0) {
                requestedBySku.merge(reqItem.skuId(), reqItem.quantity(), Integer::sum);
            }
        }

        Cart cart = getOrCreateCart(userId);
        List<CartItem> existingItems = cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId);

        Map<Integer, CartItem> existingBySku = new HashMap<>();
        Map<Integer, Integer> currentQtyByProduct = new HashMap<>();
        for (CartItem item : existingItems) {
            if (item.getSku() != null) {
                existingBySku.put(item.getSku().getId(), item);
                if (item.getSku().getProduct() != null) {
                    currentQtyByProduct.merge(
                            item.getSku().getProduct().getId(),
                            safeQty(item.getQuantity()),
                            Integer::sum
                    );
                }
            }
        }

        for (Map.Entry<Integer, Integer> entry : requestedBySku.entrySet()) {
            Integer skuId = entry.getKey();
            int addQty = entry.getValue();

            ProductSku sku = skuRepository.findWithProductById(skuId).orElse(null);
            if (!isSkuPurchasableForMerge(sku, userId)) {
                continue;
            }
            Product product = sku.getProduct();
            int stock = sku.getStock() != null ? sku.getStock() : 0;
            int maxPerOrder = product.getMaxPerOrder() != null && product.getMaxPerOrder() > 0
                    ? product.getMaxPerOrder()
                    : 10;

            CartItem existing = existingBySku.get(skuId);
            int currentSkuQty = existing != null ? safeQty(existing.getQuantity()) : 0;
            int currentProdQty = currentQtyByProduct.getOrDefault(product.getId(), 0);
            int remainingProductCap = Math.max(0, maxPerOrder - currentProdQty);
            int remainingSkuStock = Math.max(0, stock - currentSkuQty);
            int allowedAdd = Math.min(addQty, Math.min(remainingProductCap, remainingSkuStock));

            if (allowedAdd <= 0) {
                continue;
            }

            int nextSkuQty = currentSkuQty + allowedAdd;
            if (existing != null) {
                existing.setQuantity(nextSkuQty);
                cartItemRepository.save(existing);
            } else {
                CartItem created = cartItemRepository.save(CartItem.builder()
                        .cart(cart)
                        .sku(sku)
                        .quantity(nextSkuQty)
                        .build());
                existingBySku.put(skuId, created);
            }
            currentQtyByProduct.put(product.getId(), currentProdQty + allowedAdd);
        }

        cart.setUpdatedAt(LocalDateTime.now());
        cartRepository.save(cart);

        List<CartItem> refreshed = cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(userId);
        return toCartResponse(userId, cart, refreshed);
    }

    private ProductSku requirePurchasableSku(Integer skuId, Integer userId) {
        ProductSku sku = skuRepository.findWithProductById(skuId)
                .orElseThrow(() -> new ResourceNotFoundException("Product variant (SKU) not found: " + skuId));
        Product product = sku.getProduct();
        if (product == null || product.getDeletedAt() != null || !Boolean.TRUE.equals(product.getIsPublished())) {
            throw new BadRequestException("Product is not available for purchase");
        }
        if (!Boolean.TRUE.equals(sku.getIsActive())) {
            throw new BadRequestException("Selected variant is no longer active");
        }
        if (SaleType.MEMBERSHIP_ONLY.name().equalsIgnoreCase(product.getSaleType()) && product.getFandom() != null) {
            boolean isMember = fandomMemberRepository.existsByFandom_IdAndUser_Id(
                    product.getFandom().getId(),
                    userId
            );
            if (!isMember) {
                throw new ForbiddenException(
                        "This item is exclusive to " + product.getFandom().getName()
                                + " community members. Please join the community first."
                );
            }
        }
        return sku;
    }

    private boolean isSkuPurchasableForMerge(ProductSku sku, Integer userId) {
        if (sku == null || !Boolean.TRUE.equals(sku.getIsActive())) {
            return false;
        }
        int stock = sku.getStock() != null ? sku.getStock() : 0;
        if (stock <= 0) {
            return false;
        }
        Product product = sku.getProduct();
        if (product == null || product.getDeletedAt() != null || !Boolean.TRUE.equals(product.getIsPublished())) {
            return false;
        }
        if (SaleType.MEMBERSHIP_ONLY.name().equalsIgnoreCase(product.getSaleType()) && product.getFandom() != null) {
            return fandomMemberRepository.existsByFandom_IdAndUser_Id(product.getFandom().getId(), userId);
        }
        return true;
    }

    private void validateQuantityLimits(Product product, ProductSku sku, int nextSkuQty, int nextProductQty) {
        int stock = sku.getStock() != null ? sku.getStock() : 0;
        if (stock <= 0 || nextSkuQty > stock) {
            throw new ConflictException(
                    "Insufficient stock for SKU " + sku.getCode() + " (available: " + stock + ")"
            );
        }
        int maxPerOrder = product.getMaxPerOrder() != null && product.getMaxPerOrder() > 0
                ? product.getMaxPerOrder()
                : 10;
        if (nextProductQty > maxPerOrder) {
            throw new BadRequestException(
                    "Maximum purchase limit for \"" + product.getName() + "\" is " + maxPerOrder + " per order"
            );
        }
    }

    private Cart getOrCreateCart(Integer userId) {
        return cartRepository.findByUserId(userId).orElseGet(() -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
            try {
                return cartRepository.save(Cart.builder()
                        .user(user)
                        .updatedAt(LocalDateTime.now())
                        .build());
            } catch (DataIntegrityViolationException ex) {
                return cartRepository.findByUserId(userId).orElseThrow(() -> ex);
            }
        });
    }

    private CartResponse toCartResponse(Integer userId, Cart cart, List<CartItem> items) {
        List<CartItemResponse> itemDtos = items.stream().map(CartItemResponse::from).toList();
        int totalQty = 0;
        int subtotal = 0;
        for (CartItemResponse dto : itemDtos) {
            if (dto.available()) {
                totalQty += dto.quantity();
                subtotal += dto.subtotal();
            }
        }
        int threshold = shopProperties.getFreeShippingThresholdCents();
        int shippingFee = subtotal == 0
                ? 0
                : (subtotal >= threshold ? 0 : shopProperties.getDefaultShippingFeeCents());

        return new CartResponse(
                userId,
                itemDtos,
                totalQty,
                subtotal,
                shippingFee,
                threshold,
                cart != null ? cart.getUpdatedAt() : null
        );
    }

    private int safeQty(Integer value) {
        return value != null && value > 0 ? value : 0;
    }
}
