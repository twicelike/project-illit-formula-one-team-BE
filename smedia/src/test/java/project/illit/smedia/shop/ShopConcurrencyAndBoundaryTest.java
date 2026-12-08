package project.illit.smedia.shop;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.shop.config.ShopProperties;
import project.illit.smedia.shop.dto.AddCartItemRequest;
import project.illit.smedia.shop.dto.CreateOrderRequest;
import project.illit.smedia.shop.entity.OrderItem;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.entity.SaleType;
import project.illit.smedia.shop.entity.ShopOrder;
import project.illit.smedia.shop.repository.CartItemRepository;
import project.illit.smedia.shop.repository.OrderItemRepository;
import project.illit.smedia.shop.repository.ProductRepository;
import project.illit.smedia.shop.repository.ProductReviewRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.shop.repository.ShopOrderRepository;
import project.illit.smedia.shop.repository.VoucherRepository;
import project.illit.smedia.shop.repository.VoucherUsageRepository;
import project.illit.smedia.shop.service.OrderService;
import project.illit.smedia.shop.service.VoucherService;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;
import project.illit.smedia.wallet.service.WalletService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShopConcurrencyAndBoundaryTest {

    @Mock
    private ShopOrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private CartItemRepository cartItemRepository;
    @Mock
    private ProductSkuRepository skuRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductReviewRepository reviewRepository;
    @Mock
    private VoucherRepository voucherRepository;
    @Mock
    private VoucherUsageRepository voucherUsageRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private FandomMemberRepository fandomMemberRepository;
    @Mock
    private WalletService walletService;

    @Test
    void tenConcurrentCheckoutsOnStockOfThreeYieldExactlyThreeSuccessesAndZeroRemainingStock() throws Exception {
        ShopProperties props = new ShopProperties();
        VoucherService voucherService = new VoucherService(
                voucherRepository, voucherUsageRepository, cartItemRepository, skuRepository, walletService, props
        );
        OrderService orderService = new OrderService(
                orderRepository,
                orderItemRepository,
                cartItemRepository,
                skuRepository,
                productRepository,
                reviewRepository,
                voucherRepository,
                voucherUsageRepository,
                userRepository,
                fandomMemberRepository,
                voucherService,
                walletService,
                props
        );

        User fan = User.builder().id(2).name("Concurrent Fan").isActive(true).build();
        Product product = Product.builder()
                .id(10)
                .name("Limited Light Stick")
                .slug("limited-light-stick")
                .basePrice(5000)
                .saleType(SaleType.LIMITED.name())
                .maxPerOrder(2)
                .isPublished(true)
                .build();
        ProductSku sku = ProductSku.builder()
                .id(101)
                .product(product)
                .code("LIMITED-01")
                .price(5000)
                .stock(3)
                .attributeCombination(Map.of("Edition", "Limited"))
                .isActive(true)
                .build();

        // Simulate Postgres atomic UPDATE product_sku SET stock = stock - :qty WHERE stock >= :qty
        AtomicInteger remainingStock = new AtomicInteger(3);
        AtomicLong orderIdSeq = new AtomicLong(1L);
        AtomicLong orderItemIdSeq = new AtomicLong(1L);

        when(orderRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(userRepository.findById(2)).thenReturn(Optional.of(fan));
        when(skuRepository.findWithProductById(101)).thenReturn(Optional.of(sku));
        when(skuRepository.decrementStockAtomic(eq(101), eq(1), any(LocalDateTime.class))).thenAnswer(inv -> {
            while (true) {
                int current = remainingStock.get();
                if (current < 1) {
                    return 0;
                }
                if (remainingStock.compareAndSet(current, current - 1)) {
                    return 1;
                }
            }
        });
        when(orderRepository.save(any(ShopOrder.class))).thenAnswer(inv -> {
            ShopOrder o = inv.getArgument(0);
            if (o.getId() == null) {
                o.setId(orderIdSeq.getAndIncrement());
            }
            return o;
        });
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> {
            OrderItem oi = inv.getArgument(0);
            oi.setId(orderItemIdSeq.getAndIncrement());
            return oi;
        });

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);

        for (int i = 0; i < threads; i++) {
            final String idemKey = "concurrent-idem-" + i;
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    CreateOrderRequest req = new CreateOrderRequest(
                            idemKey,
                            "COD",
                            null,
                            "Fan",
                            "0901234567",
                            "Seoul",
                            null,
                            List.of(new AddCartItemRequest(101, 1))
                    );
                    orderService.createOrder(2, req, null);
                    successCount.incrementAndGet();
                } catch (ConflictException ex) {
                    conflictCount.incrementAndGet();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        pool.shutdownNow();

        assertThat(successCount.get()).isEqualTo(3);
        assertThat(conflictCount.get()).isEqualTo(7);
        assertThat(remainingStock.get()).isZero();
    }

    @Test
    void shopAndWalletPackagesRespectStrictModuleBoundaries() throws IOException {
        Path mainJavaRoot = Path.of("src", "main", "java", "project", "illit", "smedia");
        Pattern forbiddenSocialImports = Pattern.compile(
                "^import\\s+project\\.illit\\.smedia\\.(post|dm|livestream|interaction|fanletter|event)\\."
        );
        Pattern forbiddenWalletToShop = Pattern.compile(
                "^import\\s+project\\.illit\\.smedia\\.shop\\."
        );

        List<String> violations = new ArrayList<>();

        for (String pkg : List.of("shop", "wallet")) {
            Path pkgRoot = mainJavaRoot.resolve(pkg);
            assertThat(Files.exists(pkgRoot)).isTrue();
            try (Stream<Path> files = Files.walk(pkgRoot)) {
                List<Path> javaFiles = files.filter(p -> p.toString().endsWith(".java")).toList();
                for (Path file : javaFiles) {
                    for (String line : Files.readAllLines(file)) {
                        String trimmed = line.trim();
                        if (forbiddenSocialImports.matcher(trimmed).find()) {
                            violations.add(file + " -> " + trimmed);
                        }
                        if ("wallet".equals(pkg) && forbiddenWalletToShop.matcher(trimmed).find()) {
                            violations.add(file + " -> " + trimmed);
                        }
                    }
                }
            }
        }

        assertThat(violations)
                .as("Module boundary violations detected in shop/wallet packages")
                .isEmpty();
    }
}
