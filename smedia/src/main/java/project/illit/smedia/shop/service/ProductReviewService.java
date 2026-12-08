package project.illit.smedia.shop.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.shop.dto.CreateReviewRequest;
import project.illit.smedia.shop.dto.ReviewResponse;
import project.illit.smedia.shop.entity.OrderItem;
import project.illit.smedia.shop.entity.OrderStatus;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductReview;
import project.illit.smedia.shop.entity.ShopOrder;
import project.illit.smedia.shop.repository.OrderItemRepository;
import project.illit.smedia.shop.repository.ProductRepository;
import project.illit.smedia.shop.repository.ProductReviewRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProductReviewService {

    private static final Set<String> REVIEWABLE_ORDER_STATUSES = Set.of(
            OrderStatus.DELIVERED.name(),
            OrderStatus.COMPLETED.name()
    );

    private final ProductReviewRepository reviewRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> listPublicProductReviews(
            Integer productId,
            Integer rating,
            Pageable pageable
    ) {
        if (rating != null && (rating < 1 || rating > 5)) {
            throw new BadRequestException("rating filter must be between 1 and 5");
        }
        Page<ProductReview> page = (rating != null)
                ? reviewRepository.findByProduct_IdAndRatingAndIsHiddenFalseOrderByCreatedAtDescIdDesc(productId, rating, pageable)
                : reviewRepository.findByProduct_IdAndIsHiddenFalseOrderByCreatedAtDescIdDesc(productId, pageable);

        return PageResponse.from(page.map(ReviewResponse::from));
    }

    @Transactional
    public ReviewResponse createVerifiedReview(
            Integer userId,
            Long orderId,
            Long orderItemId,
            CreateReviewRequest request
    ) {
        OrderItem orderItem = orderItemRepository.findWithDetailsByIdAndOrder_Id(orderItemId, orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order item not found: " + orderItemId));

        ShopOrder order = orderItem.getOrder();
        if (order == null || order.getUser() == null || !userId.equals(order.getUser().getId())) {
            throw new ForbiddenException("You can only review items from your own orders");
        }
        if (order.getStatus() == null || !REVIEWABLE_ORDER_STATUSES.contains(order.getStatus().toUpperCase())) {
            throw new BadRequestException("You can only review items after the order has been delivered");
        }
        if (reviewRepository.existsByOrderItem_Id(orderItemId)) {
            throw new ConflictException("You have already submitted a review for this order item");
        }

        Product product = orderItem.getProduct();
        if (product == null) {
            throw new BadRequestException("Associated product not found for order item");
        }

        List<String> cleanImages = new ArrayList<>();
        if (request.images() != null) {
            for (String url : request.images()) {
                if (url != null && !url.isBlank()) {
                    cleanImages.add(url.trim());
                }
            }
        }

        ProductReview saved;
        try {
            saved = reviewRepository.save(ProductReview.builder()
                    .product(product)
                    .orderItem(orderItem)
                    .user(order.getUser())
                    .rating(request.rating())
                    .content(request.content() != null && !request.content().isBlank() ? request.content().trim() : null)
                    .images(cleanImages)
                    .isHidden(false)
                    .build());
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("You have already submitted a review for this order item");
        }

        recomputeProductRatingStats(product.getId());
        return ReviewResponse.from(saved);
    }

    public void recomputeProductRatingStats(Integer productId) {
        if (productId == null) {
            return;
        }
        List<Object[]> rows = reviewRepository.computeVisibleRatingStats(productId);
        BigDecimal avg = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int count = 0;
        if (rows != null && !rows.isEmpty() && rows.get(0) != null) {
            Object[] row = rows.get(0);
            if (row[0] instanceof Number avgNum) {
                avg = BigDecimal.valueOf(avgNum.doubleValue()).setScale(2, RoundingMode.HALF_UP);
            }
            if (row[1] instanceof Number countNum) {
                count = countNum.intValue();
            }
        }
        productRepository.updateRatingStats(productId, avg, count, LocalDateTime.now());
    }
}
