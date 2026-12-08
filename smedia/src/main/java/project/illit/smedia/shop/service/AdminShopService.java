package project.illit.smedia.shop.service;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.audit.entity.AuditAction;
import project.illit.smedia.audit.service.AuditLogService;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.shop.dto.AdminCategoryRequest;
import project.illit.smedia.shop.dto.AdminOptionValueRequest;
import project.illit.smedia.shop.dto.AdminProductOptionRequest;
import project.illit.smedia.shop.dto.AdminProductRequest;
import project.illit.smedia.shop.dto.AdminProductSkuRequest;
import project.illit.smedia.shop.dto.AdminUpdateOrderStatusRequest;
import project.illit.smedia.shop.dto.AdminVoucherRequest;
import project.illit.smedia.shop.dto.CategoryResponse;
import project.illit.smedia.shop.dto.OrderResponse;
import project.illit.smedia.shop.dto.ProductDetailResponse;
import project.illit.smedia.shop.dto.ProductOptionResponse;
import project.illit.smedia.shop.dto.ProductSkuResponse;
import project.illit.smedia.shop.dto.ProductSummaryResponse;
import project.illit.smedia.shop.dto.ProductValueResponse;
import project.illit.smedia.shop.dto.ReviewResponse;
import project.illit.smedia.shop.dto.ShopAnalyticsOverviewResponse;
import project.illit.smedia.shop.dto.VoucherResponse;
import project.illit.smedia.shop.entity.Category;
import project.illit.smedia.shop.entity.DiscountType;
import project.illit.smedia.shop.entity.OrderStatus;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductOption;
import project.illit.smedia.shop.entity.ProductReview;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.entity.ProductValue;
import project.illit.smedia.shop.entity.SaleType;
import project.illit.smedia.shop.entity.ShopOrder;
import project.illit.smedia.shop.entity.Voucher;
import project.illit.smedia.shop.repository.CategoryRepository;
import project.illit.smedia.shop.repository.ProductOptionRepository;
import project.illit.smedia.shop.repository.ProductRepository;
import project.illit.smedia.shop.repository.ProductReviewRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.shop.repository.ProductValueRepository;
import project.illit.smedia.shop.repository.ShopOrderRepository;
import project.illit.smedia.shop.repository.VoucherRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AdminShopService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductOptionRepository optionRepository;
    private final ProductValueRepository valueRepository;
    private final ProductSkuRepository skuRepository;
    private final ShopOrderRepository orderRepository;
    private final VoucherRepository voucherRepository;
    private final ProductReviewRepository reviewRepository;
    private final OfficialFandomRepository fandomRepository;
    private final ShopCatalogService catalogService;
    private final OrderService orderService;
    private final ProductReviewService reviewService;
    private AuditLogService auditLogService;

    @Autowired(required = false)
    public void setAuditLogService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    // ==================== CATEGORIES ====================

    @Transactional(readOnly = true)
    public List<CategoryResponse> listAllCategories() {
        return categoryRepository.findAllByOrderByDisplayOrderAscIdAsc()
                .stream()
                .map(CategoryResponse::from)
                .toList();
    }

    @Transactional
    public CategoryResponse createCategory(AdminCategoryRequest req) {
        String slug = resolveSlug(req.slug(), req.name());
        if (categoryRepository.existsBySlugIgnoreCase(slug)) {
            throw new ConflictException("Category slug already exists: " + slug);
        }
        Category saved = categoryRepository.save(Category.builder()
                .name(req.name().trim())
                .slug(slug)
                .description(trimOrNull(req.description()))
                .imageUrl(trimOrNull(req.imageUrl()))
                .displayOrder(req.displayOrder() != null ? req.displayOrder() : 0)
                .isActive(req.isActive() != null ? req.isActive() : true)
                .build());

        recordAudit(AuditAction.CREATE_SHOP_CATEGORY, "category", saved.getId(), null, categorySnapshot(saved));
        return CategoryResponse.from(saved);
    }

    @Transactional
    public CategoryResponse updateCategory(Integer categoryId, AdminCategoryRequest req) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + categoryId));
        Map<String, Object> before = categorySnapshot(category);

        String slug = resolveSlug(req.slug(), req.name());
        categoryRepository.findBySlugIgnoreCase(slug)
                .filter(existing -> !existing.getId().equals(categoryId))
                .ifPresent(dup -> {
                    throw new ConflictException("Category slug already exists: " + slug);
                });

        category.setName(req.name().trim());
        category.setSlug(slug);
        category.setDescription(trimOrNull(req.description()));
        category.setImageUrl(trimOrNull(req.imageUrl()));
        if (req.displayOrder() != null) {
            category.setDisplayOrder(req.displayOrder());
        }
        if (req.isActive() != null) {
            category.setIsActive(req.isActive());
        }

        Category saved = categoryRepository.save(category);
        recordAudit(AuditAction.UPDATE_SHOP_CATEGORY, "category", saved.getId(), before, categorySnapshot(saved));
        return CategoryResponse.from(saved);
    }

    @Transactional
    public void deleteCategory(Integer categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + categoryId));
        Map<String, Object> before = categorySnapshot(category);
        categoryRepository.delete(category);
        recordAudit(AuditAction.DELETE_SHOP_CATEGORY, "category", categoryId, before, null);
    }

    // ==================== PRODUCTS ====================

    @Transactional(readOnly = true)
    public PageResponse<ProductSummaryResponse> listProductsForAdmin(
            Integer fandomId,
            Boolean isPublished,
            String keyword,
            Pageable pageable
    ) {
        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));
            if (fandomId != null) {
                predicates.add(cb.equal(root.get("fandom").get("id"), fandomId));
            }
            if (isPublished != null) {
                predicates.add(cb.equal(root.get("isPublished"), isPublished));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("slug")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Product> page = productRepository.findAll(spec, pageable);
        List<Integer> ids = page.getContent().stream().map(Product::getId).toList();
        Map<Integer, List<ProductSku>> skusByProduct = loadAllSkusByProduct(ids);
        return PageResponse.from(page.map(p ->
                ProductSummaryResponse.from(p, skusByProduct.getOrDefault(p.getId(), List.of()))
        ));
    }

    @Transactional(readOnly = true)
    public ProductDetailResponse getProductDetailForAdmin(Integer productId) {
        Product product = productRepository.findWithDetailsByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        List<ProductOptionResponse> options = catalogService.loadOptionResponses(productId);
        List<ProductSku> skus = skuRepository.findByProduct_IdOrderByIdAsc(productId);
        return ProductDetailResponse.from(product, options, skus);
    }

    @Transactional
    public ProductDetailResponse createProduct(AdminProductRequest req) {
        String slug = resolveSlug(req.slug(), req.name());
        if (productRepository.existsBySlugIgnoreCase(slug)) {
            throw new ConflictException("Product slug already exists: " + slug);
        }

        OfficialFandom fandom = req.fandomId() != null
                ? fandomRepository.findById(req.fandomId())
                        .orElseThrow(() -> new ResourceNotFoundException("Fandom not found: " + req.fandomId()))
                : null;

        Set<Category> categories = resolveCategories(req.categoryIds());
        SaleType saleType = SaleType.fromString(req.saleType());

        Product saved = productRepository.save(Product.builder()
                .fandom(fandom)
                .categories(categories)
                .name(req.name().trim())
                .slug(slug)
                .description(trimOrNull(req.description()))
                .basePrice(req.basePrice())
                .thumbnailUrl(trimOrNull(req.thumbnailUrl()))
                .galleryUrls(cleanStringList(req.galleryUrls()))
                .saleType(saleType.name())
                .badges(cleanStringList(req.badges()))
                .maxPerOrder(req.maxPerOrder() != null ? req.maxPerOrder() : 10)
                .preorderReleaseAt(req.preorderReleaseAt())
                .isPublished(req.isPublished() != null ? req.isPublished() : false)
                .build());

        recordAudit(AuditAction.CREATE_SHOP_PRODUCT, "product", saved.getId(), null, productSnapshot(saved));
        return ProductDetailResponse.from(saved, List.of(), List.of());
    }

    @Transactional
    public ProductDetailResponse updateProduct(Integer productId, AdminProductRequest req) {
        Product product = productRepository.findWithDetailsByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        Map<String, Object> before = productSnapshot(product);

        String slug = resolveSlug(req.slug(), req.name());
        productRepository.findBySlugIgnoreCase(slug)
                .filter(existing -> !existing.getId().equals(productId))
                .ifPresent(dup -> {
                    throw new ConflictException("Product slug already exists: " + slug);
                });

        OfficialFandom fandom = req.fandomId() != null
                ? fandomRepository.findById(req.fandomId())
                        .orElseThrow(() -> new ResourceNotFoundException("Fandom not found: " + req.fandomId()))
                : null;

        product.setFandom(fandom);
        if (req.categoryIds() != null) {
            product.setCategories(resolveCategories(req.categoryIds()));
        }
        product.setName(req.name().trim());
        product.setSlug(slug);
        product.setDescription(trimOrNull(req.description()));
        product.setBasePrice(req.basePrice());
        product.setThumbnailUrl(trimOrNull(req.thumbnailUrl()));
        if (req.galleryUrls() != null) {
            product.setGalleryUrls(cleanStringList(req.galleryUrls()));
        }
        if (req.saleType() != null && !req.saleType().isBlank()) {
            product.setSaleType(SaleType.fromString(req.saleType()).name());
        }
        if (req.badges() != null) {
            product.setBadges(cleanStringList(req.badges()));
        }
        if (req.maxPerOrder() != null) {
            product.setMaxPerOrder(req.maxPerOrder());
        }
        product.setPreorderReleaseAt(req.preorderReleaseAt());
        if (req.isPublished() != null) {
            product.setIsPublished(req.isPublished());
        }

        Product saved = productRepository.save(product);
        recordAudit(AuditAction.UPDATE_SHOP_PRODUCT, "product", saved.getId(), before, productSnapshot(saved));
        return getProductDetailForAdmin(saved.getId());
    }

    @Transactional
    public ProductDetailResponse updateProductPublishStatus(Integer productId, boolean isPublished) {
        Product product = productRepository.findWithDetailsByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        Boolean prev = product.getIsPublished();
        product.setIsPublished(isPublished);
        Product saved = productRepository.save(product);
        recordAudit(
                AuditAction.UPDATE_SHOP_PRODUCT,
                "product",
                saved.getId(),
                Map.of("isPublished", prev != null ? prev : false),
                Map.of("isPublished", isPublished)
        );
        return getProductDetailForAdmin(saved.getId());
    }

    @Transactional
    public void softDeleteProduct(Integer productId) {
        Product product = productRepository.findWithDetailsByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        Map<String, Object> before = productSnapshot(product);
        product.setIsPublished(false);
        product.setDeletedAt(LocalDateTime.now());
        productRepository.save(product);
        recordAudit(AuditAction.DELETE_SHOP_PRODUCT, "product", productId, before, Map.of("deleted", true));
    }

    // ==================== OPTIONS & SKUS ====================

    @Transactional
    public ProductOptionResponse createProductOption(Integer productId, AdminProductOptionRequest req) {
        Product product = productRepository.findWithDetailsByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));

        ProductOption option = optionRepository.save(ProductOption.builder()
                .product(product)
                .name(req.name().trim())
                .position(req.position() != null ? req.position() : 0)
                .build());

        List<ProductValueResponse> valueDtos = new ArrayList<>();
        if (req.values() != null) {
            int order = 1;
            for (AdminOptionValueRequest valReq : req.values()) {
                ProductValue savedVal = valueRepository.save(ProductValue.builder()
                        .option(option)
                        .value(valReq.value().trim())
                        .image(trimOrNull(valReq.image()))
                        .displayOrder(valReq.displayOrder() != null ? valReq.displayOrder() : order++)
                        .build());
                valueDtos.add(ProductValueResponse.from(savedVal));
            }
        }

        recordAudit(
                AuditAction.CREATE_SHOP_OPTION,
                "product_option",
                option.getId(),
                null,
                Map.of("productId", productId, "name", option.getName(), "valueCount", valueDtos.size())
        );
        return ProductOptionResponse.from(option, valueDtos);
    }

    @Transactional
    public void deleteProductOption(Integer productId, Integer optionId) {
        ProductOption option = optionRepository.findById(optionId)
                .orElseThrow(() -> new ResourceNotFoundException("Product option not found: " + optionId));
        if (option.getProduct() == null || !productId.equals(option.getProduct().getId())) {
            throw new ResourceNotFoundException("Option does not belong to product: " + productId);
        }
        optionRepository.delete(option);
        recordAudit(
                AuditAction.DELETE_SHOP_OPTION,
                "product_option",
                optionId,
                Map.of("productId", productId, "name", option.getName()),
                null
        );
    }

    @Transactional
    public ProductSkuResponse createProductSku(Integer productId, AdminProductSkuRequest req) {
        Product product = productRepository.findWithDetailsByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if (skuRepository.findByCodeIgnoreCase(code).isPresent()) {
            throw new ConflictException("SKU code already exists: " + code);
        }

        ProductSku saved = skuRepository.save(ProductSku.builder()
                .product(product)
                .code(code)
                .price(req.price())
                .stock(req.stock())
                .attributeCombination(req.attributeCombination() != null
                        ? new LinkedHashMap<>(req.attributeCombination())
                        : new LinkedHashMap<>())
                .imageUrl(trimOrNull(req.imageUrl()))
                .isActive(req.isActive() != null ? req.isActive() : true)
                .build());

        recordAudit(AuditAction.CREATE_SHOP_SKU, "product_sku", saved.getId(), null, skuSnapshot(saved));
        return ProductSkuResponse.from(saved);
    }

    @Transactional
    public ProductSkuResponse updateProductSku(Integer productId, Integer skuId, AdminProductSkuRequest req) {
        ProductSku sku = skuRepository.findWithProductById(skuId)
                .orElseThrow(() -> new ResourceNotFoundException("SKU not found: " + skuId));
        if (sku.getProduct() == null || !productId.equals(sku.getProduct().getId())) {
            throw new ResourceNotFoundException("SKU does not belong to product: " + productId);
        }
        Map<String, Object> before = skuSnapshot(sku);

        String code = req.code().trim().toUpperCase(Locale.ROOT);
        skuRepository.findByCodeIgnoreCase(code)
                .filter(existing -> !existing.getId().equals(skuId))
                .ifPresent(dup -> {
                    throw new ConflictException("SKU code already exists: " + code);
                });

        sku.setCode(code);
        sku.setPrice(req.price());
        sku.setStock(req.stock());
        if (req.attributeCombination() != null) {
            sku.setAttributeCombination(new LinkedHashMap<>(req.attributeCombination()));
        }
        sku.setImageUrl(trimOrNull(req.imageUrl()));
        if (req.isActive() != null) {
            sku.setIsActive(req.isActive());
        }

        ProductSku saved = skuRepository.save(sku);
        recordAudit(AuditAction.UPDATE_SHOP_SKU, "product_sku", saved.getId(), before, skuSnapshot(saved));
        return ProductSkuResponse.from(saved);
    }

    @Transactional
    public void deactivateProductSku(Integer productId, Integer skuId) {
        ProductSku sku = skuRepository.findWithProductById(skuId)
                .orElseThrow(() -> new ResourceNotFoundException("SKU not found: " + skuId));
        if (sku.getProduct() == null || !productId.equals(sku.getProduct().getId())) {
            throw new ResourceNotFoundException("SKU does not belong to product: " + productId);
        }
        Map<String, Object> before = skuSnapshot(sku);
        sku.setIsActive(false);
        skuRepository.save(sku);
        recordAudit(AuditAction.DELETE_SHOP_SKU, "product_sku", skuId, before, Map.of("isActive", false));
    }

    // ==================== ORDERS & FULFILLMENT ====================

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listOrdersForAdmin(
            String status,
            String paymentStatus,
            String orderCode,
            LocalDateTime from,
            LocalDateTime to,
            Pageable pageable
    ) {
        Specification<ShopOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("status")), OrderStatus.fromString(status).name()));
            }
            if (paymentStatus != null && !paymentStatus.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("paymentStatus")), paymentStatus.trim().toUpperCase(Locale.ROOT)));
            }
            if (orderCode != null && !orderCode.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("orderCode")), "%" + orderCode.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<ShopOrder> page = orderRepository.findAll(spec, pageable);
        return orderService.buildOrderPageResponse(page);
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long orderId, AdminUpdateOrderStatusRequest req) {
        ShopOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));

        OrderStatus current = OrderStatus.fromString(order.getStatus());
        OrderStatus target = OrderStatus.fromString(req.status());
        String previousStatus = order.getStatus();
        String previousTracking = order.getTrackingNumber();
        LocalDateTime now = LocalDateTime.now();

        ShopOrder saved;
        if (target == OrderStatus.CANCELLED) {
            if (current != OrderStatus.PENDING_PAYMENT
                    && current != OrderStatus.PAID
                    && current != OrderStatus.CONFIRMED
                    && current != OrderStatus.PACKING) {
                throw new BadRequestException("Cannot cancel order from status: " + current.name());
            }
            String reason = (req.cancelReason() != null && !req.cancelReason().isBlank())
                    ? req.cancelReason().trim()
                    : "Cancelled by administrator";
            saved = orderService.cancelAndRestoreOrder(order, reason, now);
        } else if (target == OrderStatus.PACKING) {
            if (current != OrderStatus.PAID && current != OrderStatus.CONFIRMED) {
                throw new BadRequestException("Order must be PAID or CONFIRMED before moving to PACKING");
            }
            order.setStatus(OrderStatus.PACKING.name());
            saved = orderRepository.save(order);
        } else if (target == OrderStatus.SHIPPING) {
            if (current != OrderStatus.PACKING) {
                throw new BadRequestException("Order must be in PACKING status before SHIPPING");
            }
            if (req.trackingNumber() == null || req.trackingNumber().isBlank()) {
                throw new BadRequestException("trackingNumber is required when moving order to SHIPPING");
            }
            order.setStatus(OrderStatus.SHIPPING.name());
            order.setTrackingNumber(req.trackingNumber().trim());
            order.setShippedAt(now);
            saved = orderRepository.save(order);
        } else if (target == OrderStatus.DELIVERED) {
            if (current != OrderStatus.SHIPPING) {
                throw new BadRequestException("Order must be in SHIPPING status before DELIVERED");
            }
            order.setStatus(OrderStatus.DELIVERED.name());
            order.setDeliveredAt(now);
            saved = orderRepository.save(order);
        } else {
            throw new BadRequestException("Unsupported admin transition to status: " + target.name());
        }

        Integer recordId = (saved.getId() != null && saved.getId() <= Integer.MAX_VALUE)
                ? saved.getId().intValue()
                : null;
        Map<String, Object> oldVals = new LinkedHashMap<>();
        oldVals.put("status", previousStatus);
        oldVals.put("trackingNumber", previousTracking);

        Map<String, Object> newVals = new LinkedHashMap<>();
        newVals.put("status", saved.getStatus());
        newVals.put("trackingNumber", saved.getTrackingNumber());
        newVals.put("paymentStatus", saved.getPaymentStatus());

        recordAudit(AuditAction.UPDATE_SHOP_ORDER_STATUS, "order", recordId, oldVals, newVals);

        if (saved.getUser() != null) {
            String message = switch (target) {
                case PACKING -> "Your order " + saved.getOrderCode() + " is now being packed.";
                case SHIPPING -> "Your order " + saved.getOrderCode() + " has shipped! Tracking: " + saved.getTrackingNumber();
                case DELIVERED -> "Your order " + saved.getOrderCode() + " has been delivered. You can now confirm delivery and leave a review.";
                case CANCELLED -> "Your order " + saved.getOrderCode() + " was cancelled by the shop administrator.";
                default -> "Order " + saved.getOrderCode() + " status updated to " + saved.getStatus() + ".";
            };
            orderService.notifyOrderStatus(
                    saved.getUser().getId(),
                    saved,
                    "Order Update: " + saved.getOrderCode(),
                    message
            );
        }

        return orderService.toOrderResponse(saved);
    }

    // ==================== VOUCHERS ====================

    @Transactional(readOnly = true)
    public List<VoucherResponse> listAllVouchers() {
        return voucherRepository.findAllByOrderByIdDesc().stream().map(VoucherResponse::from).toList();
    }

    @Transactional
    public VoucherResponse createVoucher(AdminVoucherRequest req) {
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if (voucherRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Voucher code already exists: " + code);
        }
        DiscountType discountType = DiscountType.fromString(req.discountType());
        if (discountType == DiscountType.PERCENT && req.discountValue() > 100) {
            throw new BadRequestException("Percentage voucher discountValue must not exceed 100");
        }
        if (req.startAt() != null && req.endAt() != null && req.endAt().isBefore(req.startAt())) {
            throw new BadRequestException("Voucher endAt must be after startAt");
        }

        OfficialFandom fandom = req.fandomId() != null
                ? fandomRepository.findById(req.fandomId())
                        .orElseThrow(() -> new ResourceNotFoundException("Fandom not found: " + req.fandomId()))
                : null;

        Voucher saved = voucherRepository.save(Voucher.builder()
                .code(code)
                .description(trimOrNull(req.description()))
                .fandom(fandom)
                .discountType(discountType.name())
                .discountValue(req.discountValue())
                .maxDiscountAmount(req.maxDiscountAmount())
                .minOrderValue(req.minOrderValue() != null ? req.minOrderValue() : 0)
                .totalUsageLimit(req.totalUsageLimit())
                .userUsageLimit(req.userUsageLimit() != null ? req.userUsageLimit() : 1)
                .usedCount(0)
                .startAt(req.startAt())
                .endAt(req.endAt())
                .isActive(req.isActive() != null ? req.isActive() : true)
                .build());

        recordAudit(AuditAction.CREATE_SHOP_VOUCHER, "voucher", saved.getId(), null, voucherSnapshot(saved));
        return VoucherResponse.from(saved);
    }

    @Transactional
    public VoucherResponse updateVoucher(Integer voucherId, AdminVoucherRequest req) {
        Voucher voucher = voucherRepository.findById(voucherId)
                .orElseThrow(() -> new ResourceNotFoundException("Voucher not found: " + voucherId));
        Map<String, Object> before = voucherSnapshot(voucher);

        String code = req.code().trim().toUpperCase(Locale.ROOT);
        voucherRepository.findByCodeIgnoreCase(code)
                .filter(existing -> !existing.getId().equals(voucherId))
                .ifPresent(dup -> {
                    throw new ConflictException("Voucher code already exists: " + code);
                });

        DiscountType discountType = DiscountType.fromString(req.discountType());
        if (discountType == DiscountType.PERCENT && req.discountValue() > 100) {
            throw new BadRequestException("Percentage voucher discountValue must not exceed 100");
        }
        if (req.startAt() != null && req.endAt() != null && req.endAt().isBefore(req.startAt())) {
            throw new BadRequestException("Voucher endAt must be after startAt");
        }

        OfficialFandom fandom = req.fandomId() != null
                ? fandomRepository.findById(req.fandomId())
                        .orElseThrow(() -> new ResourceNotFoundException("Fandom not found: " + req.fandomId()))
                : null;

        voucher.setCode(code);
        voucher.setDescription(trimOrNull(req.description()));
        voucher.setFandom(fandom);
        voucher.setDiscountType(discountType.name());
        voucher.setDiscountValue(req.discountValue());
        voucher.setMaxDiscountAmount(req.maxDiscountAmount());
        voucher.setMinOrderValue(req.minOrderValue() != null ? req.minOrderValue() : 0);
        voucher.setTotalUsageLimit(req.totalUsageLimit());
        if (req.userUsageLimit() != null) {
            voucher.setUserUsageLimit(req.userUsageLimit());
        }
        voucher.setStartAt(req.startAt());
        voucher.setEndAt(req.endAt());
        if (req.isActive() != null) {
            voucher.setIsActive(req.isActive());
        }

        Voucher saved = voucherRepository.save(voucher);
        recordAudit(AuditAction.UPDATE_SHOP_VOUCHER, "voucher", saved.getId(), before, voucherSnapshot(saved));
        return VoucherResponse.from(saved);
    }

    @Transactional
    public VoucherResponse toggleVoucherActive(Integer voucherId, boolean isActive) {
        Voucher voucher = voucherRepository.findById(voucherId)
                .orElseThrow(() -> new ResourceNotFoundException("Voucher not found: " + voucherId));
        Boolean prev = voucher.getIsActive();
        voucher.setIsActive(isActive);
        Voucher saved = voucherRepository.save(voucher);
        recordAudit(
                AuditAction.UPDATE_SHOP_VOUCHER,
                "voucher",
                saved.getId(),
                Map.of("isActive", prev != null ? prev : false),
                Map.of("isActive", isActive)
        );
        return VoucherResponse.from(saved);
    }

    // ==================== REVIEWS MODERATION ====================

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> listReviewsForAdmin(Boolean isHidden, Pageable pageable) {
        Page<ProductReview> page = (isHidden != null)
                ? reviewRepository.findByIsHiddenOrderByCreatedAtDescIdDesc(isHidden, pageable)
                : reviewRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
        return PageResponse.from(page.map(ReviewResponse::from));
    }

    @Transactional
    public ReviewResponse updateReviewVisibility(Long reviewId, boolean isHidden) {
        ProductReview review = reviewRepository.findWithProductById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + reviewId));
        Boolean prev = review.getIsHidden();
        review.setIsHidden(isHidden);
        ProductReview saved = reviewRepository.save(review);

        if (saved.getProduct() != null) {
            reviewService.recomputeProductRatingStats(saved.getProduct().getId());
        }

        Integer recordId = (saved.getId() != null && saved.getId() <= Integer.MAX_VALUE)
                ? saved.getId().intValue()
                : null;
        recordAudit(
                AuditAction.MODERATE_SHOP_REVIEW,
                "product_review",
                recordId,
                Map.of("isHidden", prev != null ? prev : false),
                Map.of("isHidden", isHidden)
        );
        return ReviewResponse.from(saved);
    }

    // ==================== ANALYTICS ====================

    @Transactional(readOnly = true)
    public ShopAnalyticsOverviewResponse getAnalyticsOverview(int lowStockThreshold) {
        int threshold = Math.max(0, lowStockThreshold);
        long totalRevenue = orderRepository.sumPaidRevenueCents() != null ? orderRepository.sumPaidRevenueCents() : 0L;
        long totalOrders = orderRepository.count();

        Map<String, Long> countsByStatus = new LinkedHashMap<>();
        for (Object[] row : orderRepository.countGroupedByStatus()) {
            if (row != null && row.length >= 2 && row[0] != null && row[1] instanceof Number cnt) {
                countsByStatus.put(row[0].toString(), cnt.longValue());
            }
        }

        Specification<Product> activeSpec = (root, query, cb) -> cb.isNull(root.get("deletedAt"));
        Page<Product> topProductsPage = productRepository.findAll(
                activeSpec,
                PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "soldCount").and(Sort.by(Sort.Direction.DESC, "id")))
        );
        List<ShopAnalyticsOverviewResponse.TopSellingProductItem> topSelling = topProductsPage.getContent().stream()
                .map(p -> new ShopAnalyticsOverviewResponse.TopSellingProductItem(
                        p.getId(),
                        p.getName(),
                        p.getSlug(),
                        p.getBasePrice(),
                        p.getSoldCount() != null ? p.getSoldCount() : 0,
                        p.getThumbnailUrl()
                ))
                .toList();

        List<ShopAnalyticsOverviewResponse.LowStockSkuItem> lowStock = skuRepository.findLowStockSkus(threshold)
                .stream()
                .limit(20)
                .map(s -> new ShopAnalyticsOverviewResponse.LowStockSkuItem(
                        s.getId(),
                        s.getProduct() != null ? s.getProduct().getId() : null,
                        s.getProduct() != null ? s.getProduct().getName() : null,
                        s.getCode(),
                        s.getStock(),
                        s.getPrice()
                ))
                .toList();

        return new ShopAnalyticsOverviewResponse(totalRevenue, totalOrders, countsByStatus, topSelling, lowStock);
    }

    // ==================== HELPERS ====================

    private Set<Category> resolveCategories(List<Integer> categoryIds) {
        if (categoryIds == null || categoryIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        return new LinkedHashSet<>(categoryRepository.findAllById(categoryIds));
    }

    private Map<Integer, List<ProductSku>> loadAllSkusByProduct(List<Integer> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, List<ProductSku>> grouped = new LinkedHashMap<>();
        for (Integer pid : productIds) {
            grouped.put(pid, skuRepository.findByProduct_IdOrderByIdAsc(pid));
        }
        return grouped;
    }

    private String resolveSlug(String rawSlug, String fallbackName) {
        String candidate = (rawSlug != null && !rawSlug.isBlank())
                ? ShopSlugUtil.toSlug(rawSlug)
                : ShopSlugUtil.toSlug(fallbackName);
        if (candidate.isEmpty()) {
            throw new BadRequestException("Could not generate a valid slug");
        }
        return candidate;
    }

    private List<String> cleanStringList(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> clean = new ArrayList<>();
        for (String item : raw) {
            if (item != null && !item.isBlank()) {
                clean.add(item.trim());
            }
        }
        return clean;
    }

    private String trimOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void recordAudit(
            AuditAction action,
            String tableName,
            Integer recordId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues
    ) {
        if (auditLogService != null) {
            auditLogService.record(action, tableName, recordId, oldValues, newValues);
        }
    }

    private Map<String, Object> categorySnapshot(Category c) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", c.getId());
        snap.put("name", c.getName());
        snap.put("slug", c.getSlug());
        snap.put("isActive", c.getIsActive());
        return snap;
    }

    private Map<String, Object> productSnapshot(Product p) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", p.getId());
        snap.put("name", p.getName());
        snap.put("slug", p.getSlug());
        snap.put("basePrice", p.getBasePrice());
        snap.put("saleType", p.getSaleType());
        snap.put("isPublished", p.getIsPublished());
        return snap;
    }

    private Map<String, Object> skuSnapshot(ProductSku s) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", s.getId());
        snap.put("code", s.getCode());
        snap.put("price", s.getPrice());
        snap.put("stock", s.getStock());
        snap.put("isActive", s.getIsActive());
        return snap;
    }

    private Map<String, Object> voucherSnapshot(Voucher v) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", v.getId());
        snap.put("code", v.getCode());
        snap.put("discountType", v.getDiscountType());
        snap.put("discountValue", v.getDiscountValue());
        snap.put("isActive", v.getIsActive());
        return snap;
    }
}
