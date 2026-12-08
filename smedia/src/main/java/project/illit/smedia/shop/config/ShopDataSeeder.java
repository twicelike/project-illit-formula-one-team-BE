package project.illit.smedia.shop.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.shop.entity.Category;
import project.illit.smedia.shop.entity.DiscountType;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductOption;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.entity.ProductValue;
import project.illit.smedia.shop.entity.SaleType;
import project.illit.smedia.shop.entity.Voucher;
import project.illit.smedia.shop.repository.CategoryRepository;
import project.illit.smedia.shop.repository.ProductOptionRepository;
import project.illit.smedia.shop.repository.ProductRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.shop.repository.ProductValueRepository;
import project.illit.smedia.shop.repository.VoucherRepository;
import project.illit.smedia.user.repository.UserRepository;
import project.illit.smedia.wallet.service.WalletService;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Component
@Profile("dev")
@Order(3)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed-initial-data", havingValue = "true", matchIfMissing = false)
public class ShopDataSeeder implements ApplicationRunner {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductOptionRepository optionRepository;
    private final ProductValueRepository valueRepository;
    private final ProductSkuRepository skuRepository;
    private final VoucherRepository voucherRepository;
    private final OfficialFandomRepository fandomRepository;
    private final UserRepository userRepository;
    private final WalletService walletService;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        try {
            Category albums = ensureCategory("Albums", "albums", "Official physical albums and special editions", 1);
            Category lightSticks = ensureCategory("Light Sticks", "light-sticks", "Official fanlight cheering sticks & accessories", 2);
            Category apparel = ensureCategory("Apparel", "apparel", "Tour hoodies, sweatshirts, and artist-designed wearables", 3);
            Category seasonsGreetings = ensureCategory("Season's Greetings", "seasons-greetings", "Annual calendars, photobooks & desk sets", 4);
            Category accessories = ensureCategory("Accessories", "accessories", "Photocard holders, keyrings, and everyday goods", 5);

            OfficialFandom illit = fandomRepository.findByNameIgnoreCase("ILLIT").orElse(null);
            OfficialFandom lsf = fandomRepository.findByNameIgnoreCase("LE SSERAFIM").orElse(null);
            OfficialFandom svt = fandomRepository.findByNameIgnoreCase("SEVENTEEN").orElse(null);
            OfficialFandom bts = fandomRepository.findByNameIgnoreCase("BTS").orElse(null);
            OfficialFandom enhypen = fandomRepository.findByNameIgnoreCase("ENHYPEN").orElse(null);

            seedIllitMiniAlbum(illit, albums);
            seedIllitLightStick(illit, lightSticks);
            seedIllitHoodie(illit, apparel);
            seedIllitMembershipBinder(illit, accessories);
            seedLsfAlbum(lsf, albums);
            seedSvtCaratBong(svt, lightSticks);
            seedBtsAnthology(bts, albums);
            seedEnhypenSeasonsGreetings(enhypen, seasonsGreetings);

            seedVouchers(illit);
            seedDevWallets();
        } catch (Exception ex) {
            log.warn("ShopDataSeeder skipped or partially completed: {}", ex.getMessage());
        }
    }

    private Category ensureCategory(String name, String slug, String description, int displayOrder) {
        return categoryRepository.findBySlugIgnoreCase(slug)
                .orElseGet(() -> categoryRepository.save(Category.builder()
                        .name(name)
                        .slug(slug)
                        .description(description)
                        .displayOrder(displayOrder)
                        .isActive(true)
                        .build()));
    }

    private void seedIllitMiniAlbum(OfficialFandom illit, Category albums) {
        String slug = "illit-2nd-mini-album-ill-like-you";
        if (productRepository.existsBySlugIgnoreCase(slug)) {
            return;
        }
        Product product = productRepository.save(Product.builder()
                .fandom(illit)
                .categories(Set.of(albums))
                .name("ILLIT 2nd Mini Album 'I'LL LIKE YOU'")
                .slug(slug)
                .description("Includes photobook (96p), CD-R, random photocards (2 of 5), sticker pack, and Weverse Shop pre-order photo frame.")
                .basePrice(2190)
                .thumbnailUrl("/sites/weverse/hero/slide-15.webp")
                .galleryUrls(List.of("/sites/weverse/hero/slide-15.webp", "/sites/weverse/hero/slide-07.webp"))
                .saleType(SaleType.STANDARD.name())
                .badges(List.of("WEVERSE GIFT", "BESTSELLER"))
                .maxPerOrder(5)
                .isPublished(true)
                .soldCount(1420)
                .build());

        ProductOption versionOpt = saveOption(product, "Version", 1);
        saveValue(versionOpt, "TO Ver.", "/sites/weverse/hero/slide-15.webp", 1);
        saveValue(versionOpt, "WITH Ver.", "/sites/weverse/hero/slide-07.webp", 2);
        saveValue(versionOpt, "BETWEEN Ver.", "/sites/weverse/hero/slide-04.webp", 3);

        saveSku(product, "ILLIT-ILY-TO", 2190, 45, Map.of("Version", "TO Ver."), "/sites/weverse/hero/slide-15.webp");
        saveSku(product, "ILLIT-ILY-WITH", 2190, 38, Map.of("Version", "WITH Ver."), "/sites/weverse/hero/slide-07.webp");
        saveSku(product, "ILLIT-ILY-BETW", 2290, 20, Map.of("Version", "BETWEEN Ver."), "/sites/weverse/hero/slide-04.webp");
    }

    private void seedIllitLightStick(OfficialFandom illit, Category lightSticks) {
        String slug = "illit-official-light-stick";
        if (productRepository.existsBySlugIgnoreCase(slug)) {
            return;
        }
        Product product = productRepository.save(Product.builder()
                .fandom(illit)
                .categories(Set.of(lightSticks))
                .name("ILLIT Official Light Stick")
                .slug(slug)
                .description("Official ILLIT concert light stick featuring Bluetooth central control sync, wrist strap, and dust bag.")
                .basePrice(4800)
                .thumbnailUrl("/sites/weverse/hero/slide-07.webp")
                .galleryUrls(List.of("/sites/weverse/hero/slide-07.webp"))
                .saleType(SaleType.STANDARD.name())
                .badges(List.of("OFFICIAL MERCH"))
                .maxPerOrder(2)
                .isPublished(true)
                .soldCount(890)
                .build());

        ProductOption editionOpt = saveOption(product, "Edition", 1);
        saveValue(editionOpt, "Standard", "/sites/weverse/hero/slide-07.webp", 1);

        saveSku(product, "ILLIT-LS-01", 4800, 30, Map.of("Edition", "Standard"), "/sites/weverse/hero/slide-07.webp");
    }

    private void seedIllitHoodie(OfficialFandom illit, Category apparel) {
        String slug = "illit-super-real-me-oversized-hoodie";
        if (productRepository.existsBySlugIgnoreCase(slug)) {
            return;
        }
        Product product = productRepository.save(Product.builder()
                .fandom(illit)
                .categories(Set.of(apparel))
                .name("ILLIT 'SUPER REAL ME' Oversized Hoodie")
                .slug(slug)
                .description("Heavyweight 100% cotton French terry hoodie with embroidered front crest and pastel back graphic.")
                .basePrice(6800)
                .thumbnailUrl("/sites/weverse/hero/slide-05.webp")
                .galleryUrls(List.of("/sites/weverse/hero/slide-05.webp", "/sites/weverse/hero/slide-06.webp"))
                .saleType(SaleType.LIMITED.name())
                .badges(List.of("LIMITED", "APPAREL"))
                .maxPerOrder(2)
                .isPublished(true)
                .soldCount(310)
                .build());

        ProductOption colorOpt = saveOption(product, "Color", 1);
        saveValue(colorOpt, "Cream", "/sites/weverse/hero/slide-05.webp", 1);
        saveValue(colorOpt, "Charcoal", "/sites/weverse/hero/slide-06.webp", 2);

        ProductOption sizeOpt = saveOption(product, "Size", 2);
        saveValue(sizeOpt, "M", null, 1);
        saveValue(sizeOpt, "L", null, 2);

        saveSku(product, "ILLIT-HD-CRM-M", 6800, 15, orderedMap("Color", "Cream", "Size", "M"), "/sites/weverse/hero/slide-05.webp");
        saveSku(product, "ILLIT-HD-CRM-L", 6800, 12, orderedMap("Color", "Cream", "Size", "L"), "/sites/weverse/hero/slide-05.webp");
        saveSku(product, "ILLIT-HD-CHR-M", 7000, 10, orderedMap("Color", "Charcoal", "Size", "M"), "/sites/weverse/hero/slide-06.webp");
        saveSku(product, "ILLIT-HD-CHR-L", 7000, 8, orderedMap("Color", "Charcoal", "Size", "L"), "/sites/weverse/hero/slide-06.webp");
    }

    private void seedIllitMembershipBinder(OfficialFandom illit, Category accessories) {
        String slug = "gllit-membership-photocard-binder";
        if (productRepository.existsBySlugIgnoreCase(slug)) {
            return;
        }
        Product product = productRepository.save(Product.builder()
                .fandom(illit)
                .categories(Set.of(accessories))
                .name("GLLIT Membership Exclusive Photocard Binder")
                .slug(slug)
                .description("Exclusive collector binder for ILLIT community members with 20 archival-safe 4-pocket sleeves and holographic cover.")
                .basePrice(2500)
                .thumbnailUrl("/sites/weverse/hero/slide-04.webp")
                .galleryUrls(List.of("/sites/weverse/hero/slide-04.webp"))
                .saleType(SaleType.MEMBERSHIP_ONLY.name())
                .badges(List.of("MEMBERSHIP ONLY"))
                .maxPerOrder(1)
                .isPublished(true)
                .soldCount(540)
                .build());

        ProductOption colorOpt = saveOption(product, "Color", 1);
        saveValue(colorOpt, "Pearl Pink", "/sites/weverse/hero/slide-04.webp", 1);

        saveSku(product, "ILLIT-MB-BINDER-01", 2500, 25, Map.of("Color", "Pearl Pink"), "/sites/weverse/hero/slide-04.webp");
    }

    private void seedLsfAlbum(OfficialFandom lsf, Category albums) {
        String slug = "le-sserafim-crazy-compact-ver";
        if (productRepository.existsBySlugIgnoreCase(slug)) {
            return;
        }
        Product product = productRepository.save(Product.builder()
                .fandom(lsf)
                .categories(Set.of(albums))
                .name("LE SSERAFIM 4th Mini Album 'CRAZY' (Compact Ver.)")
                .slug(slug)
                .description("Pre-order compact edition featuring member-specific booklet, lyric sheet, and exclusive photocard.")
                .basePrice(1790)
                .thumbnailUrl("/sites/weverse/dm/lesserafim.webp")
                .galleryUrls(List.of("/sites/weverse/dm/lesserafim.webp"))
                .saleType(SaleType.PRE_ORDER.name())
                .badges(List.of("PRE-ORDER"))
                .maxPerOrder(5)
                .preorderReleaseAt(LocalDateTime.now().plusDays(14))
                .isPublished(true)
                .soldCount(760)
                .build());

        ProductOption memberOpt = saveOption(product, "Member", 1);
        saveValue(memberOpt, "CHAEWON", null, 1);
        saveValue(memberOpt, "SAKURA", null, 2);
        saveValue(memberOpt, "YUNJIN", null, 3);

        saveSku(product, "LSF-CRZ-CW", 1790, 30, Map.of("Member", "CHAEWON"), "/sites/weverse/dm/lesserafim.webp");
        saveSku(product, "LSF-CRZ-SK", 1790, 30, Map.of("Member", "SAKURA"), "/sites/weverse/dm/lesserafim.webp");
        saveSku(product, "LSF-CRZ-YJ", 1790, 25, Map.of("Member", "YUNJIN"), "/sites/weverse/dm/lesserafim.webp");
    }

    private void seedSvtCaratBong(OfficialFandom svt, Category lightSticks) {
        String slug = "seventeen-official-light-stick-ver-3";
        if (productRepository.existsBySlugIgnoreCase(slug)) {
            return;
        }
        Product product = productRepository.save(Product.builder()
                .fandom(svt)
                .categories(Set.of(lightSticks))
                .name("SEVENTEEN Official Light Stick Ver.3 (CARAT BONG)")
                .slug(slug)
                .description("10th Anniversary Special Edition CARAT BONG with diamond dome diffuser and custom strap.")
                .basePrice(5200)
                .thumbnailUrl("/sites/weverse/artists/seventeen-logo.webp")
                .galleryUrls(List.of("/sites/weverse/artists/seventeen-logo.webp"))
                .saleType(SaleType.STANDARD.name())
                .badges(List.of("CARAT FAVORITE"))
                .maxPerOrder(2)
                .isPublished(true)
                .soldCount(2150)
                .build());

        saveSku(product, "SVT-CB-V3", 5200, 40, Map.of("Edition", "Ver.3"), "/sites/weverse/artists/seventeen-logo.webp");
    }

    private void seedBtsAnthology(OfficialFandom bts, Category albums) {
        String slug = "bts-proof-collectors-edition";
        if (productRepository.existsBySlugIgnoreCase(slug)) {
            return;
        }
        Product product = productRepository.save(Product.builder()
                .fandom(bts)
                .categories(Set.of(albums))
                .name("BTS Anthology Album 'Proof' (Collector's Edition)")
                .slug(slug)
                .description("Collector's Edition box set with 3 CDs, 564-page photobook, premium poster, and 7-member photocard set.")
                .basePrice(12500)
                .thumbnailUrl("/sites/weverse/hero/slide-12.webp")
                .galleryUrls(List.of("/sites/weverse/hero/slide-12.webp"))
                .saleType(SaleType.LIMITED.name())
                .badges(List.of("LIMITED", "COLLECTOR"))
                .maxPerOrder(1)
                .isPublished(true)
                .soldCount(980)
                .build());

        saveSku(product, "BTS-PROOF-CE", 12500, 12, Map.of("Edition", "Collector's"), "/sites/weverse/hero/slide-12.webp");
    }

    private void seedEnhypenSeasonsGreetings(OfficialFandom enhypen, Category seasonsGreetings) {
        String slug = "enhypen-2026-seasons-greetings";
        if (productRepository.existsBySlugIgnoreCase(slug)) {
            return;
        }
        Product product = productRepository.save(Product.builder()
                .fandom(enhypen)
                .categories(Set.of(seasonsGreetings))
                .name("ENHYPEN 2026 Season's Greetings")
                .slug(slug)
                .description("Includes desk calendar, 180-page diary, photocard set, folded poster, and digital code.")
                .basePrice(4400)
                .thumbnailUrl("/sites/weverse/hero/slide-14.webp")
                .galleryUrls(List.of("/sites/weverse/hero/slide-14.webp"))
                .saleType(SaleType.PRE_ORDER.name())
                .badges(List.of("PRE-ORDER", "2026 SG"))
                .maxPerOrder(3)
                .preorderReleaseAt(LocalDateTime.now().plusDays(21))
                .isPublished(true)
                .soldCount(630)
                .build());

        saveSku(product, "EN-SG-2026", 4400, 50, Map.of("Set", "Full Package"), "/sites/weverse/hero/slide-14.webp");
    }

    private void seedVouchers(OfficialFandom illit) {
        LocalDateTime now = LocalDateTime.now();
        ensureVoucher(
                "WEVERSE10",
                "10% OFF any order from $20.00 (up to $15.00 discount)",
                null,
                DiscountType.PERCENT,
                10,
                1500,
                2000,
                1000,
                3,
                now.minusDays(7),
                now.plusDays(90)
        );
        ensureVoucher(
                "ILLITWINTER",
                "$5.00 OFF ILLIT official merch orders from $30.00",
                illit,
                DiscountType.FIXED,
                500,
                null,
                3000,
                500,
                2,
                now.minusDays(7),
                now.plusDays(60)
        );
        ensureVoucher(
                "FREESHIP",
                "$5.00 shipping discount on orders from $15.00",
                null,
                DiscountType.FIXED,
                500,
                null,
                1500,
                1000,
                5,
                now.minusDays(7),
                now.plusDays(90)
        );
    }

    private void ensureVoucher(
            String code,
            String description,
            OfficialFandom fandom,
            DiscountType discountType,
            int discountValue,
            Integer maxDiscountAmount,
            int minOrderValue,
            int totalLimit,
            int userLimit,
            LocalDateTime startAt,
            LocalDateTime endAt
    ) {
        if (voucherRepository.existsByCodeIgnoreCase(code)) {
            return;
        }
        voucherRepository.save(Voucher.builder()
                .code(code)
                .description(description)
                .fandom(fandom)
                .discountType(discountType.name())
                .discountValue(discountValue)
                .maxDiscountAmount(maxDiscountAmount)
                .minOrderValue(minOrderValue)
                .totalUsageLimit(totalLimit)
                .userUsageLimit(userLimit)
                .usedCount(0)
                .startAt(startAt)
                .endAt(endAt)
                .isActive(true)
                .build());
    }

    private void seedDevWallets() {
        userRepository.findByEmailIgnoreCase("fan@weverse.local")
                .ifPresent(u -> walletService.creditDevSeedBalance(
                        u.getId(), 350, "DEV-SEED-WALLET-FAN1", "Dev starter balance (+350 J)"
                ));
        userRepository.findByEmailIgnoreCase("fan2@weverse.local")
                .ifPresent(u -> walletService.creditDevSeedBalance(
                        u.getId(), 200, "DEV-SEED-WALLET-FAN2", "Dev starter balance (+200 J)"
                ));
        userRepository.findByEmailIgnoreCase("admin@weverse.local")
                .ifPresent(u -> walletService.creditDevSeedBalance(
                        u.getId(), 500, "DEV-SEED-WALLET-ADMIN1", "Dev admin test balance (+500 J)"
                ));
    }

    private ProductOption saveOption(Product product, String name, int position) {
        return optionRepository.save(ProductOption.builder()
                .product(product)
                .name(name)
                .position(position)
                .build());
    }

    private void saveValue(ProductOption option, String value, String image, int displayOrder) {
        valueRepository.save(ProductValue.builder()
                .option(option)
                .value(value)
                .image(image)
                .displayOrder(displayOrder)
                .build());
    }

    private void saveSku(
            Product product,
            String code,
            int price,
            int stock,
            Map<String, String> attributes,
            String imageUrl
    ) {
        skuRepository.save(ProductSku.builder()
                .product(product)
                .code(code)
                .price(price)
                .stock(stock)
                .attributeCombination(new LinkedHashMap<>(attributes))
                .imageUrl(imageUrl)
                .isActive(true)
                .build());
    }

    private Map<String, String> orderedMap(String k1, String v1, String k2, String v2) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put(k1, v1);
        map.put(k2, v2);
        return map;
    }
}
