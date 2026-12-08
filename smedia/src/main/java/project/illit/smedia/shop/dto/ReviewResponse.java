package project.illit.smedia.shop.dto;

import project.illit.smedia.shop.entity.OrderItem;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductReview;
import project.illit.smedia.user.entity.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record ReviewResponse(
        Long id,
        Integer productId,
        String productName,
        Long orderItemId,
        Integer userId,
        String userName,
        String userAvatar,
        Integer rating,
        String content,
        List<String> images,
        Boolean isHidden,
        Map<String, String> skuAttributesSnapshot,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static ReviewResponse from(ProductReview review) {
        Product product = review.getProduct();
        OrderItem orderItem = review.getOrderItem();
        User user = review.getUser();
        return new ReviewResponse(
                review.getId(),
                product != null ? product.getId() : null,
                product != null ? product.getName() : (orderItem != null ? orderItem.getProductName() : null),
                orderItem != null ? orderItem.getId() : null,
                user != null ? user.getId() : null,
                user != null ? user.getName() : null,
                user != null ? user.getAvatar() : null,
                review.getRating(),
                review.getContent(),
                review.getImages() != null ? review.getImages() : List.of(),
                review.getIsHidden(),
                orderItem != null && orderItem.getSkuAttributesSnapshot() != null
                        ? orderItem.getSkuAttributesSnapshot()
                        : Map.of(),
                review.getCreatedAt(),
                review.getUpdatedAt()
        );
    }
}
