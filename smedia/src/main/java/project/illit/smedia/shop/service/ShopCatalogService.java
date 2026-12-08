package project.illit.smedia.shop.service;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.shop.dto.CategoryResponse;
import project.illit.smedia.shop.dto.ProductDetailResponse;
import project.illit.smedia.shop.dto.ProductOptionResponse;
import project.illit.smedia.shop.dto.ProductSummaryResponse;
import project.illit.smedia.shop.dto.ProductValueResponse;
import project.illit.smedia.shop.entity.Category;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductOption;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.entity.ProductValue;
import project.illit.smedia.shop.entity.SaleType;
import project.illit.smedia.shop.repository.CategoryRepository;
import project.illit.smedia.shop.repository.ProductOptionRepository;
import project.illit.smedia.shop.repository.ProductRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.shop.repository.ProductValueRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ShopCatalogService {

    private static final Pattern DIGITS_ONLY = Pattern.compile("^\\d+$");

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductOptionRepository optionRepository;
    private final ProductValueRepository valueRepository;
    private final ProductSkuRepository skuRepository;
    private final OfficialFandomRepository fandomRepository;

    @Transactional(readOnly = true)
    public List<CategoryResponse> listActiveCategories() {
        return categoryRepository.findByIsActiveTrueOrderByDisplayOrderAscIdAsc()
                .stream()
                .map(CategoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductSummaryResponse> searchProducts(
            String fandomSlug,
            Integer fandomId,
            Integer categoryId,
            String saleType,
            String keyword,
            Boolean inStock,
            String sortParam,
            Pageable pageable
    ) {
        Pageable sortedPageable = PageRequest.of(
                Math.max(0, pageable.getPageNumber()),
                Math.min(Math.max(1, pageable.getPageSize()), 100),
                resolveSort(sortParam)
        );

        Integer resolvedFandomId = fandomId;
        if (resolvedFandomId == null && fandomSlug != null && !fandomSlug.isBlank()) {
            resolvedFandomId = resolveFandomIdBySlugOrName(fandomSlug);
            if (resolvedFandomId == null) {
                return PageResponse.from(new PageImpl<>(List.of(), sortedPageable, 0));
            }
        }

        final Integer effectiveFandomId = resolvedFandomId;
        final String normalizedSaleType = (saleType != null && !saleType.isBlank())
                ? SaleType.fromString(saleType).name()
                : null;
        final String trimmedKeyword = (keyword != null && !keyword.isBlank())
                ? keyword.trim().toLowerCase(Locale.ROOT)
                : null;

        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.get("isPublished")));
            predicates.add(cb.isNull(root.get("deletedAt")));

            if (effectiveFandomId != null) {
                predicates.add(cb.equal(root.get("fandom").get("id"), effectiveFandomId));
            }
            if (categoryId != null) {
                query.distinct(true);
                Join<Product, Category> categoryJoin = root.join("categories", JoinType.INNER);
                predicates.add(cb.equal(categoryJoin.get("id"), categoryId));
            }
            if (normalizedSaleType != null) {
                predicates.add(cb.equal(cb.upper(root.get("saleType")), normalizedSaleType));
            }
            if (trimmedKeyword != null) {
                String pattern = "%" + escapeLike(trimmedKeyword) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern, '\\')
                ));
            }
            if (Boolean.TRUE.equals(inStock)) {
                Subquery<Integer> stockSubquery = query.subquery(Integer.class);
                Root<ProductSku> skuRoot = stockSubquery.from(ProductSku.class);
                stockSubquery.select(skuRoot.get("id"))
                        .where(
                                cb.equal(skuRoot.get("product"), root),
                                cb.isTrue(skuRoot.get("isActive")),
                                cb.greaterThan(skuRoot.get("stock"), 0)
                        );
                predicates.add(cb.exists(stockSubquery));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Product> page = productRepository.findAll(spec, sortedPageable);
        List<Integer> productIds = page.getContent().stream().map(Product::getId).toList();
        Map<Integer, List<ProductSku>> skusByProduct = loadActiveSkusByProduct(productIds);

        Page<ProductSummaryResponse> mapped = page.map(product ->
                ProductSummaryResponse.from(product, skusByProduct.getOrDefault(product.getId(), List.of()))
        );
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public ProductDetailResponse getProductDetail(String idOrSlug) {
        if (idOrSlug == null || idOrSlug.isBlank()) {
            throw new ResourceNotFoundException("Product identifier is required");
        }
        String trimmed = idOrSlug.trim();

        Product product;
        if (DIGITS_ONLY.matcher(trimmed).matches()) {
            Integer id = Integer.parseInt(trimmed);
            product = productRepository.findWithDetailsByIdAndDeletedAtIsNull(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + trimmed));
        } else {
            product = productRepository.findWithDetailsBySlugIgnoreCaseAndDeletedAtIsNull(trimmed)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + trimmed));
        }

        if (!Boolean.TRUE.equals(product.getIsPublished())) {
            throw new ResourceNotFoundException("Product not found: " + trimmed);
        }

        List<ProductOptionResponse> optionDtos = loadOptionResponses(product.getId());
        List<ProductSku> activeSkus = skuRepository.findByProduct_IdAndIsActiveTrueOrderByIdAsc(product.getId());
        return ProductDetailResponse.from(product, optionDtos, activeSkus);
    }

    public List<ProductOptionResponse> loadOptionResponses(Integer productId) {
        List<ProductOption> options = optionRepository.findByProduct_IdOrderByPositionAscIdAsc(productId);
        if (options.isEmpty()) {
            return List.of();
        }
        List<Integer> optionIds = options.stream().map(ProductOption::getId).toList();
        Map<Integer, List<ProductValueResponse>> valuesByOption = new LinkedHashMap<>();
        for (ProductValue val : valueRepository.findByOption_IdInOrderByDisplayOrderAscIdAsc(optionIds)) {
            Integer optId = val.getOption().getId();
            valuesByOption.computeIfAbsent(optId, ignored -> new ArrayList<>())
                    .add(ProductValueResponse.from(val));
        }

        return options.stream()
                .map(opt -> ProductOptionResponse.from(opt, valuesByOption.getOrDefault(opt.getId(), List.of())))
                .toList();
    }

    private Map<Integer, List<ProductSku>> loadActiveSkusByProduct(List<Integer> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, List<ProductSku>> grouped = new LinkedHashMap<>();
        for (ProductSku sku : skuRepository.findByProduct_IdInAndIsActiveTrueOrderByIdAsc(productIds)) {
            if (sku.getProduct() != null) {
                grouped.computeIfAbsent(sku.getProduct().getId(), ignored -> new ArrayList<>()).add(sku);
            }
        }
        return grouped;
    }

    private Integer resolveFandomIdBySlugOrName(String raw) {
        String trimmed = raw.trim();
        OptionalFandomMatch direct = fandomRepository.findByNameIgnoreCase(trimmed)
                .map(f -> new OptionalFandomMatch(f.getId()))
                .orElse(null);
        if (direct != null) {
            return direct.id();
        }
        String targetSlug = ShopSlugUtil.toSlug(trimmed);
        if (targetSlug.isEmpty()) {
            return null;
        }
        for (OfficialFandom fandom : fandomRepository.findAll()) {
            if (targetSlug.equals(ShopSlugUtil.toSlug(fandom.getName()))) {
                return fandom.getId();
            }
        }
        return null;
    }

    private record OptionalFandomMatch(Integer id) {
    }

    private Sort resolveSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        }
        return switch (sortParam.trim().toLowerCase(Locale.ROOT)) {
            case "price_asc", "price-asc" ->
                    Sort.by(Sort.Direction.ASC, "basePrice").and(Sort.by(Sort.Direction.DESC, "id"));
            case "price_desc", "price-desc" ->
                    Sort.by(Sort.Direction.DESC, "basePrice").and(Sort.by(Sort.Direction.DESC, "id"));
            case "best_selling", "best-selling", "popular" ->
                    Sort.by(Sort.Direction.DESC, "soldCount").and(Sort.by(Sort.Direction.DESC, "id"));
            case "rating" ->
                    Sort.by(Sort.Direction.DESC, "avgRating").and(Sort.by(Sort.Direction.DESC, "reviewCount"));
            default ->
                    Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        };
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
