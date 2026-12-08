package project.illit.smedia.shop.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.shop.dto.CategoryResponse;
import project.illit.smedia.shop.dto.ProductDetailResponse;
import project.illit.smedia.shop.dto.ProductSummaryResponse;
import project.illit.smedia.shop.entity.Category;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductOption;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.entity.ProductValue;
import project.illit.smedia.shop.repository.CategoryRepository;
import project.illit.smedia.shop.repository.ProductOptionRepository;
import project.illit.smedia.shop.repository.ProductRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.shop.repository.ProductValueRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShopCatalogServiceTest {

    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductOptionRepository optionRepository;
    @Mock
    private ProductValueRepository valueRepository;
    @Mock
    private ProductSkuRepository skuRepository;
    @Mock
    private OfficialFandomRepository fandomRepository;

    private ShopCatalogService catalogService;
    private Product sampleProduct;
    private ProductSku sku1;
    private ProductSku sku2;

    @BeforeEach
    void setUp() {
        catalogService = new ShopCatalogService(
                categoryRepository,
                productRepository,
                optionRepository,
                valueRepository,
                skuRepository,
                fandomRepository
        );

        OfficialFandom illit = OfficialFandom.builder().id(1).name("ILLIT").status("ACTIVE").build();
        Category albums = Category.builder().id(1).name("Albums").slug("albums").isActive(true).displayOrder(1).build();

        sampleProduct = Product.builder()
                .id(10)
                .fandom(illit)
                .categories(Set.of(albums))
                .name("ILLIT 2nd Mini Album")
                .slug("illit-2nd-mini-album")
                .basePrice(2190)
                .saleType("STANDARD")
                .maxPerOrder(5)
                .isPublished(true)
                .avgRating(new BigDecimal("4.90"))
                .reviewCount(12)
                .soldCount(100)
                .build();

        sku1 = ProductSku.builder()
                .id(101)
                .product(sampleProduct)
                .code("ILLIT-TO")
                .price(2190)
                .stock(10)
                .attributeCombination(Map.of("Version", "TO"))
                .isActive(true)
                .build();

        sku2 = ProductSku.builder()
                .id(102)
                .product(sampleProduct)
                .code("ILLIT-BETW")
                .price(2290)
                .stock(5)
                .attributeCombination(Map.of("Version", "BETWEEN"))
                .isActive(true)
                .build();
    }

    @Test
    void listActiveCategoriesMapsDtos() {
        when(categoryRepository.findByIsActiveTrueOrderByDisplayOrderAscIdAsc())
                .thenReturn(List.of(Category.builder().id(1).name("Albums").slug("albums").isActive(true).build()));

        List<CategoryResponse> result = catalogService.listActiveCategories();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).slug()).isEqualTo("albums");
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchProductsAggregatesSkuPricesAndTotalStock() {
        when(fandomRepository.findByNameIgnoreCase("illit"))
                .thenReturn(Optional.of(sampleProduct.getFandom()));
        when(productRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(sampleProduct)));
        when(skuRepository.findByProduct_IdInAndIsActiveTrueOrderByIdAsc(List.of(10)))
                .thenReturn(List.of(sku1, sku2));

        PageResponse<ProductSummaryResponse> page = catalogService.searchProducts(
                "illit", null, null, null, null, true, "newest", PageRequest.of(0, 20)
        );

        assertThat(page.getItems()).hasSize(1);
        ProductSummaryResponse item = page.getItems().get(0);
        assertThat(item.minSkuPrice()).isEqualTo(2190);
        assertThat(item.maxSkuPrice()).isEqualTo(2290);
        assertThat(item.totalStock()).isEqualTo(15);
        assertThat(item.inStock()).isTrue();
        assertThat(item.defaultSkuId()).isEqualTo(101);
        assertThat(item.skuCount()).isEqualTo(2);
    }

    @Test
    void getProductDetailLoadsOptionsValuesAndSkusBySlug() {
        ProductOption opt = ProductOption.builder().id(5).product(sampleProduct).name("Version").position(1).build();
        ProductValue v1 = ProductValue.builder().id(51).option(opt).value("TO").displayOrder(1).build();

        when(productRepository.findWithDetailsBySlugIgnoreCaseAndDeletedAtIsNull("illit-2nd-mini-album"))
                .thenReturn(Optional.of(sampleProduct));
        when(optionRepository.findByProduct_IdOrderByPositionAscIdAsc(10)).thenReturn(List.of(opt));
        when(valueRepository.findByOption_IdInOrderByDisplayOrderAscIdAsc(List.of(5))).thenReturn(List.of(v1));
        when(skuRepository.findByProduct_IdAndIsActiveTrueOrderByIdAsc(10)).thenReturn(List.of(sku1, sku2));

        ProductDetailResponse detail = catalogService.getProductDetail("illit-2nd-mini-album");

        assertThat(detail.id()).isEqualTo(10);
        assertThat(detail.options()).hasSize(1);
        assertThat(detail.options().get(0).values()).hasSize(1);
        assertThat(detail.skus()).hasSize(2);
    }

    @Test
    void getProductDetailRejectsUnpublishedProduct() {
        sampleProduct.setIsPublished(false);
        when(productRepository.findWithDetailsByIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(sampleProduct));

        assertThatThrownBy(() -> catalogService.getProductDetail("10"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
