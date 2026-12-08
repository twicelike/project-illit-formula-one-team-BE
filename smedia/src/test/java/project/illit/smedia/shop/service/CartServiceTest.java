package project.illit.smedia.shop.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.shop.config.ShopProperties;
import project.illit.smedia.shop.dto.AddCartItemRequest;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private CartRepository cartRepository;
    @Mock
    private CartItemRepository cartItemRepository;
    @Mock
    private ProductSkuRepository skuRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private FandomMemberRepository fandomMemberRepository;

    private CartService cartService;
    private User fan;
    private Cart cart;
    private OfficialFandom illit;
    private Product album;
    private ProductSku skuA;
    private ProductSku skuB;

    @BeforeEach
    void setUp() {
        ShopProperties props = new ShopProperties();
        cartService = new CartService(
                cartRepository,
                cartItemRepository,
                skuRepository,
                userRepository,
                fandomMemberRepository,
                props
        );

        fan = User.builder().id(2).name("GLLIT_Global").isActive(true).build();
        cart = Cart.builder().userId(2).user(fan).build();
        illit = OfficialFandom.builder().id(1).name("ILLIT").status("ACTIVE").build();
        album = Product.builder()
                .id(10)
                .fandom(illit)
                .name("ILLIT Album")
                .slug("illit-album")
                .basePrice(2000)
                .saleType(SaleType.STANDARD.name())
                .maxPerOrder(3)
                .isPublished(true)
                .build();
        skuA = ProductSku.builder()
                .id(101)
                .product(album)
                .code("ILLIT-A")
                .price(2000)
                .stock(5)
                .attributeCombination(Map.of("Version", "A"))
                .isActive(true)
                .build();
        skuB = ProductSku.builder()
                .id(102)
                .product(album)
                .code("ILLIT-B")
                .price(2100)
                .stock(2)
                .attributeCombination(Map.of("Version", "B"))
                .isActive(true)
                .build();
    }

    @Test
    void addItemRejectsMembershipOnlyProductWhenNotFandomMember() {
        album.setSaleType(SaleType.MEMBERSHIP_ONLY.name());
        when(skuRepository.findWithProductById(101)).thenReturn(Optional.of(skuA));
        when(fandomMemberRepository.existsByFandom_IdAndUser_Id(1, 2)).thenReturn(false);

        assertThatThrownBy(() -> cartService.addItem(2, new AddCartItemRequest(101, 1)))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("ILLIT");
    }

    @Test
    void addItemEnforcesMaxPerOrderAcrossMultipleSkusOfSameProduct() {
        CartItem existingA = CartItem.builder().id(1L).cart(cart).sku(skuA).quantity(2).build();
        when(skuRepository.findWithProductById(102)).thenReturn(Optional.of(skuB));
        when(cartRepository.findByUserId(2)).thenReturn(Optional.of(cart));
        when(cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(2)).thenReturn(List.of(existingA));

        assertThatThrownBy(() -> cartService.addItem(2, new AddCartItemRequest(102, 2)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Maximum purchase limit");
    }

    @Test
    void addItemRejectsQuantityExceedingStock() {
        when(skuRepository.findWithProductById(102)).thenReturn(Optional.of(skuB));
        when(cartRepository.findByUserId(2)).thenReturn(Optional.of(cart));
        when(cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(2)).thenReturn(List.of());

        assertThatThrownBy(() -> cartService.addItem(2, new AddCartItemRequest(102, 3)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Insufficient stock");
    }

    @Test
    void updateItemRejectsIdorAccessToAnotherUsersCartItem() {
        when(cartItemRepository.findByIdAndCart_UserId(999L, 2)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.updateItemQuantity(2, 999L, new UpdateCartItemRequest(1)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void mergeGuestCartClampsToStockAndMaxPerOrderAndSkipsInvalidSkus() {
        List<CartItem> stored = new ArrayList<>();
        when(cartRepository.findByUserId(2)).thenReturn(Optional.of(cart));
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));
        when(skuRepository.findWithProductById(101)).thenReturn(Optional.of(skuA));
        when(skuRepository.findWithProductById(102)).thenReturn(Optional.of(skuB));
        when(skuRepository.findWithProductById(999)).thenReturn(Optional.empty());
        when(cartItemRepository.findByCart_UserIdOrderByCreatedAtAscIdAsc(2)).thenAnswer(inv -> List.copyOf(stored));
        when(cartItemRepository.save(any(CartItem.class))).thenAnswer(inv -> {
            CartItem item = inv.getArgument(0);
            if (item.getId() == null) {
                item.setId((long) (stored.size() + 1));
                stored.add(item);
            }
            return item;
        });

        // Request 2 of skuA, 5 of skuB (maxPerOrder for album is 3 -> skuA gets 2, skuB clamped to 1), plus unknown sku 999
        CartResponse merged = cartService.mergeGuestCart(2, new MergeCartRequest(List.of(
                new AddCartItemRequest(101, 2),
                new AddCartItemRequest(102, 5),
                new AddCartItemRequest(999, 1)
        )));

        assertThat(merged.totalQuantity()).isEqualTo(3);
        assertThat(merged.items()).hasSize(2);
        assertThat(merged.subtotal()).isEqualTo(2 * 2000 + 2100);
        assertThat(merged.estimatedShippingFee()).isEqualTo(500);
    }
}
