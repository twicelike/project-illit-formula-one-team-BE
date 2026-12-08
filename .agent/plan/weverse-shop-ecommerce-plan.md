# Kế hoạch Kiến trúc & Triển khai Full-Stack: Weverse Shop & Ví Jelly

> Tài liệu này thiết kế lộ trình nâng cấp toàn diện mảng **Thương mại điện tử (`Weverse Shop`)** và **Ví điện tử nội bộ (`Jelly Wallet`)** từ trạng thái mock/tĩnh hiện tại thành hệ thống full-stack hoàn chỉnh trên **PostgreSQL (15 bảng commerce) + Spring Boot 4.0.6 + Next.js 16 + AI Agentic RAG**, sẵn sàng tách thành `shop-service` độc lập khi mở rộng và tuân thủ nghiêm ngặt [project-architecture-rule.md](file:///d:/code/CS445/.agent/rules/project-architecture-rule.md) cùng [owner-rule.md](file:///d:/code/CS445/.agent/rules/owner-rule.md).

---

## 1. Tổng quan & Mục tiêu

Hiện tại trong workspace `CS445`, nền tảng DB đã có sẵn 15 bảng thương mại điện tử tại [01-sync-supabase-commerce-tables.sql](file:///d:/code/CS445/project-illit-formula-one-team-BE/docker/postgres/migrations/01-sync-supabase-commerce-tables.sql), nhưng tầng Backend (`smedia`) chưa có bất kỳ controller/entity nào cho Shop & Wallet, tầng Frontend ([ShopPageClient.tsx](file:///d:/code/CS445/project-illit-formula-one-team-FE/src/components/sites/weverse/ShopPageClient.tsx), [JellyPageClient.tsx](file:///d:/code/CS445/project-illit-formula-one-team-FE/src/components/sites/weverse/JellyPageClient.tsx), [CommunityPageClient.tsx](file:///d:/code/CS445/project-illit-formula-one-team-FE/src/components/sites/weverse/CommunityPageClient.tsx)) đang dùng mảng tĩnh `LOCAL_SHOP_ITEMS`, `JELLY_PACKS` và `localStorage` trong [WeverseAppProvider.tsx](file:///d:/code/CS445/project-illit-formula-one-team-FE/src/components/sites/weverse/WeverseAppProvider.tsx).

**Mục tiêu cốt lõi:**
1. **Biến 15 bảng commerce thành luồng E-Commerce thật 100%:** Quản lý danh mục, sản phẩm nhiều biến thể (`Option → Value → SKU`), giỏ hàng đồng bộ server (có gộp giỏ khách vãng lai khi đăng nhập), voucher giảm giá, đặt hàng chống oversell tồn kho, thanh toán qua Ví Jelly / Sandbox Card / COD, theo dõi vận đơn và đánh giá sau khi nhận hàng (`Verified Purchase`).
2. **Chuẩn hóa Ví Jelly (`wallet` & `transaction`):** Loại bỏ số dư giả `350 J`; quản lý nạp xu theo gói, lịch sử biến động số dư (ledger) có `balance_after` và chống nạp trùng giao dịch (`idempotency`).
3. **Giữ ranh giới module sạch (`Microservice-ready`):** Hai package mới `wallet` và `shop` không import chéo repository của `post`, `dm`, `livestream`, `interaction`, `fanletter`, `event`.
4. **Hoàn thiện Admin Console & AI Trợ lý mua sắm:** Tách riêng `AdminShopTab.tsx` để quản lý sản phẩm/SKU/đơn hàng/voucher/review, đồng thời mở rộng RAG cho phép hỏi đáp sản phẩm công khai và tra cứu đơn hàng cá nhân an toàn.

---

## 2. Hiện trạng & Phân tích Lỗ hổng (Gap Analysis)

| Tầng hệ thống | Hiện trạng thực tế trong codebase | Lỗ hổng & Mục tiêu cần đạt |
|---|---|---|
| **Database (`smedia-postgres`)** | Đã có 15 bảng cơ bản: `category`, `product`, `product_category`, `product_option`, `product_value`, `product_sku`, `cart`, `cart_item`, `"order"`, `order_item`, `product_review`, `transaction`, `voucher`, `voucher_usage`, `wallet`. | Thiếu liên kết `fandom_id`, `slug`, ảnh gallery/thumbnail trên `product`; thiếu snapshot tên/biến thể trên `order_item`; thiếu `idempotency_key`, mã đơn `order_code`, `payment_method/status` trên `"order"`; thiếu ràng buộc `CHECK (stock >= 0)`, `CHECK (balance >= 0)`, `UNIQUE (cart_id, sku_id)`, `UNIQUE (order_item_id)` và `balance_after` ledger. |
| **Backend (`smedia`)** | Có sẵn `User`, `OfficialFandom`, `MediaStorageService`, `NotificationService`, `AuditService`, `@RateLimit`, `JwtService`. **0 endpoint** cho `shop` và `wallet`. | Xây dựng 2 feature package độc lập `wallet` và `shop` với đầy đủ DTO validation (`@Valid`), `@RateLimit`, atomic stock/balance, scheduler hủy đơn quá hạn, `AuditLog` cho Admin và `ShopDataSeeder` (chỉ chạy ở `dev`). |
| **Frontend (`Next.js 16`)** | UI `/shop`, `/jelly`, tab `Shop` & `Merch Row` trong `/[artist]` đang đọc `LOCAL_SHOP_ITEMS`, `JELLY_PACKS`, `bundle.merch`; giỏ hàng chỉ nằm trong `localStorage`; `handleCheckout` chỉ hiện toast demo. | Nối REST thật qua `src/lib/shopApi.ts`, đồng bộ `WeverseAppProvider`, bổ sung trang chi tiết `/shop/[slug]`, trang `/shop/checkout`, `/shop/orders/[id]`, tab `Orders` trong `/profile`, lịch sử giao dịch trên `/jelly` và `AdminShopTab.tsx` trong `/admin`. |
| **AI Service (`FastAPI RAG`)** | [catalog_loader.py](file:///d:/code/CS445/project-illit-formula-one-team-AI/app/loaders/catalog_loader.py) & [tools.py](file:///d:/code/CS445/project-illit-formula-one-team-AI/app/tools.py) mới hỗ trợ Company, Fandom, Artist, Event, Livestream, Post. | Thêm `ShopProductLoader` (chỉ index sản phẩm công khai `is_published = TRUE AND deleted_at IS NULL`) và 3 tool parameterized chỉ đọc (`search_shop_products`, `get_active_vouchers`, `get_my_orders_summary`). |

### 5 Quyết định Kiến trúc Cốt lõi

#### 2.1. Chuẩn hóa Đơn vị Tiền tệ (`INTEGER`, tuyệt đối không dùng `FLOAT`)
- **Giá sản phẩm & Đơn hàng (`product.base_price`, `product_sku.price`, `"order".*`):** Lưu bằng **USD cents** (`INTEGER`, ví dụ `2790` = `\$27.90`). Lý do: khớp 100% với giao diện `\$priceUsd` hiện tại ở [ShopPageClient.tsx](file:///d:/code/CS445/project-illit-formula-one-team-FE/src/components/sites/weverse/ShopPageClient.tsx) và bảng `01-sync-supabase-commerce-tables.sql` đang khai báo kiểu `INTEGER`, tránh hoàn toàn lỗi làm tròn số thực dấu phẩy động.
- **Ví điện tử (`wallet.balance`):** Lưu theo đơn vị **Jelly (`J`, `INTEGER`)**, với tỷ giá quy đổi cấu hình ngoài trong YAML (`app.shop.jelly-rate-cents: 25`, tức `1 J = 25 cents = \$0.25`; ví dụ đơn `\$10.00 = 1000 cents = 40 J`, làm tròn lên `Math.ceil(totalCents / jellyRateCents)` khi thanh toán bằng Jelly).
- *Ghi chú mở rộng VNĐ:* Nếu sau này tích hợp VNPay / VietQR, có thể đổi cấu hình hiển thị sang `VND` (`INTEGER`, `1 VND = 1`) trên cùng kiến trúc mà không cần đổi kiểu dữ liệu cột.

#### 2.2. Chống Oversell Tồn kho Tuyệt đối (Atomic Conditional Update)
- Không bao giờ đọc `sku.getStock()` trong Java rồi `setStock(stock - qty)` theo kiểu non-atomic.
- Khi checkout, hệ thống sắp xếp danh sách `sku_id` theo thứ tự tăng dần (`ORDER BY sku_id ASC`) để loại bỏ deadlock, sau đó thực thi câu lệnh SQL nguyên tử:
  ```sql
  UPDATE product_sku
  SET stock = stock - :qty, updated_at = NOW()
  WHERE id = :skuId AND is_active = TRUE AND stock >= :qty
  ```
- Nếu số dòng cập nhật (`affectedRows`) bằng `0` → rollback toàn bộ transaction và trả lỗi `409 Conflict` nêu rõ SKU đã hết hàng hoặc không đủ số lượng.
- Khi đơn bị hủy (user hủy trước bước `PACKING`, admin hủy, hoặc quá hạn `PENDING_PAYMENT` 15 phút), hệ thống chạy lệnh cộng hoàn kho nguyên tử tương ứng (`stock = stock + :qty`).

#### 2.3. An toàn Ví Jelly & Idempotency
- Khi trừ hoặc cộng tiền vào `wallet`, dùng khóa bi quan `SELECT ... FOR UPDATE` (`LockModeType.PESSIMISTIC_WRITE`) kết hợp ràng buộc DB `CHECK (balance >= 0)`.
- Tạo đơn hàng bắt buộc nhận header hoặc trường **`idempotency_key`** (`UUID` sinh ở client cho mỗi phiên bấm Checkout, lưu `UNIQUE` trên `"order"`): nếu user bấm đúp nút Đặt hàng hoặc mạng chập chờn retry, BE trả về đúng đơn hàng đã tạo trước đó thay vì tạo 2 đơn và trừ 2 lần tồn kho/ví.
- Bảng `transaction` lưu `balance_after` (số dư sau giao dịch) và `UNIQUE (gateway_name, external_transaction_id) WHERE external_transaction_id IS NOT NULL` để chống cộng tiền nạp trùng lặp (double top-up).

#### 2.4. Ma trận Biến thể (`Option → Value → SKU`) & Snapshot Đơn hàng
- Một sản phẩm K-pop thường có nhiều biến thể (ví dụ Album có `Version: Pink / Blue / Weverse Ver.`, Hoodie có `Size: M / L / XL` + `Color: Black / Cream`).
- Luồng dữ liệu: `product` → nhiều `product_option` → mỗi option có nhiều `product_value` (có thể gắn ảnh swatch riêng) → tổ hợp thành các `product_sku` với `code` duy nhất, `price` riêng, `stock` riêng và `attribute_combination` (`JSONB`, ví dụ `{"Version": "Pink", "Member": "Minju"}`).
- Khi đặt hàng thành công, `order_item` **bắt buộc snapshot** `product_id`, `product_name`, `sku_code`, `sku_attributes_snapshot`, `thumbnail_url` và `unit_price`. Nhờ vậy, nếu Admin sửa giá hoặc đổi tên sản phẩm sau này, lịch sử hóa đơn cũ của Fan vẫn chính xác tuyệt đối.

#### 2.5. Ranh giới Module Sạch (`Microservice-ready`)

```mermaid
flowchart LR
    FE["Next.js FE (:3000)"] --> ShopCtrl["shop.controller"]
    FE --> WalletCtrl["wallet.controller"]
    FE --> AdminShopCtrl["shop.controller (Admin)"]

    ShopCtrl --> ShopSvc["shop.service"]
    AdminShopCtrl --> ShopSvc
    WalletCtrl --> WalletSvc["wallet.service"]

    ShopSvc -->|Interface nội bộ| WalletSvc
    ShopSvc --> Common["common (Security / RateLimit / Exception)"]
    WalletSvc --> Common

    ShopSvc -->|Read-only FK| UserFandom["User & OfficialFandom"]
    ShopSvc -->|Upload ảnh SP/Review| Storage["MediaStorageService"]
    ShopSvc -->|Bắn thông báo đơn hàng| Notif["NotificationService"]
    AdminShopCtrl -->|Ghi nhật ký thao tác| Audit["AuditService"]

    subgraph Prohibited ["Cấm import chéo repository"]
        direction TB
        Social["post / interaction / fanletter / dm / livestream / event"]
    end

    ShopSvc -. "KHÔNG import" .- Social
    WalletSvc -. "KHÔNG import" .- Social
```

---

## 3. Thiết kế Database & Migration Bổ sung

### 3.1. Phân cụm 15 Bảng Thương mại Hiện có
1. **Cụm Catalog & SKU (6 bảng):** `category`, `product`, `product_category`, `product_option`, `product_value`, `product_sku`.
2. **Cụm Giỏ hàng (2 bảng):** `cart`, `cart_item`.
3. **Cụm Đơn hàng & Vận chuyển (2 bảng):** `"order"`, `order_item`.
4. **Cụm Khuyến mãi & Đánh giá (3 bảng):** `voucher`, `voucher_usage`, `product_review`.
5. **Cụm Ví & Giao dịch (2 bảng):** `wallet`, `transaction`.

### 3.2. File Migration Idempotent (`02-enhance-weverse-shop-schema.sql`)
> [!IMPORTANT]
> Đặt file tại `project-illit-formula-one-team-BE/docker/postgres/migrations/02-enhance-weverse-shop-schema.sql` (viết hoàn toàn idempotent bằng `IF NOT EXISTS` / `DO $$ ... END $$`). **Không** đặt vào `docker/postgres/init/` vì `initdb` chạy trước khi Hibernate tạo bảng `"user"` và `official_fandom`. Luôn bọc dấu ngoặc kép cho `"user"` và `"order"`.

| Bảng | Cột / Ràng buộc / Index bổ sung | Mục đích nghiệp vụ |
|---|---|---|
| `product` | `fandom_id INTEGER REFERENCES public.official_fandom(id) ON DELETE SET NULL`, `slug VARCHAR(255) UNIQUE`, `thumbnail_url VARCHAR(500)`, `gallery_urls JSONB DEFAULT '[]'::jsonb`, `sale_type VARCHAR(30) DEFAULT 'STANDARD'`, `badges JSONB DEFAULT '[]'::jsonb`, `max_per_order INTEGER DEFAULT 10`, `preorder_release_at TIMESTAMP`, `avg_rating NUMERIC(3,2) DEFAULT 0.00`, `review_count INTEGER DEFAULT 0`, `sold_count INTEGER DEFAULT 0`, `updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP`, `deleted_at TIMESTAMP` | Gắn merch với cộng đồng nghệ sĩ (`/[artist]`), SEO slug `/shop/[slug]`, phân loại `STANDARD \| PRE_ORDER \| LIMITED \| MEMBERSHIP_ONLY`, chống gom hàng (`max_per_order`), soft-delete an toàn và tổng hợp rating/lượt bán. |
| `product_sku` | `image_url VARCHAR(500)`, `is_active BOOLEAN DEFAULT TRUE`, `version INTEGER DEFAULT 0`, `updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP`, `CHECK (stock >= 0)`, `CHECK (price >= 0)` | Cho phép ẩn riêng từng biến thể ngừng bán, hỗ trợ ảnh riêng từng SKU và bảo vệ tồn kho âm ở mức DB. |
| `cart_item` | `updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP`, `UNIQUE (cart_id, sku_id)`, `CHECK (quantity > 0)` | Tránh trùng dòng cùng 1 SKU trong giỏ hàng; hỗ trợ upsert tăng số lượng sạch sẽ. |
| `"order"` | `order_code VARCHAR(50) UNIQUE`, `idempotency_key VARCHAR(100) UNIQUE`, `payment_method VARCHAR(30) DEFAULT 'WALLET_JELLY'`, `payment_status VARCHAR(30) DEFAULT 'UNPAID'`, `recipient_name VARCHAR(120)`, `recipient_phone VARCHAR(30)`, `note TEXT`, `cancel_reason TEXT`, `expires_at TIMESTAMP`, `paid_at TIMESTAMP`, `shipped_at TIMESTAMP`, `delivered_at TIMESTAMP`, `cancelled_at TIMESTAMP`, `updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP` | Mã đơn thân thiện (`WEV-SH-20261207-XXXX`), chống submit trùng, tách bạch phương thức thanh toán & trạng thái trả tiền, lưu thông tin người nhận và mốc thời gian vận chuyển. |
| `order_item` | `product_id INTEGER REFERENCES public.product(id)`, `product_name VARCHAR(255)`, `sku_code VARCHAR(100)`, `sku_attributes_snapshot JSONB`, `thumbnail_url VARCHAR(500)` | Snapshot toàn bộ thông tin sản phẩm tại thời điểm mua; truy vấn nhanh `product_id` khi thống kê hoặc kiểm tra điều kiện review. |
| `product_review` | `images JSONB DEFAULT '[]'::jsonb`, `is_hidden BOOLEAN DEFAULT FALSE`, `updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP`, `UNIQUE (order_item_id)`, `CHECK (rating BETWEEN 1 AND 5)` | Đảm bảo mỗi dòng hàng đã giao chỉ được review tối đa 1 lần, cho phép đính kèm ảnh thật và hỗ trợ Admin ẩn review vi phạm. |
| `voucher` | `description TEXT`, `fandom_id INTEGER REFERENCES public.official_fandom(id) ON DELETE SET NULL`, `created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP`, `CHECK (discount_value > 0)`, `CHECK (min_order_value >= 0)` | Cho phép mã giảm giá toàn sàn (`fandom_id IS NULL`) hoặc mã riêng cho merch của 1 cộng đồng nghệ sĩ cụ thể. |
| `wallet` | `version INTEGER DEFAULT 0`, `updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP`, `CHECK (balance >= 0)` | Bảo vệ số dư ví không bao giờ âm ở tầng DB và hỗ trợ optimistic/pessimistic locking. |
| `transaction` | `reference_type VARCHAR(50)`, `reference_id BIGINT`, `balance_after INTEGER`, partial `UNIQUE (gateway_name, external_transaction_id) WHERE external_transaction_id IS NOT NULL` | Biến `transaction` thành sổ cái tài chính truy vết đầy đủ (`ORDER`, `WALLET_TOPUP`, `ORDER_REFUND`, `FAN_LETTER`, `DM_SUBSCRIPTION`) và chống cộng tiền trùng. |

**Index hiệu năng bổ sung:**
- `idx_product_fandom_pub_created ON public.product (fandom_id, is_published, created_at DESC) WHERE deleted_at IS NULL`
- `idx_order_status_expires ON public."order" (status, expires_at) WHERE status = 'PENDING_PAYMENT'`
- `idx_review_product_visible ON public.product_review (product_id, is_hidden, created_at DESC)`
- `idx_voucher_active_window ON public.voucher (is_active, start_at, end_at)`

### 3.3. Sơ đồ Quan hệ Thực thể (ER Diagram)

```mermaid
erDiagram
    USER ||--o| WALLET : "owns"
    USER ||--o{ TRANSACTION : "records"
    USER ||--o| CART : "owns"
    USER ||--o{ ORDER : "places"
    USER ||--o{ PRODUCT_REVIEW : "writes"
    USER ||--o{ VOUCHER_USAGE : "redeems"

    OFFICIAL_FANDOM ||--o{ PRODUCT : "scopes"
    OFFICIAL_FANDOM ||--o{ VOUCHER : "scopes"

    CATEGORY ||--o{ PRODUCT_CATEGORY : "groups"
    PRODUCT ||--o{ PRODUCT_CATEGORY : "belongs_to"
    PRODUCT ||--o{ PRODUCT_OPTION : "defines"
    PRODUCT_OPTION ||--o{ PRODUCT_VALUE : "has_values"
    PRODUCT ||--o{ PRODUCT_SKU : "variants"

    CART ||--o{ CART_ITEM : "contains"
    PRODUCT_SKU ||--o{ CART_ITEM : "selected_in"

    ORDER ||--o{ ORDER_ITEM : "contains"
    PRODUCT_SKU ||--o{ ORDER_ITEM : "purchased_as"
    ORDER_ITEM ||--o| PRODUCT_REVIEW : "verified_by"
    PRODUCT ||--o{ PRODUCT_REVIEW : "receives"

    VOUCHER ||--o{ VOUCHER_USAGE : "tracked_in"
    ORDER ||--o{ VOUCHER_USAGE : "applies"
```

---

## 4. Vòng đời Đơn hàng (State Machine) & Quy tắc Nghiệp vụ

### 4.1. State Machine Trạng thái Đơn hàng (`"order".status`)

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT : "Tao don (Wallet/Card chua tra)"
    [*] --> CONFIRMED : "Tao don COD"
    PENDING_PAYMENT --> PAID : "Thanh toan thanh cong"
    PENDING_PAYMENT --> CANCELLED : "User huy / Qua han 15 phut"
    PAID --> PACKING : "Admin xac nhan dong goi"
    PAID --> CANCELLED : "User huy truoc PACKING / Admin huy"
    CONFIRMED --> PACKING : "Admin xac nhan dong goi"
    CONFIRMED --> CANCELLED : "User huy truoc PACKING / Admin huy"
    PACKING --> SHIPPING : "Nhap ma van don tracking_number"
    SHIPPING --> DELIVERED : "Giao hang thanh cong"
    DELIVERED --> COMPLETED : "User xac nhan / Auto sau 7 ngay"
    CANCELLED --> REFUNDED : "Neu da thanh toan (hoan Jelly/Card)"
```

### 4.2. Chi tiết 5 Quy tắc Nghiệp vụ Bắt buộc
1. **Giỏ hàng & Gộp giỏ Khách vãng lai (`Cart Merge`):**
   - Trước khi đăng nhập, FE lưu tạm giỏ hàng theo `{ skuId, quantity }` (hoặc `productId`) trong `localStorage`.
   - Ngay khi user đăng nhập thành công, FE gọi `POST /api/v1/shop/cart/merge` → BE kiểm tra `sku.isActive`, tự động giới hạn theo `Math.min(requestedQty, sku.stock, product.maxPerOrder)` và trả về giỏ hàng hợp nhất mới nhất từ DB.
   - Mọi thao tác thêm/sửa số lượng đều kiểm tra sản phẩm phải `isPublished = true`, `deletedAt IS NULL`, không vượt `stock` hiện có và không vượt `maxPerOrder`.
2. **Chống gom hàng & Sản phẩm `MEMBERSHIP_ONLY`:**
   - Nếu `product.saleType == 'MEMBERSHIP_ONLY'`, BE kiểm tra bảng `fandom_member` xem user đã tham gia cộng đồng `product.fandomId` hay chưa (`403 Forbidden` kèm thông báo mời Join cộng đồng nếu chưa tham gia).
   - Tổng số lượng của các SKU thuộc cùng một `product` trong 1 đơn không được vượt quá `product.maxPerOrder`.
3. **Engine Áp dụng Voucher & Tính Phí Ship:**
   - Hỗ trợ 2 loại `discount_type`: `PERCENT` (giảm theo % tổng tiền hàng, khống chế trần bởi `max_discount_amount`) và `FIXED` (giảm thẳng số cents).
   - Điều kiện hợp lệ: `is_active = TRUE`, `NOW() BETWEEN start_at AND end_at`, `subtotal >= min_order_value`, nếu `voucher.fandom_id != null` thì đơn hàng phải có ít nhất 1 sản phẩm thuộc `fandom_id` đó (tính giảm giá trên phần subtotal hợp lệ), `used_count < total_usage_limit`, và số lần dùng của user trong `voucher_usage` nhỏ hơn `user_usage_limit`.
   - Cập nhật lượt dùng nguyên tử: `UPDATE voucher SET used_count = used_count + 1 WHERE id = :id AND (total_usage_limit IS NULL OR used_count < total_usage_limit)`.
   - Phí vận chuyển (`shipping_fee`): miễn phí (`0`) khi `subtotal >= 8000` (`\$80.00`), mặc định `500` (`\$5.00`) cho đơn thường (cấu hình trong `application.yaml`).
4. **Đánh giá Đã mua hàng (`Verified Purchase Review`):**
   - Chỉ user là chủ nhân của `"order"` có trạng thái `DELIVERED` hoặc `COMPLETED` mới được gửi review cho từng `order_item_id` thuộc đơn đó (`UNIQUE(order_item_id)` chống spam nhiều review trên 1 món).
   - Sau khi tạo hoặc ẩn/hiện review, service tính lại `avg_rating` và `review_count` trên `product`.
5. **Ví Jelly & Khả năng Tái sử dụng Liên module:**
   - Tạo interface nội bộ `WalletService` (method `debitForOrder`, `creditRefund`, `debitForFeature(userId, amount, refType, refId, description)`).
   - Nhờ vậy, sau này các module như `FanLetter` (mẫu thư `letter_template.is_premium = true`) hoặc `DM` (đăng ký kênh trả phí) chỉ cần gọi interface `WalletService` thay vì đụng vào bảng `wallet`/`transaction`, giữ trọn vẹn ranh giới để tách `shop-service`.

---

## 5. Thiết kế Backend Spring Boot (`project-illit-formula-one-team-BE/smedia`)

### 5.1. Tổ chức Package-by-Feature
Tạo 2 package mới ngang hàng với `post`, `fandom`, `dm` trong `project.illit.smedia`:
- **`project.illit.smedia.wallet`**:
  - `entity`: `Wallet`, `WalletTransaction`, `TransactionType` (`TOPUP`, `ORDER_PAYMENT`, `ORDER_REFUND`, `FEATURE_PURCHASE`), `TransactionStatus` (`PENDING`, `COMPLETED`, `FAILED`).
  - `repository`: `WalletRepository`, `WalletTransactionRepository`.
  - `service`: `WalletService`, `WalletServiceImpl` (quản lý gói nạp từ config, `PESSIMISTIC_WRITE` khi biến động số dư, idempotency theo `externalTransactionId`).
  - `controller`: `WalletController`.
  - `dto`: `WalletResponse`, `JellyPackResponse`, `TopupRequest`, `TransactionResponse`.
- **`project.illit.smedia.shop`**:
  - `entity`: `Category`, `Product`, `ProductOption`, `ProductValue`, `ProductSku`, `Cart`, `CartItem`, `ShopOrder`, `OrderItem`, `OrderStatus`, `PaymentMethod`, `PaymentStatus`, `ProductReview`, `Voucher`, `VoucherUsage`.
  - `repository`: Các repository tương ứng + custom atomic queries (`decrementSkuStock`, `incrementSkuStock`, `incrementVoucherUsage`).
  - `service`: `ShopCatalogService`, `CartService`, `VoucherService`, `OrderService`, `ProductReviewService`, `AdminShopService`, `OrderExpirationScheduler`, `ShopDataSeeder`.
  - `controller`: `ShopCatalogController`, `CartController`, `OrderController`, `AdminShopController`.
  - `dto`: Bộ DTO request/response tách biệt rõ giữa Public, Authenticated User và Admin.

### 5.2. Bảng Endpoint REST API & Rate Limit (`/api/v1/**`)

#### Nhóm A — Public Catalog (Không cần đăng nhập)
| Method | Endpoint | Mục đích | Rate Limit |
|---|---|---|---|
| `GET` | `/api/v1/shop/categories` | Danh sách danh mục sản phẩm đang hoạt động | `120 req / 60s` |
| `GET` | `/api/v1/shop/products` | Lọc & phân trang sản phẩm (`fandomSlug`, `categoryId`, `saleType`, `q`, `inStock`, `sort`) | `120 req / 60s` |
| `GET` | `/api/v1/shop/products/{idOrSlug}` | Chi tiết sản phẩm kèm `options`, `values`, `skus` và thống kê rating | `120 req / 60s` |
| `GET` | `/api/v1/shop/products/{productId}/reviews` | Danh sách đánh giá công khai (`isHidden = false`) phân trang theo sản phẩm | `120 req / 60s` |
| `GET` | `/api/v1/shop/vouchers/public` | Danh sách mã giảm giá đang mở để hiển thị banner/gợi ý | `60 req / 60s` |

#### Nhóm B — Giỏ hàng, Thanh toán, Đơn hàng & Đánh giá (`Authenticated`)
| Method | Endpoint | Mục đích | Rate Limit |
|---|---|---|---|
| `GET` | `/api/v1/shop/cart` | Lấy giỏ hàng hiện tại của user kèm giá & tồn kho mới nhất | `60 req / 60s` |
| `POST` | `/api/v1/shop/cart/items` | Thêm SKU vào giỏ hàng (`@Valid`: `skuId`, `quantity`) | `40 req / 60s` |
| `PATCH` | `/api/v1/shop/cart/items/{itemId}` | Cập nhật số lượng item trong giỏ (chỉ chủ sở hữu) | `40 req / 60s` |
| `DELETE` | `/api/v1/shop/cart/items/{itemId}` | Xóa 1 item khỏi giỏ | `40 req / 60s` |
| `DELETE` | `/api/v1/shop/cart` | Xóa toàn bộ giỏ hàng | `20 req / 60s` |
| `POST` | `/api/v1/shop/cart/merge` | Gộp giỏ hàng khách vãng lai từ `localStorage` sau khi login | `15 req / 60s` |
| `POST` | `/api/v1/shop/vouchers/preview` | Tính trước mức giảm giá, phí ship và tổng thanh toán | `30 req / 60s` |
| `POST` | `/api/v1/shop/orders` | Tạo đơn hàng từ giỏ hàng hoặc Buy Now (bắt buộc `idempotencyKey`) | `10 req / 60s` |
| `GET` | `/api/v1/shop/orders/me` | Lịch sử đơn hàng của tôi (lọc theo `status`, phân trang) | `60 req / 60s` |
| `GET` | `/api/v1/shop/orders/{orderId}` | Chi tiết đơn hàng của tôi (chống IDOR: check `order.userId == currentUserId`) | `60 req / 60s` |
| `POST` | `/api/v1/shop/orders/{orderId}/pay` | Thanh toán lại cho đơn `PENDING_PAYMENT` bằng Ví Jelly / Sandbox | `10 req / 60s` |
| `POST` | `/api/v1/shop/orders/{orderId}/cancel` | Khách tự hủy đơn khi ở trạng thái `PENDING_PAYMENT` / `PAID` / `CONFIRMED` | `10 req / 60s` |
| `POST` | `/api/v1/shop/orders/{orderId}/confirm-delivery` | Khách xác nhận đã nhận hàng (`DELIVERED` → `COMPLETED`) | `15 req / 60s` |
| `POST` | `/api/v1/shop/orders/{orderId}/items/{orderItemId}/review` | Gửi đánh giá kèm ảnh cho món hàng đã giao | `10 req / 60s` |

#### Nhóm C — Ví Jelly (`Authenticated`)
| Method | Endpoint | Mục đích | Rate Limit |
|---|---|---|---|
| `GET` | `/api/v1/wallet/me` | Lấy số dư Jelly hiện tại (tự khởi tạo ví `balance = 0` nếu user mới chưa có) | `60 req / 60s` |
| `GET` | `/api/v1/wallet/packs` | Lấy danh sách các gói nạp Jelly chính thức từ cấu hình server | `60 req / 60s` |
| `POST` | `/api/v1/wallet/topup` | Nạp gói Jelly qua Sandbox Gateway (bắt buộc `packId` + `idempotencyKey`) | `10 req / 60s` |
| `GET` | `/api/v1/wallet/transactions` | Lịch sử giao dịch nạp/chi/hoàn tiền của tôi phân trang | `60 req / 60s` |

#### Nhóm D — Quản trị Shop (`ROLE_ADMIN`, tự động ghi `AuditLog`)
| Method | Endpoint | Mục đích | Rate Limit |
|---|---|---|---|
| `GET/POST/PUT/DELETE` | `/api/v1/admin/shop/categories/**` | CRUD danh mục sản phẩm | `60 req / 60s` |
| `GET/POST/PUT/DELETE` | `/api/v1/admin/shop/products/**` | CRUD sản phẩm, gán danh mục, bật/tắt `isPublished`, upload ảnh qua `MediaStorageService` | `60 req / 60s` |
| `POST/PUT/DELETE` | `/api/v1/admin/shop/products/{productId}/options/**` & `/skus/**` | Cấu hình Option, Value và ma trận SKU (giá, tồn kho, trạng thái active) | `60 req / 60s` |
| `GET` | `/api/v1/admin/shop/orders` | Quản lý toàn bộ đơn hàng (lọc `status`, `paymentStatus`, `orderCode`, khoảng ngày) | `60 req / 60s` |
| `PATCH` | `/api/v1/admin/shop/orders/{orderId}/status` | Chuyển trạng thái (`PACKING`, `SHIPPING` + `trackingNumber`, `DELIVERED`, `CANCELLED`) | `30 req / 60s` |
| `GET/POST/PUT/PATCH` | `/api/v1/admin/shop/vouchers/**` | Tạo, chỉnh sửa và bật/tắt mã giảm giá | `60 req / 60s` |
| `GET/PATCH` | `/api/v1/admin/shop/reviews/**` | Xem và ẩn/hiện đánh giá vi phạm | `60 req / 60s` |
| `GET` | `/api/v1/admin/shop/analytics/overview` | Thống kê doanh thu, số đơn theo trạng thái, top sản phẩm bán chạy & SKU sắp hết hàng | `60 req / 60s` |

### 5.3. Bảo mật, Scheduler & Seed Dữ liệu
- **`SecurityConfig.java`:** Chỉ thêm 5 endpoint `GET` công khai của Nhóm A vào `.permitAll()`; toàn bộ `/api/v1/shop/cart/**`, `/api/v1/shop/orders/**`, `/api/v1/shop/vouchers/preview`, `/api/v1/wallet/**` yêu cầu `.authenticated()`; toàn bộ `/api/v1/admin/shop/**` được bao phủ bởi `.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")`.
- **Tự động thu hồi đơn quá hạn (`OrderExpirationScheduler`):** Chạy mỗi 1 phút (`@Scheduled(fixedDelay = 60000)`), tìm các đơn `PENDING_PAYMENT` có `expires_at < NOW()`, chuyển sang `CANCELLED`, cộng hoàn tồn kho SKU và hoàn lượt dùng voucher.
- **Seed dữ liệu mẫu (`ShopDataSeeder`):** Chỉ chạy khi `app.seed-initial-data: true` (ở `dev`), idempotent theo `slug`/`code`: khởi tạo 5 danh mục (`Albums`, `Light Sticks`, `Apparel`, `Season's Greetings`, `Accessories`), toàn bộ sản phẩm từ `LOCAL_SHOP_ITEMS` (kèm biến thể Version/Size đa SKU), 3 voucher mẫu (`WEVERSE10`, `ILLITWINTER`, `FREESHIP`) và cấp số dư khởi tạo cho tài khoản test trong `dev`.

---

## 6. Thiết kế Frontend Next.js (`project-illit-formula-one-team-FE`)

> [!IMPORTANT]
> Tuân thủ quy tắc Frontend trong [owner-rule.md](file:///d:/code/CS445/.agent/rules/owner-rule.md):
> - Mọi URL API gọi qua `NEXT_PUBLIC_API_BASE_URL`, **tuyệt đối không** hardcode URL, secret hay hiển thị đường dẫn endpoint API ra giao diện người dùng.
> - Giữ giao diện tinh gọn, chỉ dùng icon có mục đích chức năng rõ ràng (Cart, Search, Filter, Rating, Wallet), không lạm dụng icon trang trí.
> - Mọi drawer/toast/modal mới không được che chồng lên `WeverseAiChatWidget` (góc dưới-trái), `WeverseDmWidget` (góc dưới-phải) và Toast (giữa-dưới).

### 6.1. Danh sách File Mới & Cập nhật
1. **`src/lib/shopApi.ts` (Mới):**
   - Khai báo đầy đủ TypeScript interfaces (`ShopProductSummary`, `ShopProductDetail`, `ProductSku`, `CartResponse`, `VoucherPreview`, `ShopOrder`, `WalletSummary`, `WalletTransaction`, `ProductReview`) và các hàm gọi API dùng chung cơ chế Bearer token + refresh token của [api.ts](file:///d:/code/CS445/project-illit-formula-one-team-FE/src/lib/api.ts).
2. **`src/components/sites/weverse/WeverseAppProvider.tsx` (Cập nhật):**
   - Khi có user đăng nhập: gọi `GET /api/v1/wallet/me` đồng bộ `jellyBalance` thật; nếu `localStorage` đang có item giỏ hàng khách vãng lai thì tự gọi `POST /api/v1/shop/cart/merge` và cập nhật `cart` từ server.
   - Đổi `addToCart`, `updateCartQty`, `clearCart` thành async: khách chưa đăng nhập lưu `localStorage`, đã đăng nhập gọi thẳng API `/api/v1/shop/cart/**`.
3. **`src/components/sites/weverse/ShopPageClient.tsx` (Cập nhật):**
   - Thay `LOCAL_SHOP_ITEMS` bằng dữ liệu thật từ `/api/v1/shop/products` và `/api/v1/shop/categories`.
   - Bổ sung thanh tìm kiếm sản phẩm, bộ lọc theo **Fandom**, **Category**, **Sale Type** (`PRE-ORDER`, `EXCLUSIVE`, `MEMBERSHIP_ONLY`), checkbox `In Stock Only` và sắp xếp (`Newest`, `Price Low-High`, `Best Selling`).
   - Card sản phẩm bấm vào mở `/shop/[slug]`; nút `Add to Bag` mở nhanh chọn biến thể nếu sản phẩm có từ 2 SKU trở lên; Bag Drawer có nút **Proceed to Checkout** điều hướng sang `/shop/checkout`.
4. **`src/app/shop/[slug]/page.tsx` & `ProductDetailClient.tsx` (Mới):**
   - Gallery ảnh sản phẩm + đổi ảnh theo biến thể đang chọn.
   - Bộ chọn Option động (`Version`, `Size`, `Color`): tự động disable tổ hợp không tồn tại hoặc `stock === 0`, hiển thị tồn kho còn lại, giới hạn `maxPerOrder` và thời gian dự kiến phát hành nếu là `PRE_ORDER`.
   - Khu vực **Verified Reviews**: tổng quan điểm trung bình `avgRating`, thanh lọc theo số sao, danh sách đánh giá kèm ảnh thực tế từ người mua.
5. **`src/app/shop/checkout/page.tsx` & `CheckoutPageClient.tsx` (Mới):**
   - Tóm tắt sản phẩm & snapshot biến thể; form địa chỉ giao hàng (`recipientName`, `recipientPhone`, `shippingAddress`, `note`).
   - Ô nhập mã giảm giá + danh sách voucher khả dụng (gọi preview tính số tiền giảm và phí ship theo thời gian thực).
   - Chọn phương thức thanh toán: **Weverse Jelly Wallet** (hiển thị số dư `J` hiện có + quy đổi `J` cần trừ, có nút mở nhanh `/jelly` nếu thiếu số dư), **Sandbox Card**, hoặc **Cash on Delivery (COD)**.
   - Gắn `crypto.randomUUID()` làm `idempotencyKey` cho mỗi lần checkout để chống double-submit.
6. **`src/app/shop/orders/[id]/page.tsx`, `OrderDetailClient.tsx` (Mới) & `ProfilePageClient.tsx` (Cập nhật):**
   - Thêm tab **`Orders`** vào [ProfilePageClient.tsx](file:///d:/code/CS445/project-illit-formula-one-team-FE/src/components/sites/weverse/ProfilePageClient.tsx) để Fan xem toàn bộ lịch sử đơn hàng, lọc trạng thái và đi tới `/shop/orders/[id]`.
   - Trang `/shop/orders/[id]` hiển thị thanh tiến trình trạng thái đơn hàng, mã vận đơn `trackingNumber`, danh sách sản phẩm snapshot, nút **Pay Now** (nếu `PENDING_PAYMENT`), **Cancel Order** (nếu hợp lệ), **Confirm Delivery** (nếu `DELIVERED`) và form **Write Verified Review** (chọn 1–5 sao + upload ảnh qua endpoint upload media sẵn có).
7. **`src/components/sites/weverse/JellyPageClient.tsx` (Cập nhật):**
   - Tải gói nạp thật từ `GET /api/v1/wallet/packs` và số dư từ `GET /api/v1/wallet/me`.
   - Khi bấm Recharge → mở modal xác nhận nạp Sandbox (có `idempotencyKey`), cộng số dư thật và cập nhật ngay bảng **Wallet Transaction History** bên dưới (hiển thị loại giao dịch, số `+ / - J`, `balanceAfter` và thời gian).
8. **`src/components/sites/weverse/CommunityPageClient.tsx` (Cập nhật):**
   - Thay `bundle.merch` tĩnh ở khu vực **Merch Row** (tab Home) và **Tab Shop** bằng dữ liệu thật lấy từ `/api/v1/shop/products?fandomSlug={artist.slug}`.
9. **`src/components/sites/weverse/AdminShopTab.tsx` (Mới) & `AdminConsoleClient.tsx` (Cập nhật):**
   - Do [AdminConsoleClient.tsx](file:///d:/code/CS445/project-illit-formula-one-team-FE/src/components/sites/weverse/AdminConsoleClient.tsx) đã rất lớn (~164KB), tách toàn bộ giao diện quản trị Shop thành component riêng `AdminShopTab.tsx` với 5 sub-tab: **Overview KPIs**, **Products & SKUs**, **Orders & Fulfillment**, **Vouchers**, và **Categories & Reviews**.

---

## 7. Tích hợp AI Agentic RAG (`project-illit-formula-one-team-AI`)

1. **Loader mới (`app/loaders/shop_loader.py`):**
   - Đăng ký `ShopProductLoader` (`source_type = "SHOP_PRODUCT"`) vào `app/loaders/registry.py`.
   - Chỉ truy vấn đọc dữ liệu công khai (`product` có `is_published = TRUE AND deleted_at IS NULL`, `category`, `official_fandom.name`, khoảng giá & danh sách biến thể từ `product_sku`, `avg_rating`, `review_count`).
   - **Tuyệt đối không** index các bảng riêng tư: `"order"`, `order_item`, `cart`, `cart_item`, `wallet`, `transaction`, `voucher_usage`.
   - Định dạng `source_url` nội bộ an toàn: `/shop/{slug}`.
2. **3 Tool Read-only mới trong `app/tools.py` (qua `source_pool` có `default_transaction_read_only=on`):**
   - `search_shop_products(query, fandom_name, category_name, in_stock_only, max_price_usd, limit)`: Tìm sản phẩm đang mở bán, trả về giá, tồn kho tổng và citation `[n]` dẫn tới `/shop/{slug}`.
   - `get_active_vouchers(fandom_name)`: Liệt kê các voucher công khai đang còn hiệu lực và điều kiện đơn tối thiểu.
   - `get_my_orders_summary(status, limit)`: Tra cứu đơn hàng cá nhân của chính user đang đăng nhập (bắt buộc lấy `user_id` từ `current_user.user_id` đã xác thực qua JWT, **không bao giờ** nhận `user_id` từ LLM), trả về `order_code`, `status`, `total_amount` và citation dẫn tới `/shop/orders/{id}`.

---

## 8. Lộ trình Triển khai 5 Phase

```mermaid
flowchart LR
    P1["Phase 1: Schema, Wallet & Public Catalog"] --> P2["Phase 2: Product Detail, SKUs & Server Cart"]
    P2 --> P3["Phase 3: Voucher, Checkout & Order Lifecycle"]
    P3 --> P4["Phase 4: Verified Reviews & Admin Shop Console"]
    P4 --> P5["Phase 5: AI Shop RAG & Hardening Tests"]
```

| Phase | Phạm vi Backend & Database | Phạm vi Frontend & AI | Tiêu chí Hoàn thành (Exit Criteria) |
|---|---|---|---|
| **Phase 1: Nền tảng DB, Ví Jelly & Catalog** | Chạy `02-enhance-weverse-shop-schema.sql`; tạo `wallet` & `shop` entities/repos; `WalletController` (`/me`, `/packs`, `/topup`, `/transactions`); `ShopCatalogController` (`/categories`, `/products`, `/products/{idOrSlug}`); `ShopDataSeeder` (`dev`). | Tạo `src/lib/shopApi.ts`; nối `/jelly` (số dư thật + nạp + lịch sử); nối `/shop` & `/[artist]` tab `Shop` / `Merch Row` sang API thật; cập nhật `WeverseAppProvider`. | `GET /api/v1/shop/products` trả dữ liệu seed thật; user đăng nhập nạp Jelly tăng số dư lưu DB & reload không mất; `mvn compile` & `npm run typecheck` xanh. |
| **Phase 2: Biến thể SKU & Giỏ hàng Server** | Hoàn thiện `CartController` (`GET/POST/PATCH/DELETE /cart`, `POST /cart/merge`), validate `isPublished`, `stock`, `maxPerOrder` và `MEMBERSHIP_ONLY`. | Xây dựng `/shop/[slug]` (`ProductDetailClient.tsx`) với ma trận chọn Option → SKU; đồng bộ Bag Drawer & auto-merge giỏ hàng khi đăng nhập. | Chọn sai/hết hàng SKU bị chặn rõ ràng; giỏ khách vãng lai tự gộp vào giỏ DB khi login; refresh trang giữ nguyên giỏ. |
| **Phase 3: Voucher, Checkout & Vòng đời Đơn hàng** | `VoucherService` + `/vouchers/preview` & `/vouchers/public`; `OrderService` với atomic stock decrement, `PESSIMISTIC_WRITE` ví, `idempotency_key`, snapshot `order_item`, `NotificationService` & `OrderExpirationScheduler`. | Xây dựng `/shop/checkout` (`CheckoutPageClient.tsx`), `/shop/orders/[id]` (`OrderDetailClient.tsx`) và tab `Orders` trong `/profile`. | Thanh toán thành công trừ kho & trừ Jelly chính xác; double-submit chỉ tạo 1 đơn; hủy đơn tự hoàn kho & hoàn tiền; đơn hết hạn 15 phút tự hủy. |
| **Phase 4: Verified Review & Admin Shop Console** | `ProductReview` API + tính lại `avg_rating`/`review_count`; toàn bộ `/api/v1/admin/shop/**` (Products, SKUs, Orders + tracking, Vouchers, Categories, Reviews, Analytics) kèm ghi `AuditLog`. | Form viết review kèm ảnh trong `/shop/orders/[id]` & hiển thị ở `/shop/[slug]`; tạo `AdminShopTab.tsx` và gắn vào `/admin`. | Chỉ đơn `DELIVERED`/`COMPLETED` mới review được; Admin đổi trạng thái `SHIPPING` + `trackingNumber` bắn thông báo chuông realtime cho Fan. |
| **Phase 5: AI Shop RAG & Kiểm thử Chịu tải** | Viết Integration Test (concurrency oversell, idempotency, IDOR, voucher limit, module boundary); kiểm tra `prod` `ddl-auto: validate`. | Thêm `ShopProductLoader` + 3 tool (`search_shop_products`, `get_active_vouchers`, `get_my_orders_summary`) vào `project-illit-formula-one-team-AI`. | Chatbot trả lời chính xác tồn kho/giá sản phẩm kèm link `/shop/[slug]` và tra cứu được đơn của chính user đang hỏi; toàn bộ test BE/FE/AI pass. |

---

## 9. Kế hoạch Kiểm thử & Tiêu chuẩn Nghiệm thu

- **Backend (`./mvnw test` trong `project-illit-formula-one-team-BE/smedia`):**
  - *Concurrency Test:* Dùng `ExecutorService` + `CountDownLatch` bắn đồng thời 10 request mua cùng 1 SKU có `stock = 3` → khẳng định đúng 3 đơn thành công, 7 đơn nhận `409 Conflict`, `stock` cuối bằng `0` (không âm).
  - *Wallet & Idempotency Test:* Gửi trùng 2 request cùng `idempotencyKey` → chỉ tạo 1 `"order"` và 1 bản ghi `transaction`; nạp trùng `externalTransactionId` → bị chặn bởi unique constraint.
  - *Voucher Limit Test:* Kiểm tra giới hạn `min_order_value`, `total_usage_limit`, `user_usage_limit` và hết hạn `end_at`.
  - *Security & IDOR Test:* User A không thể xem/hủy/xác nhận nhận hàng hoặc review đơn của User B (`403`/`404`); endpoint `/api/v1/admin/shop/**` từ chối role `USER`/`ARTIST` (`403`).
  - *Module Boundary Check:* Rà soát package `shop` và `wallet` không import bất kỳ class nào từ `post`, `dm`, `livestream`, `interaction`, `fanletter`, `event`.
- **Frontend (`npm run typecheck` và `npm run lint` trong `project-illit-formula-one-team-FE`):**
  - Kiểm tra responsive trên desktop & mobile (`<= 673px`), xác nhận Bag Drawer / Checkout / Toast không bị đè bởi `WeverseAiChatWidget` hoặc `WeverseDmWidget`.
  - Kiểm tra không còn dữ liệu giả `LOCAL_SHOP_ITEMS` / `350 J` ở luồng chính khi đã nối API.
- **AI Service (`python -m py_compile` & test đồng bộ incremental):**
  - Chạy `py_compile` cho `app/loaders/shop_loader.py`, `app/loaders/registry.py`, `app/tools.py`.
  - Test đồng bộ `/api/v1/ai/admin/sync` theo `content_hash`, đảm bảo các bảng riêng tư (`"order"`, `wallet`, `transaction`) không bao giờ xuất hiện trong `rag_documents`.

---

## 10. Rủi ro & Lưu ý Kỹ thuật (Pitfalls & Guardrails)

1. **Từ khóa SQL `"order"` và `"user"`:** Bắt buộc cấu hình `@Table(name = "\"order\"")` trong JPA Entity `ShopOrder` và luôn bọc dấu ngoặc kép trong mọi native SQL / migration.
2. **Ràng buộc `CHECK` của bảng `notification`:** Trước khi thêm `ORDER_STATUS` hoặc `WALLET_ACTIVITY` vào [NotificationType.java](file:///d:/code/CS445/project-illit-formula-one-team-BE/smedia/src/main/java/project/illit/smedia/notification/entity/NotificationType.java), phải kiểm tra `CHECK` constraint trên cột `notification.type` trong DB `smedia` (và cập nhật idempotent trong `02-enhance-weverse-shop-schema.sql` nếu cần).
3. **Kích thước `AdminConsoleClient.tsx`:** File hiện tại đã ~164KB; bắt buộc tạo component riêng `AdminShopTab.tsx` để giữ code sạch và dễ bảo trì.
4. **Đồng bộ `ddl-auto: update` (`dev`) vs `validate` (`prod`):** Mọi partial unique index (`WHERE ...`), `CHECK` constraint và `JSONB` default phải khai báo đầy đủ trong `02-enhance-weverse-shop-schema.sql`, tránh lệch schema khi chuyển sang `prod`.
5. **Quản lý Secret nếu mở rộng Payment Gateway thật:** Mọi key như `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `STRIPE_SECRET_KEY` (nếu tích hợp sau) chỉ đặt trong `application-dev.yaml` / `.env` (đã gitignore), tuyệt đối không đưa vào `application.yaml` hay frontend.
