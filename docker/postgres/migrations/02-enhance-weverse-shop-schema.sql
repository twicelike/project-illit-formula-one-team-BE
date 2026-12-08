-- Idempotent Weverse Shop & Jelly Wallet schema setup and enhancements (15 commerce tables)
-- Aligned with existing smedia PostgreSQL schema (smedia_full.sql) and Hibernate 6 ddl-auto: validate.

-- 1. category
CREATE TABLE IF NOT EXISTS public.category (
    id SERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE public.category ADD COLUMN IF NOT EXISTS slug VARCHAR(120);
ALTER TABLE public.category ADD COLUMN IF NOT EXISTS image_url VARCHAR(500);
ALTER TABLE public.category ADD COLUMN IF NOT EXISTS display_order INTEGER DEFAULT 0;
ALTER TABLE public.category ADD COLUMN IF NOT EXISTS is_active BOOLEAN DEFAULT TRUE;
ALTER TABLE public.category ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

UPDATE public.category
SET slug = LOWER(REGEXP_REPLACE(TRIM(name), '[^a-zA-Z0-9]+', '-', 'g')) || '-' || id
WHERE slug IS NULL;

-- 2. product
CREATE TABLE IF NOT EXISTS public.product (
    id SERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    base_price INTEGER NOT NULL,
    is_published BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE public.product ADD COLUMN IF NOT EXISTS fandom_id INTEGER REFERENCES public.official_fandom(id) ON DELETE SET NULL;
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS slug VARCHAR(255);
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS thumbnail_url VARCHAR(500);
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS gallery_urls JSONB DEFAULT '[]'::jsonb;
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS sale_type VARCHAR(30) DEFAULT 'STANDARD';
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS badges JSONB DEFAULT '[]'::jsonb;
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS max_per_order INTEGER DEFAULT 10;
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS preorder_release_at TIMESTAMP;
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS avg_rating NUMERIC(3,2) DEFAULT 0.00;
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS review_count INTEGER DEFAULT 0;
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS sold_count INTEGER DEFAULT 0;
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE public.product ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;

UPDATE public.product
SET slug = LOWER(REGEXP_REPLACE(TRIM(name), '[^a-zA-Z0-9]+', '-', 'g')) || '-' || id
WHERE slug IS NULL;

-- 3. product_category
CREATE TABLE IF NOT EXISTS public.product_category (
    category_id INTEGER NOT NULL REFERENCES public.category(id) ON DELETE CASCADE,
    product_id INTEGER NOT NULL REFERENCES public.product(id) ON DELETE CASCADE,
    PRIMARY KEY (category_id, product_id)
);

-- 4. product_option
CREATE TABLE IF NOT EXISTS public.product_option (
    id SERIAL PRIMARY KEY,
    product_id INTEGER REFERENCES public.product(id) ON DELETE CASCADE,
    name VARCHAR(255) NOT NULL,
    "position" INTEGER DEFAULT 0
);

-- 5. product_value
CREATE TABLE IF NOT EXISTS public.product_value (
    id SERIAL PRIMARY KEY,
    option_id INTEGER REFERENCES public.product_option(id) ON DELETE CASCADE,
    value VARCHAR(255) NOT NULL,
    image VARCHAR(500)
);

ALTER TABLE public.product_value ALTER COLUMN image TYPE VARCHAR(500);
ALTER TABLE public.product_value ADD COLUMN IF NOT EXISTS display_order INTEGER DEFAULT 0;

-- 6. product_sku
CREATE TABLE IF NOT EXISTS public.product_sku (
    id SERIAL PRIMARY KEY,
    product_id INTEGER REFERENCES public.product(id) ON DELETE CASCADE,
    code VARCHAR(100) NOT NULL UNIQUE,
    price INTEGER NOT NULL,
    stock INTEGER DEFAULT 0,
    attribute_combination JSONB DEFAULT '{}'::jsonb
);

ALTER TABLE public.product_sku ADD COLUMN IF NOT EXISTS image_url VARCHAR(500);
ALTER TABLE public.product_sku ADD COLUMN IF NOT EXISTS is_active BOOLEAN DEFAULT TRUE;
ALTER TABLE public.product_sku ADD COLUMN IF NOT EXISTS version INTEGER DEFAULT 0;
ALTER TABLE public.product_sku ADD COLUMN IF NOT EXISTS created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE public.product_sku ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

-- 7. cart (PK is user_id, matching smedia_full.sql)
CREATE TABLE IF NOT EXISTS public.cart (
    user_id INTEGER NOT NULL PRIMARY KEY REFERENCES public."user"(id) ON DELETE CASCADE,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 8. cart_item
CREATE TABLE IF NOT EXISTS public.cart_item (
    id BIGSERIAL PRIMARY KEY,
    cart_id INTEGER REFERENCES public.cart(user_id) ON DELETE CASCADE,
    sku_id INTEGER REFERENCES public.product_sku(id) ON DELETE CASCADE,
    quantity INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE public.cart_item ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

-- 9. "order"
CREATE TABLE IF NOT EXISTS public."order" (
    id BIGSERIAL PRIMARY KEY,
    user_id INTEGER REFERENCES public."user"(id),
    subtotal INTEGER NOT NULL,
    discount_amount INTEGER DEFAULT 0,
    shipping_fee INTEGER DEFAULT 0,
    total_amount INTEGER NOT NULL,
    status VARCHAR(50),
    shipping_address TEXT,
    tracking_number VARCHAR(100),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS order_code VARCHAR(50);
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(100);
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS payment_method VARCHAR(30) DEFAULT 'WALLET_JELLY';
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS payment_status VARCHAR(30) DEFAULT 'UNPAID';
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS jelly_amount INTEGER;
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS voucher_code VARCHAR(100);
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS recipient_name VARCHAR(120);
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS recipient_phone VARCHAR(30);
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS note TEXT;
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS cancel_reason TEXT;
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS expires_at TIMESTAMP;
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS paid_at TIMESTAMP;
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS shipped_at TIMESTAMP;
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS delivered_at TIMESTAMP;
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS completed_at TIMESTAMP;
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS cancelled_at TIMESTAMP;
ALTER TABLE public."order" ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

-- 10. order_item
CREATE TABLE IF NOT EXISTS public.order_item (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT REFERENCES public."order"(id) ON DELETE CASCADE,
    sku_id INTEGER REFERENCES public.product_sku(id),
    quantity INTEGER NOT NULL,
    unit_price INTEGER NOT NULL,
    subtotal INTEGER NOT NULL
);

ALTER TABLE public.order_item ADD COLUMN IF NOT EXISTS product_id INTEGER REFERENCES public.product(id);
ALTER TABLE public.order_item ADD COLUMN IF NOT EXISTS product_name VARCHAR(255);
ALTER TABLE public.order_item ADD COLUMN IF NOT EXISTS sku_code VARCHAR(100);
ALTER TABLE public.order_item ADD COLUMN IF NOT EXISTS sku_attributes_snapshot JSONB DEFAULT '{}'::jsonb;
ALTER TABLE public.order_item ADD COLUMN IF NOT EXISTS thumbnail_url VARCHAR(500);
ALTER TABLE public.order_item ADD COLUMN IF NOT EXISTS created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

-- 11. product_review
CREATE TABLE IF NOT EXISTS public.product_review (
    id BIGSERIAL PRIMARY KEY,
    product_id INTEGER REFERENCES public.product(id) ON DELETE CASCADE,
    order_item_id BIGINT REFERENCES public.order_item(id),
    user_id INTEGER REFERENCES public."user"(id),
    rating INTEGER NOT NULL,
    content TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE public.product_review ADD COLUMN IF NOT EXISTS images JSONB DEFAULT '[]'::jsonb;
ALTER TABLE public.product_review ADD COLUMN IF NOT EXISTS is_hidden BOOLEAN DEFAULT FALSE;
ALTER TABLE public.product_review ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

-- 12. voucher
CREATE TABLE IF NOT EXISTS public.voucher (
    id SERIAL PRIMARY KEY,
    code VARCHAR(100) NOT NULL UNIQUE,
    discount_type VARCHAR(50),
    discount_value INTEGER NOT NULL,
    max_discount_amount INTEGER,
    min_order_value INTEGER DEFAULT 0,
    start_at TIMESTAMP,
    end_at TIMESTAMP,
    is_active BOOLEAN DEFAULT TRUE,
    total_usage_limit INTEGER,
    used_count INTEGER DEFAULT 0,
    user_usage_limit INTEGER
);

ALTER TABLE public.voucher ADD COLUMN IF NOT EXISTS description TEXT;
ALTER TABLE public.voucher ADD COLUMN IF NOT EXISTS fandom_id INTEGER REFERENCES public.official_fandom(id) ON DELETE SET NULL;
ALTER TABLE public.voucher ADD COLUMN IF NOT EXISTS created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE public.voucher ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

-- 13. voucher_usage
CREATE TABLE IF NOT EXISTS public.voucher_usage (
    id BIGSERIAL PRIMARY KEY,
    voucher_id INTEGER REFERENCES public.voucher(id),
    user_id INTEGER REFERENCES public."user"(id),
    order_id BIGINT REFERENCES public."order"(id),
    used_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE public.voucher_usage ADD COLUMN IF NOT EXISTS discount_applied INTEGER DEFAULT 0;

-- 14. wallet
CREATE TABLE IF NOT EXISTS public.wallet (
    id SERIAL PRIMARY KEY,
    user_id INTEGER UNIQUE REFERENCES public."user"(id),
    balance INTEGER DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE public.wallet ADD COLUMN IF NOT EXISTS version INTEGER DEFAULT 0;
ALTER TABLE public.wallet ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

-- 15. transaction
CREATE TABLE IF NOT EXISTS public.transaction (
    id SERIAL PRIMARY KEY,
    user_id INTEGER REFERENCES public."user"(id),
    gateway_name VARCHAR(100),
    external_transaction_id VARCHAR(255),
    payment_content TEXT,
    type VARCHAR(50),
    amount INTEGER NOT NULL,
    status VARCHAR(50),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE public.transaction ADD COLUMN IF NOT EXISTS wallet_id INTEGER REFERENCES public.wallet(id) ON DELETE CASCADE;
ALTER TABLE public.transaction ADD COLUMN IF NOT EXISTS balance_after INTEGER;
ALTER TABLE public.transaction ADD COLUMN IF NOT EXISTS reference_type VARCHAR(50);
ALTER TABLE public.transaction ADD COLUMN IF NOT EXISTS reference_id BIGINT;

-- Idempotent CHECK & UNIQUE constraints
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_category_slug') THEN
        ALTER TABLE public.category ADD CONSTRAINT uq_category_slug UNIQUE (slug);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_product_base_price_nonneg') THEN
        ALTER TABLE public.product ADD CONSTRAINT chk_product_base_price_nonneg CHECK (base_price >= 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_product_max_per_order_pos') THEN
        ALTER TABLE public.product ADD CONSTRAINT chk_product_max_per_order_pos CHECK (max_per_order > 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_product_slug') THEN
        ALTER TABLE public.product ADD CONSTRAINT uq_product_slug UNIQUE (slug);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_product_sku_stock_nonneg') THEN
        ALTER TABLE public.product_sku ADD CONSTRAINT chk_product_sku_stock_nonneg CHECK (stock >= 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_product_sku_price_nonneg') THEN
        ALTER TABLE public.product_sku ADD CONSTRAINT chk_product_sku_price_nonneg CHECK (price >= 0);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_cart_item_cart_sku') THEN
        ALTER TABLE public.cart_item ADD CONSTRAINT uq_cart_item_cart_sku UNIQUE (cart_id, sku_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_cart_item_qty_pos') THEN
        ALTER TABLE public.cart_item ADD CONSTRAINT chk_cart_item_qty_pos CHECK (quantity > 0);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_order_code') THEN
        ALTER TABLE public."order" ADD CONSTRAINT uq_order_code UNIQUE (order_code);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_order_idempotency_key') THEN
        ALTER TABLE public."order" ADD CONSTRAINT uq_order_idempotency_key UNIQUE (idempotency_key);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_product_review_order_item') THEN
        ALTER TABLE public.product_review ADD CONSTRAINT uq_product_review_order_item UNIQUE (order_item_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_product_review_rating') THEN
        ALTER TABLE public.product_review ADD CONSTRAINT chk_product_review_rating CHECK (rating BETWEEN 1 AND 5);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_voucher_discount_value_pos') THEN
        ALTER TABLE public.voucher ADD CONSTRAINT chk_voucher_discount_value_pos CHECK (discount_value > 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_voucher_min_order_nonneg') THEN
        ALTER TABLE public.voucher ADD CONSTRAINT chk_voucher_min_order_nonneg CHECK (min_order_value >= 0);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_voucher_usage_order_id') THEN
        ALTER TABLE public.voucher_usage ADD CONSTRAINT uq_voucher_usage_order_id UNIQUE (order_id);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_wallet_balance_nonneg') THEN
        ALTER TABLE public.wallet ADD CONSTRAINT chk_wallet_balance_nonneg CHECK (balance >= 0);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_transaction_amount_pos') THEN
        ALTER TABLE public.transaction ADD CONSTRAINT chk_transaction_amount_pos CHECK (amount > 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_transaction_balance_after_nonneg') THEN
        ALTER TABLE public.transaction ADD CONSTRAINT chk_transaction_balance_after_nonneg CHECK (balance_after IS NULL OR balance_after >= 0);
    END IF;
END $$;

-- Partial unique & performance indexes
CREATE UNIQUE INDEX IF NOT EXISTS uq_transaction_gateway_external_id
    ON public.transaction (gateway_name, external_transaction_id)
    WHERE external_transaction_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_product_fandom_pub_created
    ON public.product (fandom_id, is_published, created_at DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_order_user_created
    ON public."order" (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_order_status_expires
    ON public."order" (status, expires_at)
    WHERE status = 'PENDING_PAYMENT';

CREATE INDEX IF NOT EXISTS idx_review_product_visible
    ON public.product_review (product_id, is_hidden, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_voucher_active_window
    ON public.voucher (is_active, start_at, end_at);

CREATE INDEX IF NOT EXISTS idx_transaction_user_created
    ON public.transaction (user_id, created_at DESC);

-- Ensure notification.type supports ORDER_STATUS and WALLET_ACTIVITY if legacy CHECK exists
ALTER TABLE IF EXISTS public.notification DROP CONSTRAINT IF EXISTS notification_type_check;
