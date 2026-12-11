-- Sync 15 e-commerce tables from Supabase public schema into local smedia PostgreSQL
-- Kept outside docker/postgres/init/ so Hibernate-managed tables (e.g. "user") exist first.
BEGIN;

CREATE TABLE IF NOT EXISTS public.category (
    id SERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS public.product (
    id SERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    base_price INTEGER NOT NULL,
    is_published BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS public.product_category (
    category_id INTEGER NOT NULL REFERENCES public.category(id) ON DELETE CASCADE,
    product_id INTEGER NOT NULL REFERENCES public.product(id) ON DELETE CASCADE,
    PRIMARY KEY (category_id, product_id)
);

CREATE TABLE IF NOT EXISTS public.product_option (
    id SERIAL PRIMARY KEY,
    product_id INTEGER REFERENCES public.product(id) ON DELETE CASCADE,
    name VARCHAR(255) NOT NULL,
    position INTEGER DEFAULT 0
);

CREATE TABLE IF NOT EXISTS public.product_value (
    id SERIAL PRIMARY KEY,
    option_id INTEGER REFERENCES public.product_option(id) ON DELETE CASCADE,
    value VARCHAR(255) NOT NULL,
    image VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS public.product_sku (
    id SERIAL PRIMARY KEY,
    product_id INTEGER REFERENCES public.product(id) ON DELETE CASCADE,
    code VARCHAR(100) NOT NULL UNIQUE,
    price INTEGER NOT NULL,
    stock INTEGER DEFAULT 0,
    attribute_combination JSONB
);

CREATE TABLE IF NOT EXISTS public.cart (
    user_id INTEGER PRIMARY KEY REFERENCES public."user"(id) ON DELETE CASCADE,
    updated_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS public.cart_item (
    id BIGSERIAL PRIMARY KEY,
    cart_id INTEGER REFERENCES public.cart(user_id) ON DELETE CASCADE,
    sku_id INTEGER REFERENCES public.product_sku(id) ON DELETE CASCADE,
    quantity INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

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
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS public.order_item (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT REFERENCES public."order"(id) ON DELETE CASCADE,
    sku_id INTEGER REFERENCES public.product_sku(id),
    quantity INTEGER NOT NULL,
    unit_price INTEGER NOT NULL,
    subtotal INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS public.product_review (
    id BIGSERIAL PRIMARY KEY,
    product_id INTEGER REFERENCES public.product(id) ON DELETE CASCADE,
    order_item_id BIGINT REFERENCES public.order_item(id),
    user_id INTEGER REFERENCES public."user"(id),
    rating INTEGER NOT NULL,
    content TEXT,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS public.transaction (
    id SERIAL PRIMARY KEY,
    user_id INTEGER REFERENCES public."user"(id),
    gateway_name VARCHAR(100),
    external_transaction_id VARCHAR(255),
    payment_content TEXT,
    type VARCHAR(50),
    amount INTEGER NOT NULL,
    status VARCHAR(50),
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS public.voucher (
    id SERIAL PRIMARY KEY,
    code VARCHAR(100) NOT NULL UNIQUE,
    discount_type VARCHAR(50),
    discount_value INTEGER NOT NULL,
    max_discount_amount INTEGER,
    min_order_value INTEGER DEFAULT 0,
    start_at TIMESTAMP WITHOUT TIME ZONE,
    end_at TIMESTAMP WITHOUT TIME ZONE,
    is_active BOOLEAN DEFAULT TRUE,
    total_usage_limit INTEGER,
    used_count INTEGER DEFAULT 0,
    user_usage_limit INTEGER
);

CREATE TABLE IF NOT EXISTS public.voucher_usage (
    id BIGSERIAL PRIMARY KEY,
    voucher_id INTEGER REFERENCES public.voucher(id),
    user_id INTEGER REFERENCES public."user"(id),
    order_id BIGINT REFERENCES public."order"(id),
    used_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS public.wallet (
    id SERIAL PRIMARY KEY,
    user_id INTEGER UNIQUE REFERENCES public."user"(id),
    balance INTEGER DEFAULT 0,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_product_option_product_id ON public.product_option (product_id);
CREATE INDEX IF NOT EXISTS idx_product_value_option_id ON public.product_value (option_id);
CREATE INDEX IF NOT EXISTS idx_product_sku_product_id ON public.product_sku (product_id);
CREATE INDEX IF NOT EXISTS idx_cart_item_cart_id ON public.cart_item (cart_id);
CREATE INDEX IF NOT EXISTS idx_order_user_created ON public."order" (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_order_item_order_id ON public.order_item (order_id);
CREATE INDEX IF NOT EXISTS idx_product_review_product_id ON public.product_review (product_id);
CREATE INDEX IF NOT EXISTS idx_transaction_user_created ON public.transaction (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_voucher_usage_voucher_user ON public.voucher_usage (voucher_id, user_id);

COMMIT;
