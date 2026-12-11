-- Seed 98 real Weverse Shop products (from scraped ALL_PRODUCTS dataset) into 6 catalog tables:
-- category, product, product_category, product_option, product_value, product_sku.
-- Fully idempotent (safe to run multiple times without duplicating rows).
BEGIN;

-- 1. Upsert categories (keep existing 5 + add 2 new categories)
INSERT INTO public.category (name, slug, description, image_url, display_order, is_active)
VALUES
    ('Home & Living', 'home-living', 'Cups, tableware, cushions, ornaments and desk accessories', 'https://cdn-contents.weverseshop.io/public/shop/fe34156bcfb75549569766f5fb786736.png', 6, TRUE),
    ('Stationery & Photo', 'stationery-photo', 'Photobooks, trading cards, postcards, stickers and paper goods', 'https://cdn-contents.weverseshop.io/public/shop/621aedfd85e688d6411a3887dbedd9ec.png', 7, TRUE)
ON CONFLICT (slug) DO UPDATE SET
    name = EXCLUDED.name,
    description = EXCLUDED.description,
    image_url = COALESCE(public.category.image_url, EXCLUDED.image_url),
    display_order = EXCLUDED.display_order,
    is_active = TRUE,
    updated_at = CURRENT_TIMESTAMP;

-- Backfill image_url for existing categories where NULL
UPDATE public.category SET image_url = 'https://cdn-contents.weverseshop.io/public/shop/0f8d8b9a732990401290f039c5bf8abe.png', updated_at = CURRENT_TIMESTAMP WHERE slug = 'albums' AND image_url IS NULL;
UPDATE public.category SET image_url = 'https://cdn-contents.weverseshop.io/public/shop/b7c6a0dca150ebbb90e63f35b90fc915.png', updated_at = CURRENT_TIMESTAMP WHERE slug = 'light-sticks' AND image_url IS NULL;
UPDATE public.category SET image_url = 'https://cdn-contents.weverseshop.io/public/shop/6d3026ccee818e49902ccac485d6e0fc.png', updated_at = CURRENT_TIMESTAMP WHERE slug = 'apparel' AND image_url IS NULL;
UPDATE public.category SET image_url = 'https://cdn-contents.weverseshop.io/public/shop/91790248bb1c64383068c3f9d1c05340.png', updated_at = CURRENT_TIMESTAMP WHERE slug = 'seasons-greetings' AND image_url IS NULL;
UPDATE public.category SET image_url = 'https://cdn-contents.weverseshop.io/public/shop/3cfe2a7c3cfe70f126adec7b429262a7.png', updated_at = CURRENT_TIMESTAMP WHERE slug = 'accessories' AND image_url IS NULL;

-- 2. Upsert 98 products, product_category, product_option, product_value, and product_sku
DO $$
DECLARE
    v_fandom_id INTEGER;
    v_cat_id INTEGER;
    v_prod_id INTEGER;
    v_opt_id INTEGER;
BEGIN
    -- [AKMU] #76047 Christmas Ornament
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Christmas Ornament', 'akmu-christmas-ornament-76047', 'Official AKMU merchandise (Home & Living) — Christmas Ornament. Catalog ref #76047 (USD $41.49). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/76047', 4149, 'https://cdn-contents.weverseshop.io/public/shop/fe34156bcfb75549569766f5fb786736.png', '["https://cdn-contents.weverseshop.io/public/shop/fe34156bcfb75549569766f5fb786736.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 230, '2026-12-07 13:30:08', '2026-12-07 13:30:08')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/fe34156bcfb75549569766f5fb786736.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-76047-STD', 4149, 46, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/fe34156bcfb75549569766f5fb786736.png', TRUE, '2026-12-07 13:30:08', '2026-12-07 13:30:08')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #21910 [1TRILLION] LEE CHANHYUK 1 TRILLION MEDAL
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[1TRILLION] LEE CHANHYUK 1 TRILLION MEDAL', 'akmu-1trillion-lee-chanhyuk-1-trillion-medal-21910', 'Official AKMU merchandise (Accessories) — [1TRILLION] LEE CHANHYUK 1 TRILLION MEDAL. Catalog ref #21910 (USD $28.62). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/21910', 2862, 'https://cdn-contents.weverseshop.io/public/shop/db5429288b6d69947d3b5cb79239e796.png', '["https://cdn-contents.weverseshop.io/public/shop/db5429288b6d69947d3b5cb79239e796.png"]'::jsonb, 'LIMITED', '["LIMITED"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 209, '2026-12-07 13:30:38', '2026-12-07 13:30:38')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/db5429288b6d69947d3b5cb79239e796.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-21910-STD', 2862, 48, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/db5429288b6d69947d3b5cb79239e796.png', TRUE, '2026-12-07 13:30:38', '2026-12-07 13:30:38')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #21911 [1TRILLION] LEE CHANHYUK EARRING SET
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[1TRILLION] LEE CHANHYUK EARRING SET', 'akmu-1trillion-lee-chanhyuk-earring-set-21911', 'Official AKMU merchandise (Accessories) — [1TRILLION] LEE CHANHYUK EARRING SET. Catalog ref #21911 (USD $25.04). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/21911', 2504, 'https://cdn-contents.weverseshop.io/public/shop/a8ee6ef91672d62669c3bb440e806aa0.png', '["https://cdn-contents.weverseshop.io/public/shop/a8ee6ef91672d62669c3bb440e806aa0.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 311, '2026-12-07 13:30:35', '2026-12-07 13:30:35')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/a8ee6ef91672d62669c3bb440e806aa0.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-21911-STD', 2504, 75, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/a8ee6ef91672d62669c3bb440e806aa0.png', TRUE, '2026-12-07 13:30:35', '2026-12-07 13:30:35')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #21909 [1TRILLION] LEE CHANHYUK HOODIE
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[1TRILLION] LEE CHANHYUK HOODIE', 'akmu-1trillion-lee-chanhyuk-hoodie-21909', 'Official AKMU merchandise (Apparel) — [1TRILLION] LEE CHANHYUK HOODIE. Catalog ref #21909 (USD $58.66). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/21909', 5866, 'https://cdn-contents.weverseshop.io/public/shop/6d3026ccee818e49902ccac485d6e0fc.png', '["https://cdn-contents.weverseshop.io/public/shop/6d3026ccee818e49902ccac485d6e0fc.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 366, '2026-12-07 13:30:41', '2026-12-07 13:30:41')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/6d3026ccee818e49902ccac485d6e0fc.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-21909-M', 5866, 40, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/6d3026ccee818e49902ccac485d6e0fc.png', TRUE, '2026-12-07 13:30:41', '2026-12-07 13:30:41')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/6d3026ccee818e49902ccac485d6e0fc.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-21909-L', 5866, 22, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/6d3026ccee818e49902ccac485d6e0fc.png', TRUE, '2026-12-07 13:30:41', '2026-12-07 13:30:41')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/6d3026ccee818e49902ccac485d6e0fc.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-21909-XL', 5866, 39, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/6d3026ccee818e49902ccac485d6e0fc.png', TRUE, '2026-12-07 13:30:41', '2026-12-07 13:30:41')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #42752 [EROS] LEE CHANHYUK BALLCAP
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[EROS] LEE CHANHYUK BALLCAP', 'akmu-eros-lee-chanhyuk-ballcap-42752', 'Official AKMU merchandise (Apparel) — [EROS] LEE CHANHYUK BALLCAP. Catalog ref #42752 (USD $34.34). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/42752', 3434, 'https://cdn-contents.weverseshop.io/public/shop/eb5e80ea69112cd4c1d993c7c57d3f43.png', '["https://cdn-contents.weverseshop.io/public/shop/eb5e80ea69112cd4c1d993c7c57d3f43.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 646, '2026-12-07 13:31:31', '2026-12-07 13:31:31')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'One Size') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'One Size', 'https://cdn-contents.weverseshop.io/public/shop/eb5e80ea69112cd4c1d993c7c57d3f43.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-42752-STD', 3434, 0, '{"Edition": "One Size"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/eb5e80ea69112cd4c1d993c7c57d3f43.png', TRUE, '2026-12-07 13:31:31', '2026-12-07 13:31:31')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #42749 [EROS] LEE CHANHYUK IMPERFECT CUP
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[EROS] LEE CHANHYUK IMPERFECT CUP', 'akmu-eros-lee-chanhyuk-imperfect-cup-42749', 'Official AKMU merchandise (Home & Living) — [EROS] LEE CHANHYUK IMPERFECT CUP. Catalog ref #42749 (USD $21.46). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/42749', 2146, 'https://cdn-contents.weverseshop.io/public/shop/5897a993a71229a47f2150f265add007.png', '["https://cdn-contents.weverseshop.io/public/shop/5897a993a71229a47f2150f265add007.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 89, '2026-12-07 13:30:21', '2026-12-07 13:30:21')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/5897a993a71229a47f2150f265add007.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-42749-STD', 2146, 62, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/5897a993a71229a47f2150f265add007.png', TRUE, '2026-12-07 13:30:21', '2026-12-07 13:30:21')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #42748 [EROS] LEE CHANHYUK LENTICULAR KEYRING
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[EROS] LEE CHANHYUK LENTICULAR KEYRING', 'akmu-eros-lee-chanhyuk-lenticular-keyring-42748', 'Official AKMU merchandise (Accessories) — [EROS] LEE CHANHYUK LENTICULAR KEYRING. Catalog ref #42748 (USD $27.18). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/42748', 2718, 'https://cdn-contents.weverseshop.io/public/shop/ac62752b78ed226a2129975e10324c26.png', '["https://cdn-contents.weverseshop.io/public/shop/ac62752b78ed226a2129975e10324c26.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 214, '2026-12-07 13:30:18', '2026-12-07 13:30:18')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/ac62752b78ed226a2129975e10324c26.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-42748-STD', 2718, 60, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/ac62752b78ed226a2129975e10324c26.png', TRUE, '2026-12-07 13:30:18', '2026-12-07 13:30:18')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #42753 [EROS] LEE CHANHYUK T-SHIRT
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[EROS] LEE CHANHYUK T-SHIRT', 'akmu-eros-lee-chanhyuk-t-shirt-42753', 'Official AKMU merchandise (Apparel) — [EROS] LEE CHANHYUK T-SHIRT. Catalog ref #42753 (USD $32.19). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/42753', 3219, 'https://cdn-contents.weverseshop.io/public/shop/6988784b2b37122d78ce52517999da87.png', '["https://cdn-contents.weverseshop.io/public/shop/6988784b2b37122d78ce52517999da87.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 322, '2026-12-07 13:30:31', '2026-12-07 13:30:31')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/6988784b2b37122d78ce52517999da87.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-42753-M', 3219, 22, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/6988784b2b37122d78ce52517999da87.png', TRUE, '2026-12-07 13:30:31', '2026-12-07 13:30:31')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/6988784b2b37122d78ce52517999da87.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-42753-L', 3219, 44, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/6988784b2b37122d78ce52517999da87.png', TRUE, '2026-12-07 13:30:31', '2026-12-07 13:30:31')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/6988784b2b37122d78ce52517999da87.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-42753-XL', 3219, 32, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/6988784b2b37122d78ce52517999da87.png', TRUE, '2026-12-07 13:30:31', '2026-12-07 13:30:31')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #42750 [EROS] LEE CHANHYUK TRACK LIST NECKLACE
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[EROS] LEE CHANHYUK TRACK LIST NECKLACE', 'akmu-eros-lee-chanhyuk-track-list-necklace-42750', 'Official AKMU merchandise (Accessories) — [EROS] LEE CHANHYUK TRACK LIST NECKLACE. Catalog ref #42750 (USD $13.59). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/42750', 1359, 'https://cdn-contents.weverseshop.io/public/shop/7f82c003071173fd2d73b4db4ea7d63e.png', '["https://cdn-contents.weverseshop.io/public/shop/7f82c003071173fd2d73b4db4ea7d63e.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 52, '2026-12-07 13:30:25', '2026-12-07 13:30:25')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/7f82c003071173fd2d73b4db4ea7d63e.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-42750-STD', 1359, 24, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/7f82c003071173fd2d73b4db4ea7d63e.png', TRUE, '2026-12-07 13:30:25', '2026-12-07 13:30:25')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #42751 [EROS] LEE CHANHYUK VINTAGE SCARF
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[EROS] LEE CHANHYUK VINTAGE SCARF', 'akmu-eros-lee-chanhyuk-vintage-scarf-42751', 'Official AKMU merchandise (Apparel) — [EROS] LEE CHANHYUK VINTAGE SCARF. Catalog ref #42751 (USD $24.32). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/42751', 2432, 'https://cdn-contents.weverseshop.io/public/shop/9bf7f1b85b1b731eb3290ef297623228.png', '["https://cdn-contents.weverseshop.io/public/shop/9bf7f1b85b1b731eb3290ef297623228.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 351, '2026-12-07 13:30:28', '2026-12-07 13:30:28')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'One Size') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'One Size', 'https://cdn-contents.weverseshop.io/public/shop/9bf7f1b85b1b731eb3290ef297623228.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-42751-STD', 2432, 31, '{"Edition": "One Size"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/9bf7f1b85b1b731eb3290ef297623228.png', TRUE, '2026-12-07 13:30:28', '2026-12-07 13:30:28')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #12848 [ERROR] LEE CHANHYUK ACRYLIC KEYRING
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[ERROR] LEE CHANHYUK ACRYLIC KEYRING', 'akmu-error-lee-chanhyuk-acrylic-keyring-12848', 'Official AKMU merchandise (Accessories) — [ERROR] LEE CHANHYUK ACRYLIC KEYRING. Catalog ref #12848 (USD $10.01). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/12848', 1001, 'https://cdn-contents.weverseshop.io/public/shop/02ad78f378feee57cae109db00e0bb7f.png', '["https://cdn-contents.weverseshop.io/public/shop/02ad78f378feee57cae109db00e0bb7f.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 221, '2026-12-07 13:31:11', '2026-12-07 13:31:11')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/02ad78f378feee57cae109db00e0bb7f.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-12848-STD', 1001, 74, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/02ad78f378feee57cae109db00e0bb7f.png', TRUE, '2026-12-07 13:31:11', '2026-12-07 13:31:11')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #12845 [ERROR] LEE CHANHYUK BUCKET LIST NOTE + STICKER SET
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[ERROR] LEE CHANHYUK BUCKET LIST NOTE + STICKER SET', 'akmu-error-lee-chanhyuk-bucket-list-note-sticker-set-12845', 'Official AKMU merchandise (Stationery & Photo) — [ERROR] LEE CHANHYUK BUCKET LIST NOTE + STICKER SET. Catalog ref #12845 (USD $10.01). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/12845', 1001, 'https://cdn-contents.weverseshop.io/public/shop/3d1e6ac8aee35e99ffe445448662d952.png', '["https://cdn-contents.weverseshop.io/public/shop/3d1e6ac8aee35e99ffe445448662d952.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 124, '2026-12-07 13:31:15', '2026-12-07 13:31:15')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/3d1e6ac8aee35e99ffe445448662d952.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-12845-STD', 1001, 60, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/3d1e6ac8aee35e99ffe445448662d952.png', TRUE, '2026-12-07 13:31:15', '2026-12-07 13:31:15')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #12850 [ERROR] LEE CHANHYUK CLEAR CUP
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[ERROR] LEE CHANHYUK CLEAR CUP', 'akmu-error-lee-chanhyuk-clear-cup-12850', 'Official AKMU merchandise (Home & Living) — [ERROR] LEE CHANHYUK CLEAR CUP. Catalog ref #12850 (USD $12.87). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/12850', 1287, 'https://cdn-contents.weverseshop.io/public/shop/842ce0f202ff60caacbf3599f40a311e.png', '["https://cdn-contents.weverseshop.io/public/shop/842ce0f202ff60caacbf3599f40a311e.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 413, '2026-12-07 13:31:08', '2026-12-07 13:31:08')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/842ce0f202ff60caacbf3599f40a311e.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-12850-STD', 1287, 22, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/842ce0f202ff60caacbf3599f40a311e.png', TRUE, '2026-12-07 13:31:08', '2026-12-07 13:31:08')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #12858 [ERROR] LEE CHANHYUK EPOXY GRIP HOLDER
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[ERROR] LEE CHANHYUK EPOXY GRIP HOLDER', 'akmu-error-lee-chanhyuk-epoxy-grip-holder-12858', 'Official AKMU merchandise (Accessories) — [ERROR] LEE CHANHYUK EPOXY GRIP HOLDER. Catalog ref #12858 (USD $7.15). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/12858', 715, 'https://cdn-contents.weverseshop.io/public/shop/b81360b81a0e76bb594941b6248e8935.png', '["https://cdn-contents.weverseshop.io/public/shop/b81360b81a0e76bb594941b6248e8935.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 491, '2026-12-07 13:30:58', '2026-12-07 13:30:58')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/b81360b81a0e76bb594941b6248e8935.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-12858-STD', 715, 33, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/b81360b81a0e76bb594941b6248e8935.png', TRUE, '2026-12-07 13:30:58', '2026-12-07 13:30:58')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #12852 [ERROR] LEE CHANHYUK INDOOR SLIPPERS
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[ERROR] LEE CHANHYUK INDOOR SLIPPERS', 'akmu-error-lee-chanhyuk-indoor-slippers-12852', 'Official AKMU merchandise (Apparel) — [ERROR] LEE CHANHYUK INDOOR SLIPPERS. Catalog ref #12852 (USD $20.03). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/12852', 2003, 'https://cdn-contents.weverseshop.io/public/shop/9b9f26651368c0517c1533470fcbe672.png', '["https://cdn-contents.weverseshop.io/public/shop/9b9f26651368c0517c1533470fcbe672.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 218, '2026-12-07 13:31:04', '2026-12-07 13:31:04')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Free (240-260mm)') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Free (240-260mm)', 'https://cdn-contents.weverseshop.io/public/shop/9b9f26651368c0517c1533470fcbe672.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-12852-STD', 2003, 67, '{"Edition": "Free (240-260mm)"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/9b9f26651368c0517c1533470fcbe672.png', TRUE, '2026-12-07 13:31:04', '2026-12-07 13:31:04')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #12854 [ERROR] LEE CHANHYUK JADE BRACELET
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[ERROR] LEE CHANHYUK JADE BRACELET', 'akmu-error-lee-chanhyuk-jade-bracelet-12854', 'Official AKMU merchandise (Accessories) — [ERROR] LEE CHANHYUK JADE BRACELET. Catalog ref #12854 (USD $17.16). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/12854', 1716, 'https://cdn-contents.weverseshop.io/public/shop/ecb809c4b862c3b07bb8802bbf7c4fe8.png', '["https://cdn-contents.weverseshop.io/public/shop/ecb809c4b862c3b07bb8802bbf7c4fe8.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 420, '2026-12-07 13:31:01', '2026-12-07 13:31:01')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/ecb809c4b862c3b07bb8802bbf7c4fe8.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-12854-STD', 1716, 71, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/ecb809c4b862c3b07bb8802bbf7c4fe8.png', TRUE, '2026-12-07 13:31:01', '2026-12-07 13:31:01')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #12861 [ERROR] LEE CHANHYUK MOUSE PAD
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[ERROR] LEE CHANHYUK MOUSE PAD', 'akmu-error-lee-chanhyuk-mouse-pad-12861', 'Official AKMU merchandise (Home & Living) — [ERROR] LEE CHANHYUK MOUSE PAD. Catalog ref #12861 (USD $7.15). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/12861', 715, 'https://cdn-contents.weverseshop.io/public/shop/a01b152e49170f097bbef9e3a5fff4e6.png', '["https://cdn-contents.weverseshop.io/public/shop/a01b152e49170f097bbef9e3a5fff4e6.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 301, '2026-12-07 13:30:54', '2026-12-07 13:30:54')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/a01b152e49170f097bbef9e3a5fff4e6.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-12861-STD', 715, 30, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/a01b152e49170f097bbef9e3a5fff4e6.png', TRUE, '2026-12-07 13:30:54', '2026-12-07 13:30:54')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #57802 [FLOWERING] Bugs Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[FLOWERING] Bugs Keyring', 'akmu-flowering-bugs-keyring-57802', 'Official AKMU merchandise (Accessories) — [FLOWERING] Bugs Keyring. Catalog ref #57802 (USD $11.80). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/57802', 1180, 'https://cdn-contents.weverseshop.io/public/shop/c50dbee55aad881bbea1f59a9e861ba8.png', '["https://cdn-contents.weverseshop.io/public/shop/c50dbee55aad881bbea1f59a9e861ba8.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 1098, '2026-12-07 13:31:28', '2026-12-07 13:31:28')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/c50dbee55aad881bbea1f59a9e861ba8.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-57802-STD', 1180, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/c50dbee55aad881bbea1f59a9e861ba8.png', TRUE, '2026-12-07 13:31:28', '2026-12-07 13:31:28')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #57800 [FLOWERING] Joy, Sorrow, A Beautiful Heart T-Shirts
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[FLOWERING] Joy, Sorrow, A Beautiful Heart T-Shirts', 'akmu-flowering-joy-sorrow-a-beautiful-heart-t-shirts-57800', 'Official AKMU merchandise (Apparel) — [FLOWERING] Joy, Sorrow, A Beautiful Heart T-Shirts. Catalog ref #57800 (USD $38.55). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/57800', 3855, 'https://cdn-contents.weverseshop.io/public/shop/546743d441dcc12d760a422115e84206.png', '["https://cdn-contents.weverseshop.io/public/shop/546743d441dcc12d760a422115e84206.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 531, '2026-12-07 13:31:18', '2026-12-07 13:31:18')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/546743d441dcc12d760a422115e84206.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-57800-M', 3855, 0, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/546743d441dcc12d760a422115e84206.png', TRUE, '2026-12-07 13:31:18', '2026-12-07 13:31:18')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/546743d441dcc12d760a422115e84206.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-57800-L', 3855, 0, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/546743d441dcc12d760a422115e84206.png', TRUE, '2026-12-07 13:31:18', '2026-12-07 13:31:18')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/546743d441dcc12d760a422115e84206.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-57800-XL', 3855, 0, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/546743d441dcc12d760a422115e84206.png', TRUE, '2026-12-07 13:31:18', '2026-12-07 13:31:18')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #57803 [FLOWERING] Postcard Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[FLOWERING] Postcard Set', 'akmu-flowering-postcard-set-57803', 'Official AKMU merchandise (Stationery & Photo) — [FLOWERING] Postcard Set. Catalog ref #57803 (USD $11.80). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/57803', 1180, 'https://cdn-contents.weverseshop.io/public/shop/abce06ddf098349348cb3ac3474827fc.png', '["https://cdn-contents.weverseshop.io/public/shop/abce06ddf098349348cb3ac3474827fc.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 1029, '2026-12-07 13:30:15', '2026-12-07 13:30:15')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/abce06ddf098349348cb3ac3474827fc.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-57803-STD', 1180, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/abce06ddf098349348cb3ac3474827fc.png', TRUE, '2026-12-07 13:30:15', '2026-12-07 13:30:15')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #57805 [FLOWERING] Stamp Masking Tape
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[FLOWERING] Stamp Masking Tape', 'akmu-flowering-stamp-masking-tape-57805', 'Official AKMU merchandise (Stationery & Photo) — [FLOWERING] Stamp Masking Tape. Catalog ref #57805 (USD $11.80). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/57805', 1180, 'https://cdn-contents.weverseshop.io/public/shop/4101f9fd2be1a453016167b3963120ff.png', '["https://cdn-contents.weverseshop.io/public/shop/4101f9fd2be1a453016167b3963120ff.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 356, '2026-12-07 13:31:21', '2026-12-07 13:31:21')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/4101f9fd2be1a453016167b3963120ff.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-57805-STD', 1180, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/4101f9fd2be1a453016167b3963120ff.png', TRUE, '2026-12-07 13:31:21', '2026-12-07 13:31:21')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #57801 [FLOWERING] Sunshine Magnet
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[FLOWERING] Sunshine Magnet', 'akmu-flowering-sunshine-magnet-57801', 'Official AKMU merchandise (Home & Living) — [FLOWERING] Sunshine Magnet. Catalog ref #57801 (USD $7.86). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/57801', 786, 'https://cdn-contents.weverseshop.io/public/shop/00e14eb68931c55fd8df11ee0f7f76ea.png', '["https://cdn-contents.weverseshop.io/public/shop/00e14eb68931c55fd8df11ee0f7f76ea.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 1418, '2026-12-07 13:31:25', '2026-12-07 13:31:25')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/00e14eb68931c55fd8df11ee0f7f76ea.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-57801-STD', 786, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/00e14eb68931c55fd8df11ee0f7f76ea.png', TRUE, '2026-12-07 13:31:25', '2026-12-07 13:31:25')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #57804 [FLOWERING] The Book of Travelers
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[FLOWERING] The Book of Travelers', 'akmu-flowering-the-book-of-travelers-57804', 'Official AKMU merchandise (Stationery & Photo) — [FLOWERING] The Book of Travelers. Catalog ref #57804 (USD $15.74). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/57804', 1574, 'https://cdn-contents.weverseshop.io/public/shop/89ea2ad0a1d01cb9f38c239a69c80b4f.png', '["https://cdn-contents.weverseshop.io/public/shop/89ea2ad0a1d01cb9f38c239a69c80b4f.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 907, '2026-12-07 13:30:11', '2026-12-07 13:30:11')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/89ea2ad0a1d01cb9f38c239a69c80b4f.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-57804-STD', 1574, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/89ea2ad0a1d01cb9f38c239a69c80b4f.png', TRUE, '2026-12-07 13:30:11', '2026-12-07 13:30:11')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #17367 [LOVELEE] AKMU KEYRING
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[LOVELEE] AKMU KEYRING', 'akmu-lovelee-akmu-keyring-17367', 'Official AKMU merchandise (Accessories) — [LOVELEE] AKMU KEYRING. Catalog ref #17367 (USD $17.88). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/17367', 1788, 'https://cdn-contents.weverseshop.io/public/shop/3cfe2a7c3cfe70f126adec7b429262a7.png', '["https://cdn-contents.weverseshop.io/public/shop/3cfe2a7c3cfe70f126adec7b429262a7.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 508, '2026-12-07 13:30:45', '2026-12-07 13:30:45')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/3cfe2a7c3cfe70f126adec7b429262a7.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-17367-STD', 1788, 20, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/3cfe2a7c3cfe70f126adec7b429262a7.png', TRUE, '2026-12-07 13:30:45', '2026-12-07 13:30:45')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #17366 [LOVELEE] AKMU LETTER SET
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[LOVELEE] AKMU LETTER SET', 'akmu-lovelee-akmu-letter-set-17366', 'Official AKMU merchandise (Stationery & Photo) — [LOVELEE] AKMU LETTER SET. Catalog ref #17366 (USD $13.59). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/17366', 1359, 'https://cdn-contents.weverseshop.io/public/shop/7334ae8eccc4ddb49c6d4d5f3dc74e98.png', '["https://cdn-contents.weverseshop.io/public/shop/7334ae8eccc4ddb49c6d4d5f3dc74e98.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 150, '2026-12-07 13:30:48', '2026-12-07 13:30:48')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/7334ae8eccc4ddb49c6d4d5f3dc74e98.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-17366-STD', 1359, 53, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/7334ae8eccc4ddb49c6d4d5f3dc74e98.png', TRUE, '2026-12-07 13:30:48', '2026-12-07 13:30:48')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [AKMU] #17365 [LOVELEE] AKMU T-SHIRT
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('AKMU') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[LOVELEE] AKMU T-SHIRT', 'akmu-lovelee-akmu-t-shirt-17365', 'Official AKMU merchandise (Apparel) — [LOVELEE] AKMU T-SHIRT. Catalog ref #17365 (USD $25.04). Source: https://shop.weverse.io/en/shop/USD/artists/92/sales/17365', 2504, 'https://cdn-contents.weverseshop.io/public/shop/8a7d463de59e3d76f06f20667a94d9c6.png', '["https://cdn-contents.weverseshop.io/public/shop/8a7d463de59e3d76f06f20667a94d9c6.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 442, '2026-12-07 13:30:51', '2026-12-07 13:30:51')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/8a7d463de59e3d76f06f20667a94d9c6.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-17365-M', 2504, 39, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/8a7d463de59e3d76f06f20667a94d9c6.png', TRUE, '2026-12-07 13:30:51', '2026-12-07 13:30:51')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/8a7d463de59e3d76f06f20667a94d9c6.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-17365-L', 2504, 26, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/8a7d463de59e3d76f06f20667a94d9c6.png', TRUE, '2026-12-07 13:30:51', '2026-12-07 13:30:51')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/8a7d463de59e3d76f06f20667a94d9c6.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-AKMU-17365-XL', 2504, 35, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/8a7d463de59e3d76f06f20667a94d9c6.png', TRUE, '2026-12-07 13:30:51', '2026-12-07 13:30:51')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BOYNEXTDOOR] #35211 BOYNEXTDOOR OFFICIAL LIGHT STICK SET
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BOYNEXTDOOR') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'light-sticks' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'BOYNEXTDOOR OFFICIAL LIGHT STICK SET', 'boynextdoor-boynextdoor-official-light-stick-set-35211', 'Official BOYNEXTDOOR merchandise (Light Sticks) — BOYNEXTDOOR OFFICIAL LIGHT STICK SET. Catalog ref #35211 (USD $39.35). Source: https://shop.weverse.io/en/shop/USD/artists/112/sales/35211', 3935, 'https://cdn-contents.weverseshop.io/public/shop/edde744a15fa948c77e2c41e27e9fc04.png', '["https://cdn-contents.weverseshop.io/public/shop/edde744a15fa948c77e2c41e27e9fc04.png"]'::jsonb, 'STANDARD', '["LIGHT STICK"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 446, '2026-12-07 13:28:32', '2026-12-07 13:28:32')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/edde744a15fa948c77e2c41e27e9fc04.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BND-35211-STD', 3935, 72, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/edde744a15fa948c77e2c41e27e9fc04.png', TRUE, '2026-12-07 13:28:32', '2026-12-07 13:28:32')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BOYNEXTDOOR] #73136 [JAEHYUN] Oops! It's My Birthday Box
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BOYNEXTDOOR') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[JAEHYUN] Oops! It''s My Birthday Box', 'boynextdoor-jaehyun-oops-it-s-my-birthday-box-73136', 'Official BOYNEXTDOOR merchandise (Accessories) — [JAEHYUN] Oops! It''s My Birthday Box. Catalog ref #73136 (USD $27.90). Source: https://shop.weverse.io/en/shop/USD/artists/112/sales/73136', 2790, 'https://cdn-contents.weverseshop.io/public/shop/09ebdcfbf2e61005e017f359930440c3.png', '["https://cdn-contents.weverseshop.io/public/shop/09ebdcfbf2e61005e017f359930440c3.png"]'::jsonb, 'LIMITED', '["LIMITED"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 423, '2026-12-07 13:28:22', '2026-12-07 13:28:22')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/09ebdcfbf2e61005e017f359930440c3.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BND-73136-STD', 2790, 73, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/09ebdcfbf2e61005e017f359930440c3.png', TRUE, '2026-12-07 13:28:22', '2026-12-07 13:28:22')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BOYNEXTDOOR] #73137 [JAEHYUN] The Birthday Issue
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BOYNEXTDOOR') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[JAEHYUN] The Birthday Issue', 'boynextdoor-jaehyun-the-birthday-issue-73137', 'Official BOYNEXTDOOR merchandise (Stationery & Photo) — [JAEHYUN] The Birthday Issue. Catalog ref #73137 (USD $14.31). Source: https://shop.weverse.io/en/shop/USD/artists/112/sales/73137', 1431, 'https://cdn-contents.weverseshop.io/public/shop/0c04d004647013a1b5006d9cee9052a6.png', '["https://cdn-contents.weverseshop.io/public/shop/0c04d004647013a1b5006d9cee9052a6.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 423, '2026-12-07 13:28:25', '2026-12-07 13:28:25')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/0c04d004647013a1b5006d9cee9052a6.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BND-73137-STD', 1431, 35, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/0c04d004647013a1b5006d9cee9052a6.png', TRUE, '2026-12-07 13:28:25', '2026-12-07 13:28:25')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BOYNEXTDOOR] #73138 [JAEHYUN] Voice Plush Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BOYNEXTDOOR') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[JAEHYUN] Voice Plush Keyring', 'boynextdoor-jaehyun-voice-plush-keyring-73138', 'Official BOYNEXTDOOR merchandise (Accessories) — [JAEHYUN] Voice Plush Keyring. Catalog ref #73138 (USD $20.03). Source: https://shop.weverse.io/en/shop/USD/artists/112/sales/73138', 2003, 'https://cdn-contents.weverseshop.io/public/shop/ca3c8adff6db687dd54303aed7af5358.png', '["https://cdn-contents.weverseshop.io/public/shop/ca3c8adff6db687dd54303aed7af5358.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 145, '2026-12-07 13:28:29', '2026-12-07 13:28:29')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/ca3c8adff6db687dd54303aed7af5358.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BND-73138-STD', 2003, 24, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/ca3c8adff6db687dd54303aed7af5358.png', TRUE, '2026-12-07 13:28:29', '2026-12-07 13:28:29')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #39186 'Echo' (Set)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'albums' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '''Echo'' (Set)', 'bts-echo-set-39186', 'Official BTS merchandise (Albums) — ''Echo'' (Set). Catalog ref #39186 (USD $42.49). Release date: 2025-05-16. Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/39186', 4249, 'https://cdn-contents.weverseshop.io/public/shop/c515824bd72cd247a05a4a054089995c.png', '["https://cdn-contents.weverseshop.io/public/shop/c515824bd72cd247a05a4a054089995c.png"]'::jsonb, 'STANDARD', '["ALBUM"]'::jsonb, 5, '2025-05-16 00:00:00', TRUE, 0.00, 0, 377, '2026-12-07 13:26:52', '2026-12-07 13:26:52')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Set') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Set', 'https://cdn-contents.weverseshop.io/public/shop/c515824bd72cd247a05a4a054089995c.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-39186-STD', 4249, 75, '{"Edition": "Set"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/c515824bd72cd247a05a4a054089995c.png', TRUE, '2026-12-07 13:26:52', '2026-12-07 13:26:52')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #39189 'Echo' (Set) + 'Echo' (Weverse Albums ver.) Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'albums' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '''Echo'' (Set) + ''Echo'' (Weverse Albums ver.) Set', 'bts-echo-set-echo-weverse-albums-ver-set-39189', 'Official BTS merchandise (Albums) — ''Echo'' (Set) + ''Echo'' (Weverse Albums ver.) Set. Catalog ref #39189 (USD $51.08). Release date: 2025-05-16. Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/39189', 5108, 'https://cdn-contents.weverseshop.io/public/shop/04cfa0fb3f5297456456880fcbeca0e7.png', '["https://cdn-contents.weverseshop.io/public/shop/04cfa0fb3f5297456456880fcbeca0e7.png"]'::jsonb, 'STANDARD', '["ALBUM"]'::jsonb, 5, '2025-05-16 00:00:00', TRUE, 0.00, 0, 273, '2026-12-07 13:26:56', '2026-12-07 13:26:56')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Set + Weverse Albums ver.') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Set + Weverse Albums ver.', 'https://cdn-contents.weverseshop.io/public/shop/04cfa0fb3f5297456456880fcbeca0e7.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-39189-STD', 5108, 32, '{"Edition": "Set + Weverse Albums ver."}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/04cfa0fb3f5297456456880fcbeca0e7.png', TRUE, '2026-12-07 13:26:56', '2026-12-07 13:26:56')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #14656 Agust D (BTS) 'D-DAY' (Weverse Albums ver.)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'albums' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Agust D (BTS) ''D-DAY'' (Weverse Albums ver.)', 'bts-agust-d-bts-d-day-weverse-albums-ver-14656', 'Official BTS merchandise (Albums) — Agust D (BTS) ''D-DAY'' (Weverse Albums ver.). Catalog ref #14656 (USD $8.58). Release date: 2023-04-21. Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/14656', 858, 'https://cdn-contents.weverseshop.io/public/shop/3ecec1d8c724774c539cdfb8c4ab492c.png', '["https://cdn-contents.weverseshop.io/public/shop/3ecec1d8c724774c539cdfb8c4ab492c.png"]'::jsonb, 'STANDARD', '["ALBUM"]'::jsonb, 5, '2023-04-21 00:00:00', TRUE, 0.00, 0, 323, '2026-12-07 13:26:49', '2026-12-07 13:26:49')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Weverse Albums ver.') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Weverse Albums ver.', 'https://cdn-contents.weverseshop.io/public/shop/3ecec1d8c724774c539cdfb8c4ab492c.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-14656-STD', 858, 57, '{"Edition": "Weverse Albums ver."}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/3ecec1d8c724774c539cdfb8c4ab492c.png', TRUE, '2026-12-07 13:26:49', '2026-12-07 13:26:49')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #75896 BTS ANTHOLOGY: THE PIANO SCORE
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'BTS ANTHOLOGY: THE PIANO SCORE', 'bts-bts-anthology-the-piano-score-75896', 'Official BTS merchandise (Stationery & Photo) — BTS ANTHOLOGY: THE PIANO SCORE. Catalog ref #75896 (USD $34.62). Release date: 2026-11-30. Source: https://shop.weverse.io/shop/artists/2/sales/75896', 3462, 'https://cdn-contents.weverseshop.io/public/shop/175f07bbf6e5b86f56426779ac625c43.png', '["https://cdn-contents.weverseshop.io/public/shop/175f07bbf6e5b86f56426779ac625c43.png"]'::jsonb, 'LIMITED', '["LIMITED", "SOLD OUT"]'::jsonb, 2, '2026-11-30 00:00:00', TRUE, 0.00, 0, 939, '2026-12-07 13:26:19', '2026-12-07 13:26:19')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/175f07bbf6e5b86f56426779ac625c43.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-75896-STD', 3462, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/175f07bbf6e5b86f56426779ac625c43.png', TRUE, '2026-12-07 13:26:19', '2026-12-07 13:26:19')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #54189 BTS OFFICIAL LIGHT STICK VER.4
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'light-sticks' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'BTS OFFICIAL LIGHT STICK VER.4', 'bts-bts-official-light-stick-ver-4-54189', 'Official BTS merchandise (Light Sticks) — BTS OFFICIAL LIGHT STICK VER.4. Catalog ref #54189 (USD $35.05). Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/54189', 3505, 'https://cdn-contents.weverseshop.io/public/shop/b7c6a0dca150ebbb90e63f35b90fc915.png', '["https://cdn-contents.weverseshop.io/public/shop/b7c6a0dca150ebbb90e63f35b90fc915.png"]'::jsonb, 'STANDARD', '["LIGHT STICK"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 187, '2026-12-07 13:26:26', '2026-12-07 13:26:26')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Ver.4') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Ver.4', 'https://cdn-contents.weverseshop.io/public/shop/b7c6a0dca150ebbb90e63f35b90fc915.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-54189-STD', 3505, 52, '{"Edition": "Ver.4"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/b7c6a0dca150ebbb90e63f35b90fc915.png', TRUE, '2026-12-07 13:26:26', '2026-12-07 13:26:26')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #75938 BTS WORLD TOUR ‘ARIRANG’ IN LONDON
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'BTS WORLD TOUR ‘ARIRANG’ IN LONDON', 'bts-bts-world-tour-arirang-in-london-75938', 'Official BTS merchandise (Stationery & Photo) — BTS WORLD TOUR ‘ARIRANG’ IN LONDON. Catalog ref #75938 (USD $60.81). Release date: 2026-12-01. Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/75938', 6081, 'https://cdn-contents.weverseshop.io/public/shop/83922b11fb680c46409a25a53a49bb1e.png', '["https://cdn-contents.weverseshop.io/public/shop/83922b11fb680c46409a25a53a49bb1e.png"]'::jsonb, 'LIMITED', '["LIMITED"]'::jsonb, 2, '2026-12-01 00:00:00', TRUE, 0.00, 0, 219, '2026-12-07 13:26:23', '2026-12-07 13:26:23')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/83922b11fb680c46409a25a53a49bb1e.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-75938-STD', 6081, 40, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/83922b11fb680c46409a25a53a49bb1e.png', TRUE, '2026-12-07 13:26:23', '2026-12-07 13:26:23')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #75548 Black Velvet Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Black Velvet Keyring', 'bts-black-velvet-keyring-75548', 'Official BTS merchandise (Accessories) — Black Velvet Keyring. Catalog ref #75548 (USD $19.31). Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/75548', 1931, 'https://cdn-contents.weverseshop.io/public/shop/0a46d82b95447f591a7eadd71f64972c.png', '["https://cdn-contents.weverseshop.io/public/shop/0a46d82b95447f591a7eadd71f64972c.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 233, '2026-12-07 13:26:39', '2026-12-07 13:26:39')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/0a46d82b95447f591a7eadd71f64972c.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-75548-STD', 1931, 72, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/0a46d82b95447f591a7eadd71f64972c.png', TRUE, '2026-12-07 13:26:39', '2026-12-07 13:26:39')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #75550 Card Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Card Set', 'bts-card-set-75550', 'Official BTS merchandise (Stationery & Photo) — Card Set. Catalog ref #75550 (USD $12.15). Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/75550', 1215, 'https://cdn-contents.weverseshop.io/public/shop/39f02d2e968fca2ceb6e7cfe495c9728.png', '["https://cdn-contents.weverseshop.io/public/shop/39f02d2e968fca2ceb6e7cfe495c9728.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 70, '2026-12-07 13:26:46', '2026-12-07 13:26:46')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/39f02d2e968fca2ceb6e7cfe495c9728.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-75550-STD', 1215, 52, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/39f02d2e968fca2ceb6e7cfe495c9728.png', TRUE, '2026-12-07 13:26:46', '2026-12-07 13:26:46')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #46490 HAPPY (LP)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'albums' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'HAPPY (LP)', 'bts-happy-lp-46490', 'Official BTS merchandise (Albums) — HAPPY (LP). Catalog ref #46490 (USD $37.13). Release date: 2025-11-14. Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/46490', 3713, 'https://cdn-contents.weverseshop.io/public/shop/2949de864ea91bb235e5b90c0c29400e.png', '["https://cdn-contents.weverseshop.io/public/shop/2949de864ea91bb235e5b90c0c29400e.png"]'::jsonb, 'LIMITED', '["LIMITED", "ALBUM"]'::jsonb, 2, '2025-11-14 00:00:00', TRUE, 0.00, 0, 115, '2026-12-07 13:27:02', '2026-12-07 13:27:02')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'LP') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'LP', 'https://cdn-contents.weverseshop.io/public/shop/2949de864ea91bb235e5b90c0c29400e.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-46490-STD', 3713, 51, '{"Edition": "LP"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/2949de864ea91bb235e5b90c0c29400e.png', TRUE, '2026-12-07 13:27:02', '2026-12-07 13:27:02')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #27493 Jimin (BTS) 'MUSE' (Set)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'albums' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Jimin (BTS) ''MUSE'' (Set)', 'bts-jimin-bts-muse-set-27493', 'Official BTS merchandise (Albums) — Jimin (BTS) ''MUSE'' (Set). Catalog ref #27493 (USD $28.33). Release date: 2024-07-19. Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/27493', 2833, 'https://cdn-contents.weverseshop.io/public/shop/a555cf4e52af79de2c484fd225456524.png', '["https://cdn-contents.weverseshop.io/public/shop/a555cf4e52af79de2c484fd225456524.png"]'::jsonb, 'STANDARD', '["ALBUM"]'::jsonb, 5, '2024-07-19 00:00:00', TRUE, 0.00, 0, 451, '2026-12-07 13:27:06', '2026-12-07 13:27:06')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Set') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Set', 'https://cdn-contents.weverseshop.io/public/shop/a555cf4e52af79de2c484fd225456524.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-27493-STD', 2833, 25, '{"Edition": "Set"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/a555cf4e52af79de2c484fd225456524.png', TRUE, '2026-12-07 13:27:06', '2026-12-07 13:27:06')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #32498 Jin (BTS) 'Happy' (Set) + 'Happy' (Weverse Albums ver.) Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'albums' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Jin (BTS) ''Happy'' (Set) + ''Happy'' (Weverse Albums ver.) Set', 'bts-jin-bts-happy-set-happy-weverse-albums-ver-set-32498', 'Official BTS merchandise (Albums) — Jin (BTS) ''Happy'' (Set) + ''Happy'' (Weverse Albums ver.) Set. Catalog ref #32498 (USD $51.08). Release date: 2024-11-15. Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/32498', 5108, 'https://cdn-contents.weverseshop.io/public/shop/f684705998d63c98391aeeeceb9646b5.png', '["https://cdn-contents.weverseshop.io/public/shop/f684705998d63c98391aeeeceb9646b5.png"]'::jsonb, 'STANDARD', '["ALBUM"]'::jsonb, 5, '2024-11-15 00:00:00', TRUE, 0.00, 0, 79, '2026-12-07 13:26:59', '2026-12-07 13:26:59')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Set + Weverse Albums ver.') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Set + Weverse Albums ver.', 'https://cdn-contents.weverseshop.io/public/shop/f684705998d63c98391aeeeceb9646b5.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-32498-STD', 5108, 36, '{"Edition": "Set + Weverse Albums ver."}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/f684705998d63c98391aeeeceb9646b5.png', TRUE, '2026-12-07 13:26:59', '2026-12-07 13:26:59')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #75547 Mini Snow Globe Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Mini Snow Globe Keyring', 'bts-mini-snow-globe-keyring-75547', 'Official BTS merchandise (Home & Living) — Mini Snow Globe Keyring. Catalog ref #75547 (USD $21.46). Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/75547', 2146, 'https://cdn-contents.weverseshop.io/public/shop/668e0068acb47c390ae86b5056107d9f.png', '["https://cdn-contents.weverseshop.io/public/shop/668e0068acb47c390ae86b5056107d9f.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 387, '2026-12-07 13:26:36', '2026-12-07 13:26:36')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/668e0068acb47c390ae86b5056107d9f.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-75547-STD', 2146, 60, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/668e0068acb47c390ae86b5056107d9f.png', TRUE, '2026-12-07 13:26:36', '2026-12-07 13:26:36')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #75545 Ornament Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Ornament Set', 'bts-ornament-set-75545', 'Official BTS merchandise (Home & Living) — Ornament Set. Catalog ref #75545 (USD $33.62). Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/75545', 3362, 'https://cdn-contents.weverseshop.io/public/shop/15803c3f7f00aa034b05f3e0bb23ae44.png', '["https://cdn-contents.weverseshop.io/public/shop/15803c3f7f00aa034b05f3e0bb23ae44.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 341, '2026-12-07 13:26:29', '2026-12-07 13:26:29')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/15803c3f7f00aa034b05f3e0bb23ae44.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-75545-STD', 3362, 49, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/15803c3f7f00aa034b05f3e0bb23ae44.png', TRUE, '2026-12-07 13:26:29', '2026-12-07 13:26:29')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #75546 Silver Metal Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Silver Metal Keyring', 'bts-silver-metal-keyring-75546', 'Official BTS merchandise (Accessories) — Silver Metal Keyring. Catalog ref #75546 (USD $26.46). Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/75546', 2646, 'https://cdn-contents.weverseshop.io/public/shop/870f67adfbb43e7c5ecedce6e67316b7.png', '["https://cdn-contents.weverseshop.io/public/shop/870f67adfbb43e7c5ecedce6e67316b7.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 83, '2026-12-07 13:26:32', '2026-12-07 13:26:32')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/870f67adfbb43e7c5ecedce6e67316b7.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-75546-STD', 2646, 40, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/870f67adfbb43e7c5ecedce6e67316b7.png', TRUE, '2026-12-07 13:26:32', '2026-12-07 13:26:32')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [BTS] #75549 Teapot Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('BTS') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Teapot Set', 'bts-teapot-set-75549', 'Official BTS merchandise (Home & Living) — Teapot Set. Catalog ref #75549 (USD $69.39). Source: https://shop.weverse.io/en/shop/USD/artists/2/sales/75549', 6939, 'https://cdn-contents.weverseshop.io/public/shop/23fda1fbf6d2fe2ef625ec76e2f2e5e2.png', '["https://cdn-contents.weverseshop.io/public/shop/23fda1fbf6d2fe2ef625ec76e2f2e5e2.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 308, '2026-12-07 13:26:42', '2026-12-07 13:26:42')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/23fda1fbf6d2fe2ef625ec76e2f2e5e2.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-BTS-75549-STD', 6939, 71, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/23fda1fbf6d2fe2ef625ec76e2f2e5e2.png', TRUE, '2026-12-07 13:26:42', '2026-12-07 13:26:42')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75240 Acrylic Stand
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Acrylic Stand', 'enhypen-acrylic-stand-75240', 'Official ENHYPEN merchandise (Home & Living) — Acrylic Stand. Catalog ref #75240 (USD $18.60). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75240', 1860, 'https://cdn-contents.weverseshop.io/public/shop/0c6f153380df73e00312bb9aa3a09552.jpg', '["https://cdn-contents.weverseshop.io/public/shop/0c6f153380df73e00312bb9aa3a09552.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 416, '2026-12-07 13:27:40', '2026-12-07 13:27:40')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/0c6f153380df73e00312bb9aa3a09552.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75240-STD', 1860, 50, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/0c6f153380df73e00312bb9aa3a09552.jpg', TRUE, '2026-12-07 13:27:40', '2026-12-07 13:27:40')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75241 Back Clip Strap
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Back Clip Strap', 'enhypen-back-clip-strap-75241', 'Official ENHYPEN merchandise (Accessories) — Back Clip Strap. Catalog ref #75241 (USD $18.60). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75241', 1860, 'https://cdn-contents.weverseshop.io/public/shop/de5b5fcbc4aae090361165defa688433.jpg', '["https://cdn-contents.weverseshop.io/public/shop/de5b5fcbc4aae090361165defa688433.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 476, '2026-12-07 13:27:43', '2026-12-07 13:27:43')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/de5b5fcbc4aae090361165defa688433.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75241-STD', 1860, 24, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/de5b5fcbc4aae090361165defa688433.jpg', TRUE, '2026-12-07 13:27:43', '2026-12-07 13:27:43')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75243 Badge Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Badge Set', 'enhypen-badge-set-75243', 'Official ENHYPEN merchandise (Accessories) — Badge Set. Catalog ref #75243 (USD $10.73). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75243', 1073, 'https://cdn-contents.weverseshop.io/public/shop/d0a74c3559dad98546d8f91243a43bcd.jpg', '["https://cdn-contents.weverseshop.io/public/shop/d0a74c3559dad98546d8f91243a43bcd.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 101, '2026-12-07 13:27:50', '2026-12-07 13:27:50')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/d0a74c3559dad98546d8f91243a43bcd.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75243-STD', 1073, 53, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/d0a74c3559dad98546d8f91243a43bcd.jpg', TRUE, '2026-12-07 13:27:50', '2026-12-07 13:27:50')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75493 ENHYPEN 2027 SEASON'S GREETINGS
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'seasons-greetings' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'ENHYPEN 2027 SEASON''S GREETINGS', 'enhypen-enhypen-2027-season-s-greetings-75493', 'Official ENHYPEN merchandise (Season''s Greetings) — ENHYPEN 2027 SEASON''S GREETINGS. Catalog ref #75493 (USD $35.05). Release date: 2026-12-07. Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75493', 3505, 'https://cdn-contents.weverseshop.io/public/shop/cf8ea0966134f8e90e5b0dc09b41dfff.jpg', '["https://cdn-contents.weverseshop.io/public/shop/cf8ea0966134f8e90e5b0dc09b41dfff.jpg"]'::jsonb, 'STANDARD', '["SEASON''S GREETINGS"]'::jsonb, 2, '2026-12-07 00:00:00', TRUE, 0.00, 0, 55, '2026-12-07 13:27:30', '2026-12-07 13:27:30')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/cf8ea0966134f8e90e5b0dc09b41dfff.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75493-STD', 3505, 33, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/cf8ea0966134f8e90e5b0dc09b41dfff.jpg', TRUE, '2026-12-07 13:27:30', '2026-12-07 13:27:30')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75908 ENHYPEN 2027 SEASON'S GREETINGS / 2027 Do Not Disturb Kit (SET)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'seasons-greetings' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'ENHYPEN 2027 SEASON''S GREETINGS / 2027 Do Not Disturb Kit (SET)', 'enhypen-enhypen-2027-season-s-greetings-2027-do-not-disturb-kit-set-75908', 'Official ENHYPEN merchandise (Season''s Greetings) — ENHYPEN 2027 SEASON''S GREETINGS / 2027 Do Not Disturb Kit (SET). Catalog ref #75908 (USD $50.79). Release date: 2026-12-07. Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75908', 5079, 'https://cdn-contents.weverseshop.io/public/shop/2b5e83b5c0285a94b57f92d9ec391e2b.jpg', '["https://cdn-contents.weverseshop.io/public/shop/2b5e83b5c0285a94b57f92d9ec391e2b.jpg"]'::jsonb, 'STANDARD', '["SEASON''S GREETINGS"]'::jsonb, 2, '2026-12-07 00:00:00', TRUE, 0.00, 0, 425, '2026-12-07 13:27:27', '2026-12-07 13:27:27')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Set') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Set', 'https://cdn-contents.weverseshop.io/public/shop/2b5e83b5c0285a94b57f92d9ec391e2b.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75908-STD', 5079, 20, '{"Edition": "Set"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/2b5e83b5c0285a94b57f92d9ec391e2b.jpg', TRUE, '2026-12-07 13:27:27', '2026-12-07 13:27:27')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75238 Lucky Draw (Photo Magnet)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Lucky Draw (Photo Magnet)', 'enhypen-lucky-draw-photo-magnet-75238', 'Official ENHYPEN merchandise (Home & Living) — Lucky Draw (Photo Magnet). Catalog ref #75238 (USD $10.73). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75238', 1073, 'https://cdn-contents.weverseshop.io/public/shop/33cc60c053e1ec3b25b481b2a0331a45.jpg', '["https://cdn-contents.weverseshop.io/public/shop/33cc60c053e1ec3b25b481b2a0331a45.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 151, '2026-12-07 13:27:33', '2026-12-07 13:27:33')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/33cc60c053e1ec3b25b481b2a0331a45.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75238-STD', 1073, 22, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/33cc60c053e1ec3b25b481b2a0331a45.jpg', TRUE, '2026-12-07 13:27:33', '2026-12-07 13:27:33')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75252 Money Clip
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Money Clip', 'enhypen-money-clip-75252', 'Official ENHYPEN merchandise (Accessories) — Money Clip. Catalog ref #75252 (USD $17.16). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75252', 1716, 'https://cdn-contents.weverseshop.io/public/shop/ae6150ed2d5ca0ab136a5ce2f9747a47.jpg', '["https://cdn-contents.weverseshop.io/public/shop/ae6150ed2d5ca0ab136a5ce2f9747a47.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 111, '2026-12-07 13:28:06', '2026-12-07 13:28:06')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/ae6150ed2d5ca0ab136a5ce2f9747a47.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75252-STD', 1716, 20, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/ae6150ed2d5ca0ab136a5ce2f9747a47.jpg', TRUE, '2026-12-07 13:28:06', '2026-12-07 13:28:06')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75253 Pajama Pants
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Pajama Pants', 'enhypen-pajama-pants-75253', 'Official ENHYPEN merchandise (Apparel) — Pajama Pants. Catalog ref #75253 (USD $45.07). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75253', 4507, 'https://cdn-contents.weverseshop.io/public/shop/e415df9c6fd48baf61d381327a98e446.jpg', '["https://cdn-contents.weverseshop.io/public/shop/e415df9c6fd48baf61d381327a98e446.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 396, '2026-12-07 13:28:10', '2026-12-07 13:28:10')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/e415df9c6fd48baf61d381327a98e446.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75253-M', 4507, 17, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/e415df9c6fd48baf61d381327a98e446.jpg', TRUE, '2026-12-07 13:28:10', '2026-12-07 13:28:10')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/e415df9c6fd48baf61d381327a98e446.jpg', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75253-L', 4507, 33, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/e415df9c6fd48baf61d381327a98e446.jpg', TRUE, '2026-12-07 13:28:10', '2026-12-07 13:28:10')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/e415df9c6fd48baf61d381327a98e446.jpg', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75253-XL', 4507, 31, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/e415df9c6fd48baf61d381327a98e446.jpg', TRUE, '2026-12-07 13:28:10', '2026-12-07 13:28:10')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75239 Pop-Up Card
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Pop-Up Card', 'enhypen-pop-up-card-75239', 'Official ENHYPEN merchandise (Stationery & Photo) — Pop-Up Card. Catalog ref #75239 (USD $7.15). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75239', 715, 'https://cdn-contents.weverseshop.io/public/shop/7dc940f21c5480b4702b4fa1415181ed.jpg', '["https://cdn-contents.weverseshop.io/public/shop/7dc940f21c5480b4702b4fa1415181ed.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 296, '2026-12-07 13:27:36', '2026-12-07 13:27:36')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/7dc940f21c5480b4702b4fa1415181ed.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75239-STD', 715, 57, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/7dc940f21c5480b4702b4fa1415181ed.jpg', TRUE, '2026-12-07 13:27:36', '2026-12-07 13:27:36')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75247 Ring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Ring', 'enhypen-ring-75247', 'Official ENHYPEN merchandise (Accessories) — Ring. Catalog ref #75247 (USD $28.62). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75247', 2862, 'https://cdn-contents.weverseshop.io/public/shop/50f949554fd6229e43e31b047cc85774.jpg', '["https://cdn-contents.weverseshop.io/public/shop/50f949554fd6229e43e31b047cc85774.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 124, '2026-12-07 13:27:59', '2026-12-07 13:27:59')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/50f949554fd6229e43e31b047cc85774.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75247-STD', 2862, 59, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/50f949554fd6229e43e31b047cc85774.jpg', TRUE, '2026-12-07 13:27:59', '2026-12-07 13:27:59')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75250 T-Shirt
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'T-Shirt', 'enhypen-t-shirt-75250', 'Official ENHYPEN merchandise (Apparel) — T-Shirt. Catalog ref #75250 (USD $35.05). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75250', 3505, 'https://cdn-contents.weverseshop.io/public/shop/0aa0a72da20f6db779201bef8ec4b22f.jpg', '["https://cdn-contents.weverseshop.io/public/shop/0aa0a72da20f6db779201bef8ec4b22f.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 502, '2026-12-07 13:28:03', '2026-12-07 13:28:03')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/0aa0a72da20f6db779201bef8ec4b22f.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75250-M', 3505, 25, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/0aa0a72da20f6db779201bef8ec4b22f.jpg', TRUE, '2026-12-07 13:28:03', '2026-12-07 13:28:03')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/0aa0a72da20f6db779201bef8ec4b22f.jpg', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75250-L', 3505, 17, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/0aa0a72da20f6db779201bef8ec4b22f.jpg', TRUE, '2026-12-07 13:28:03', '2026-12-07 13:28:03')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/0aa0a72da20f6db779201bef8ec4b22f.jpg', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75250-XL', 3505, 26, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/0aa0a72da20f6db779201bef8ec4b22f.jpg', TRUE, '2026-12-07 13:28:03', '2026-12-07 13:28:03')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #72014 THE SIN : PARALLEL WORLD (LOCKET NECKLACE Ver.)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'albums' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'THE SIN : PARALLEL WORLD (LOCKET NECKLACE Ver.)', 'enhypen-the-sin-parallel-world-locket-necklace-ver-72014', 'Official ENHYPEN merchandise (Albums) — THE SIN : PARALLEL WORLD (LOCKET NECKLACE Ver.). Catalog ref #72014 (USD $49.79). Release date: 2027-01-04. Source: https://shop.weverse.io/shop/artists/10/sales/72014', 4979, 'https://cdn-contents.weverseshop.io/public/shop/d5191229834847c5263e40a4a5fcf0f9.png', '["https://cdn-contents.weverseshop.io/public/shop/d5191229834847c5263e40a4a5fcf0f9.png"]'::jsonb, 'PRE_ORDER', '["PRE-ORDER", "ALBUM"]'::jsonb, 5, '2027-01-04 00:00:00', TRUE, 0.00, 0, 222, '2026-12-07 13:27:20', '2026-12-07 13:27:20')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'LOCKET NECKLACE Ver.') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'LOCKET NECKLACE Ver.', 'https://cdn-contents.weverseshop.io/public/shop/d5191229834847c5263e40a4a5fcf0f9.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-72014-STD', 4979, 69, '{"Edition": "LOCKET NECKLACE Ver."}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/d5191229834847c5263e40a4a5fcf0f9.png', TRUE, '2026-12-07 13:27:20', '2026-12-07 13:27:20')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75242 Tray
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Tray', 'enhypen-tray-75242', 'Official ENHYPEN merchandise (Home & Living) — Tray. Catalog ref #75242 (USD $35.05). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75242', 3505, 'https://cdn-contents.weverseshop.io/public/shop/ef3b7639af018e744db9e7de71f2fd24.jpg', '["https://cdn-contents.weverseshop.io/public/shop/ef3b7639af018e744db9e7de71f2fd24.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 83, '2026-12-07 13:27:46', '2026-12-07 13:27:46')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/ef3b7639af018e744db9e7de71f2fd24.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75242-STD', 3505, 59, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/ef3b7639af018e744db9e7de71f2fd24.jpg', TRUE, '2026-12-07 13:27:46', '2026-12-07 13:27:46')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75246 Voice Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Voice Keyring', 'enhypen-voice-keyring-75246', 'Official ENHYPEN merchandise (Accessories) — Voice Keyring. Catalog ref #75246 (USD $24.32). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75246', 2432, 'https://cdn-contents.weverseshop.io/public/shop/c8addf1b23b14f1d321777eb1f9d98db.jpg', '["https://cdn-contents.weverseshop.io/public/shop/c8addf1b23b14f1d321777eb1f9d98db.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 415, '2026-12-07 13:27:56', '2026-12-07 13:27:56')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/c8addf1b23b14f1d321777eb1f9d98db.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75246-STD', 2432, 63, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/c8addf1b23b14f1d321777eb1f9d98db.jpg', TRUE, '2026-12-07 13:27:56', '2026-12-07 13:27:56')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75244 Wine Glass Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Wine Glass Set', 'enhypen-wine-glass-set-75244', 'Official ENHYPEN merchandise (Home & Living) — Wine Glass Set. Catalog ref #75244 (USD $27.18). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75244', 2718, 'https://cdn-contents.weverseshop.io/public/shop/5f6e9244d57352bee75d2ab03b9d3103.jpg', '["https://cdn-contents.weverseshop.io/public/shop/5f6e9244d57352bee75d2ab03b9d3103.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 482, '2026-12-07 13:27:53', '2026-12-07 13:27:53')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/5f6e9244d57352bee75d2ab03b9d3103.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75244-STD', 2718, 47, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/5f6e9244d57352bee75d2ab03b9d3103.jpg', TRUE, '2026-12-07 13:27:53', '2026-12-07 13:27:53')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ENHYPEN] #75807 [ENHYPEN WORLD COUPON CARD COLLECTION] ENGINEER EDITION ver.
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ENHYPEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '[ENHYPEN WORLD COUPON CARD COLLECTION] ENGINEER EDITION ver.', 'enhypen-enhypen-world-coupon-card-collection-engineer-edition-ver-75807', 'Official ENHYPEN merchandise (Stationery & Photo) — [ENHYPEN WORLD COUPON CARD COLLECTION] ENGINEER EDITION ver.. Catalog ref #75807 (USD $22.89). Source: https://shop.weverse.io/en/shop/USD/artists/10/sales/75807', 2289, 'https://cdn-contents.weverseshop.io/public/shop/f01f44126107ec7669b6d0b41847899c.png', '["https://cdn-contents.weverseshop.io/public/shop/f01f44126107ec7669b6d0b41847899c.png"]'::jsonb, 'LIMITED', '["LIMITED"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 59, '2026-12-07 13:27:23', '2026-12-07 13:27:23')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'ENGINEER EDITION ver.') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'ENGINEER EDITION ver.', 'https://cdn-contents.weverseshop.io/public/shop/f01f44126107ec7669b6d0b41847899c.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ENH-75807-STD', 2289, 70, '{"Edition": "ENGINEER EDITION ver."}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/f01f44126107ec7669b6d0b41847899c.png', TRUE, '2026-12-07 13:27:23', '2026-12-07 13:27:23')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ILLIT] #51340 1st Single Album 'NOT CUTE ANYMORE' (Random)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ILLIT') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'albums' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '1st Single Album ''NOT CUTE ANYMORE'' (Random)', 'illit-1st-single-album-not-cute-anymore-random-51340', 'Official ILLIT merchandise (Albums) — 1st Single Album ''NOT CUTE ANYMORE'' (Random). Catalog ref #51340 (USD $14.16). Release date: 2025-11-24. Source: https://shop.weverse.io/en/shop/USD/artists/120/sales/51340', 1416, 'https://cdn-contents.weverseshop.io/public/shop/0f8d8b9a732990401290f039c5bf8abe.png', '["https://cdn-contents.weverseshop.io/public/shop/0f8d8b9a732990401290f039c5bf8abe.png"]'::jsonb, 'STANDARD', '["ALBUM"]'::jsonb, 5, '2025-11-24 00:00:00', TRUE, 0.00, 0, 166, '2026-12-07 13:24:36', '2026-12-07 13:24:36')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Random') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Random', 'https://cdn-contents.weverseshop.io/public/shop/0f8d8b9a732990401290f039c5bf8abe.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ILLIT-51340-STD', 1416, 55, '{"Edition": "Random"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/0f8d8b9a732990401290f039c5bf8abe.png', TRUE, '2026-12-07 13:24:36', '2026-12-07 13:24:36')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ILLIT] #51341 1st Single Album 'NOT CUTE ANYMORE' (Set)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ILLIT') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'albums' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, '1st Single Album ''NOT CUTE ANYMORE'' (Set)', 'illit-1st-single-album-not-cute-anymore-set-51341', 'Official ILLIT merchandise (Albums) — 1st Single Album ''NOT CUTE ANYMORE'' (Set). Catalog ref #51341 (USD $28.33). Release date: 2025-11-24. Source: https://shop.weverse.io/en/shop/USD/artists/120/sales/51341', 2833, 'https://cdn-contents.weverseshop.io/public/shop/fafa84fd73d6c07fbe411e5da2392b13.png', '["https://cdn-contents.weverseshop.io/public/shop/fafa84fd73d6c07fbe411e5da2392b13.png"]'::jsonb, 'STANDARD', '["ALBUM"]'::jsonb, 5, '2025-11-24 00:00:00', TRUE, 0.00, 0, 101, '2026-12-07 13:24:40', '2026-12-07 13:24:40')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Set') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Set', 'https://cdn-contents.weverseshop.io/public/shop/fafa84fd73d6c07fbe411e5da2392b13.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ILLIT-51341-STD', 2833, 20, '{"Edition": "Set"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/fafa84fd73d6c07fbe411e5da2392b13.png', TRUE, '2026-12-07 13:24:40', '2026-12-07 13:24:40')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [ILLIT] #75909 ILLIT 2027 SEASON'S GREETINGS
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('ILLIT') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'seasons-greetings' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'ILLIT 2027 SEASON''S GREETINGS', 'illit-illit-2027-season-s-greetings-75909', 'Official ILLIT merchandise (Season''s Greetings) — ILLIT 2027 SEASON''S GREETINGS. Catalog ref #75909 (USD $32.19). Source: https://shop.weverse.io/en/shop/USD/artists/120/sales/75909', 3219, 'https://cdn-contents.weverseshop.io/public/shop/91790248bb1c64383068c3f9d1c05340.png', '["https://cdn-contents.weverseshop.io/public/shop/91790248bb1c64383068c3f9d1c05340.png"]'::jsonb, 'STANDARD', '["SEASON''S GREETINGS"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 271, '2026-12-07 13:24:43', '2026-12-07 13:24:43')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/91790248bb1c64383068c3f9d1c05340.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-ILLIT-75909-STD', 3219, 52, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/91790248bb1c64383068c3f9d1c05340.png', TRUE, '2026-12-07 13:24:43', '2026-12-07 13:24:43')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66466 Bracelet
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Bracelet', 'katseye-bracelet-66466', 'Official KATSEYE merchandise (Accessories) — Bracelet. Catalog ref #66466 (USD $20.03). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66466', 2003, 'https://cdn-contents.weverseshop.io/public/shop/01d10abbf002048211ed479aa375f9b9.png', '["https://cdn-contents.weverseshop.io/public/shop/01d10abbf002048211ed479aa375f9b9.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 1391, '2026-12-07 13:29:47', '2026-12-07 13:29:47')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/01d10abbf002048211ed479aa375f9b9.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66466-STD', 2003, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/01d10abbf002048211ed479aa375f9b9.png', TRUE, '2026-12-07 13:29:47', '2026-12-07 13:29:47')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66467 Hair Pin
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Hair Pin', 'katseye-hair-pin-66467', 'Official KATSEYE merchandise (Accessories) — Hair Pin. Catalog ref #66467 (USD $8.58). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66467', 858, 'https://cdn-contents.weverseshop.io/public/shop/03c9d6ef12c495ff4fa00b358afc5da4.png', '["https://cdn-contents.weverseshop.io/public/shop/03c9d6ef12c495ff4fa00b358afc5da4.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 1000, '2026-12-07 13:29:50', '2026-12-07 13:29:50')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/03c9d6ef12c495ff4fa00b358afc5da4.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66467-STD', 858, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/03c9d6ef12c495ff4fa00b358afc5da4.png', TRUE, '2026-12-07 13:29:50', '2026-12-07 13:29:50')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #62523 Hoodie
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Hoodie', 'katseye-hoodie-62523', 'Official KATSEYE merchandise (Apparel) — Hoodie. Catalog ref #62523 (USD $77.98). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/62523', 7798, 'https://cdn-contents.weverseshop.io/public/shop/9a75cfc968c3be23107460e934f3805f.png', '["https://cdn-contents.weverseshop.io/public/shop/9a75cfc968c3be23107460e934f3805f.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 442, '2026-12-07 13:29:07', '2026-12-07 13:29:07')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/9a75cfc968c3be23107460e934f3805f.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-62523-M', 7798, 29, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/9a75cfc968c3be23107460e934f3805f.png', TRUE, '2026-12-07 13:29:07', '2026-12-07 13:29:07')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/9a75cfc968c3be23107460e934f3805f.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-62523-L', 7798, 24, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/9a75cfc968c3be23107460e934f3805f.png', TRUE, '2026-12-07 13:29:07', '2026-12-07 13:29:07')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/9a75cfc968c3be23107460e934f3805f.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-62523-XL', 7798, 42, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/9a75cfc968c3be23107460e934f3805f.png', TRUE, '2026-12-07 13:29:07', '2026-12-07 13:29:07')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #53284 Hoodie (Black)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Hoodie (Black)', 'katseye-hoodie-black-53284', 'Official KATSEYE merchandise (Apparel) — Hoodie (Black). Catalog ref #53284 (USD $96.58). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/53284', 9658, 'https://cdn-contents.weverseshop.io/public/shop/ce8dac7f904ecbd43eb0a80f521617df.png', '["https://cdn-contents.weverseshop.io/public/shop/ce8dac7f904ecbd43eb0a80f521617df.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 413, '2026-12-07 13:29:11', '2026-12-07 13:29:11')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/ce8dac7f904ecbd43eb0a80f521617df.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-53284-M', 9658, 31, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/ce8dac7f904ecbd43eb0a80f521617df.png', TRUE, '2026-12-07 13:29:11', '2026-12-07 13:29:11')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/ce8dac7f904ecbd43eb0a80f521617df.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-53284-L', 9658, 37, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/ce8dac7f904ecbd43eb0a80f521617df.png', TRUE, '2026-12-07 13:29:11', '2026-12-07 13:29:11')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/ce8dac7f904ecbd43eb0a80f521617df.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-53284-XL', 9658, 28, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/ce8dac7f904ecbd43eb0a80f521617df.png', TRUE, '2026-12-07 13:29:11', '2026-12-07 13:29:11')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66462 Jersey
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Jersey', 'katseye-jersey-66462', 'Official KATSEYE merchandise (Apparel) — Jersey. Catalog ref #66462 (USD $77.98). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66462', 7798, 'https://cdn-contents.weverseshop.io/public/shop/fea05e6e71c844ddea2133ec4944d526.png', '["https://cdn-contents.weverseshop.io/public/shop/fea05e6e71c844ddea2133ec4944d526.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 687, '2026-12-07 13:29:34', '2026-12-07 13:29:34')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/fea05e6e71c844ddea2133ec4944d526.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66462-M', 7798, 0, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/fea05e6e71c844ddea2133ec4944d526.png', TRUE, '2026-12-07 13:29:34', '2026-12-07 13:29:34')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/fea05e6e71c844ddea2133ec4944d526.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66462-L', 7798, 0, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/fea05e6e71c844ddea2133ec4944d526.png', TRUE, '2026-12-07 13:29:34', '2026-12-07 13:29:34')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/fea05e6e71c844ddea2133ec4944d526.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66462-XL', 7798, 0, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/fea05e6e71c844ddea2133ec4944d526.png', TRUE, '2026-12-07 13:29:34', '2026-12-07 13:29:34')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #64080 KATSEYE Silver Logo Tote Bag
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'KATSEYE Silver Logo Tote Bag', 'katseye-katseye-silver-logo-tote-bag-64080', 'Official KATSEYE merchandise (Accessories) — KATSEYE Silver Logo Tote Bag. Catalog ref #64080 (USD $45.07). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/64080', 4507, 'https://cdn-contents.weverseshop.io/public/shop/7f08a2147986e89566abce68a8ff436e.png', '["https://cdn-contents.weverseshop.io/public/shop/7f08a2147986e89566abce68a8ff436e.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 335, '2026-12-07 13:29:01', '2026-12-07 13:29:01')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/7f08a2147986e89566abce68a8ff436e.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-64080-STD', 4507, 23, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/7f08a2147986e89566abce68a8ff436e.png', TRUE, '2026-12-07 13:29:01', '2026-12-07 13:29:01')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66463 Keypad Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Keypad Keyring', 'katseye-keypad-keyring-66463', 'Official KATSEYE merchandise (Accessories) — Keypad Keyring. Catalog ref #66463 (USD $22.89). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66463', 2289, 'https://cdn-contents.weverseshop.io/public/shop/666e3e68824206467e782cde5b2cf6e0.png', '["https://cdn-contents.weverseshop.io/public/shop/666e3e68824206467e782cde5b2cf6e0.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 1234, '2026-12-07 13:29:37', '2026-12-07 13:29:37')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/666e3e68824206467e782cde5b2cf6e0.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66463-STD', 2289, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/666e3e68824206467e782cde5b2cf6e0.png', TRUE, '2026-12-07 13:29:37', '2026-12-07 13:29:37')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66461 Long Sleeve T-Shirt
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Long Sleeve T-Shirt', 'katseye-long-sleeve-t-shirt-66461', 'Official KATSEYE merchandise (Apparel) — Long Sleeve T-Shirt. Catalog ref #66461 (USD $53.65). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66461', 5365, 'https://cdn-contents.weverseshop.io/public/shop/6ed9d571402df6d4e81be8cfc118c4f5.png', '["https://cdn-contents.weverseshop.io/public/shop/6ed9d571402df6d4e81be8cfc118c4f5.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 1399, '2026-12-07 13:29:30', '2026-12-07 13:29:30')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/6ed9d571402df6d4e81be8cfc118c4f5.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66461-M', 5365, 0, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/6ed9d571402df6d4e81be8cfc118c4f5.png', TRUE, '2026-12-07 13:29:30', '2026-12-07 13:29:30')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/6ed9d571402df6d4e81be8cfc118c4f5.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66461-L', 5365, 0, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/6ed9d571402df6d4e81be8cfc118c4f5.png', TRUE, '2026-12-07 13:29:30', '2026-12-07 13:29:30')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/6ed9d571402df6d4e81be8cfc118c4f5.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66461-XL', 5365, 0, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/6ed9d571402df6d4e81be8cfc118c4f5.png', TRUE, '2026-12-07 13:29:30', '2026-12-07 13:29:30')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66468 Luggage Tag
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Luggage Tag', 'katseye-luggage-tag-66468', 'Official KATSEYE merchandise (Accessories) — Luggage Tag. Catalog ref #66468 (USD $12.87). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66468', 1287, 'https://cdn-contents.weverseshop.io/public/shop/230eabf49a74f8510a9ca8fe584ecae5.png', '["https://cdn-contents.weverseshop.io/public/shop/230eabf49a74f8510a9ca8fe584ecae5.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 637, '2026-12-07 13:29:54', '2026-12-07 13:29:54')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/230eabf49a74f8510a9ca8fe584ecae5.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66468-STD', 1287, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/230eabf49a74f8510a9ca8fe584ecae5.png', TRUE, '2026-12-07 13:29:54', '2026-12-07 13:29:54')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #67069 Official Light Stick Dream Charm
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'light-sticks' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Official Light Stick Dream Charm', 'katseye-official-light-stick-dream-charm-67069', 'Official KATSEYE merchandise (Light Sticks) — Official Light Stick Dream Charm. Catalog ref #67069 (USD $10.73). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/67069', 1073, 'https://cdn-contents.weverseshop.io/public/shop/7fcf2fa2f5d6b3deb96208cde3a53a18.png', '["https://cdn-contents.weverseshop.io/public/shop/7fcf2fa2f5d6b3deb96208cde3a53a18.png"]'::jsonb, 'STANDARD', '["LIGHT STICK"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 196, '2026-12-07 13:28:51', '2026-12-07 13:28:51')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/7fcf2fa2f5d6b3deb96208cde3a53a18.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-67069-STD', 1073, 56, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/7fcf2fa2f5d6b3deb96208cde3a53a18.png', TRUE, '2026-12-07 13:28:51', '2026-12-07 13:28:51')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #57094 PINKY UP S/S T-Shirt
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'PINKY UP S/S T-Shirt', 'katseye-pinky-up-s-s-t-shirt-57094', 'Official KATSEYE merchandise (Apparel) — PINKY UP S/S T-Shirt. Catalog ref #57094 (USD $56.52). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/57094', 5652, 'https://cdn-contents.weverseshop.io/public/shop/92f6a1dc9272bc620c44888cfee91266.png', '["https://cdn-contents.weverseshop.io/public/shop/92f6a1dc9272bc620c44888cfee91266.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 352, '2026-12-07 13:29:14', '2026-12-07 13:29:14')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/92f6a1dc9272bc620c44888cfee91266.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-57094-M', 5652, 35, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/92f6a1dc9272bc620c44888cfee91266.png', TRUE, '2026-12-07 13:29:14', '2026-12-07 13:29:14')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/92f6a1dc9272bc620c44888cfee91266.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-57094-L', 5652, 31, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/92f6a1dc9272bc620c44888cfee91266.png', TRUE, '2026-12-07 13:29:14', '2026-12-07 13:29:14')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/92f6a1dc9272bc620c44888cfee91266.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-57094-XL', 5652, 44, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/92f6a1dc9272bc620c44888cfee91266.png', TRUE, '2026-12-07 13:29:14', '2026-12-07 13:29:14')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66459 Photo Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Photo Set', 'katseye-photo-set-66459', 'Official KATSEYE merchandise (Stationery & Photo) — Photo Set. Catalog ref #66459 (USD $13.59). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66459', 1359, 'https://cdn-contents.weverseshop.io/public/shop/2dd64a4872bcf6f2b9b05d87ec39f8f1.png', '["https://cdn-contents.weverseshop.io/public/shop/2dd64a4872bcf6f2b9b05d87ec39f8f1.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 1133, '2026-12-07 13:29:24', '2026-12-07 13:29:24')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/2dd64a4872bcf6f2b9b05d87ec39f8f1.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66459-STD', 1359, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/2dd64a4872bcf6f2b9b05d87ec39f8f1.png', TRUE, '2026-12-07 13:29:24', '2026-12-07 13:29:24')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66458 Random Trading Card
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Random Trading Card', 'katseye-random-trading-card-66458', 'Official KATSEYE merchandise (Stationery & Photo) — Random Trading Card. Catalog ref #66458 (USD $4.29). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66458', 429, 'https://cdn-contents.weverseshop.io/public/shop/c180e28125c62249028acbd545c9e211.png', '["https://cdn-contents.weverseshop.io/public/shop/c180e28125c62249028acbd545c9e211.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 932, '2026-12-07 13:29:20', '2026-12-07 13:29:20')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/c180e28125c62249028acbd545c9e211.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66458-STD', 429, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/c180e28125c62249028acbd545c9e211.png', TRUE, '2026-12-07 13:29:20', '2026-12-07 13:29:20')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66464 Ring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Ring', 'katseye-ring-66464', 'Official KATSEYE merchandise (Accessories) — Ring. Catalog ref #66464 (USD $15.74). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66464', 1574, 'https://cdn-contents.weverseshop.io/public/shop/2955bd2cb058fa87a6f690ef8000cf1b.png', '["https://cdn-contents.weverseshop.io/public/shop/2955bd2cb058fa87a6f690ef8000cf1b.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 1187, '2026-12-07 13:29:40', '2026-12-07 13:29:40')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/2955bd2cb058fa87a6f690ef8000cf1b.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66464-STD', 1574, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/2955bd2cb058fa87a6f690ef8000cf1b.png', TRUE, '2026-12-07 13:29:40', '2026-12-07 13:29:40')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #28818 S/S Cropped Ringer T Shirt
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'S/S Cropped Ringer T Shirt', 'katseye-s-s-cropped-ringer-t-shirt-28818', 'Official KATSEYE merchandise (Apparel) — S/S Cropped Ringer T Shirt. Catalog ref #28818 (USD $40.64). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/28818', 4064, 'https://cdn-contents.weverseshop.io/public/shop/10b13b42d019e2184bc74809b3872e4e.png', '["https://cdn-contents.weverseshop.io/public/shop/10b13b42d019e2184bc74809b3872e4e.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 488, '2026-12-07 13:29:17', '2026-12-07 13:29:17')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/10b13b42d019e2184bc74809b3872e4e.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-28818-M', 4064, 17, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/10b13b42d019e2184bc74809b3872e4e.png', TRUE, '2026-12-07 13:29:17', '2026-12-07 13:29:17')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/10b13b42d019e2184bc74809b3872e4e.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-28818-L', 4064, 19, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/10b13b42d019e2184bc74809b3872e4e.png', TRUE, '2026-12-07 13:29:17', '2026-12-07 13:29:17')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/10b13b42d019e2184bc74809b3872e4e.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-28818-XL', 4064, 17, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/10b13b42d019e2184bc74809b3872e4e.png', TRUE, '2026-12-07 13:29:17', '2026-12-07 13:29:17')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #62522 S/S T-Shirt
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'S/S T-Shirt', 'katseye-s-s-t-shirt-62522', 'Official KATSEYE merchandise (Apparel) — S/S T-Shirt. Catalog ref #62522 (USD $46.50). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/62522', 4650, 'https://cdn-contents.weverseshop.io/public/shop/3557b52517395734c39f568d40aeeac5.png', '["https://cdn-contents.weverseshop.io/public/shop/3557b52517395734c39f568d40aeeac5.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 123, '2026-12-07 13:29:04', '2026-12-07 13:29:04')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/3557b52517395734c39f568d40aeeac5.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-62522-M', 4650, 34, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/3557b52517395734c39f568d40aeeac5.png', TRUE, '2026-12-07 13:29:04', '2026-12-07 13:29:04')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/3557b52517395734c39f568d40aeeac5.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-62522-L', 4650, 28, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/3557b52517395734c39f568d40aeeac5.png', TRUE, '2026-12-07 13:29:04', '2026-12-07 13:29:04')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/3557b52517395734c39f568d40aeeac5.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-62522-XL', 4650, 16, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/3557b52517395734c39f568d40aeeac5.png', TRUE, '2026-12-07 13:29:04', '2026-12-07 13:29:04')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66460 Short Sleeve T-Shirt
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'apparel' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Short Sleeve T-Shirt', 'katseye-short-sleeve-t-shirt-66460', 'Official KATSEYE merchandise (Apparel) — Short Sleeve T-Shirt. Catalog ref #66460 (USD $34.34). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66460', 3434, 'https://cdn-contents.weverseshop.io/public/shop/b17d45b0b389eb2ec0a2d9d05f6dbc58.png', '["https://cdn-contents.weverseshop.io/public/shop/b17d45b0b389eb2ec0a2d9d05f6dbc58.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 1018, '2026-12-07 13:29:27', '2026-12-07 13:29:27')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Size' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Size', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'M') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'M', 'https://cdn-contents.weverseshop.io/public/shop/b17d45b0b389eb2ec0a2d9d05f6dbc58.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66460-M', 3434, 0, '{"Size": "M"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/b17d45b0b389eb2ec0a2d9d05f6dbc58.png', TRUE, '2026-12-07 13:29:27', '2026-12-07 13:29:27')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'L') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'L', 'https://cdn-contents.weverseshop.io/public/shop/b17d45b0b389eb2ec0a2d9d05f6dbc58.png', 2);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66460-L', 3434, 0, '{"Size": "L"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/b17d45b0b389eb2ec0a2d9d05f6dbc58.png', TRUE, '2026-12-07 13:29:27', '2026-12-07 13:29:27')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'XL') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'XL', 'https://cdn-contents.weverseshop.io/public/shop/b17d45b0b389eb2ec0a2d9d05f6dbc58.png', 3);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66460-XL', 3434, 0, '{"Size": "XL"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/b17d45b0b389eb2ec0a2d9d05f6dbc58.png', TRUE, '2026-12-07 13:29:27', '2026-12-07 13:29:27')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #66465 Teacup Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Teacup Keyring', 'katseye-teacup-keyring-66465', 'Official KATSEYE merchandise (Home & Living) — Teacup Keyring. Catalog ref #66465 (USD $12.87). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/66465', 1287, 'https://cdn-contents.weverseshop.io/public/shop/48e1f351f7b029c237cb757887252fbe.png', '["https://cdn-contents.weverseshop.io/public/shop/48e1f351f7b029c237cb757887252fbe.png"]'::jsonb, 'STANDARD', '["SOLD OUT"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 1129, '2026-12-07 13:29:43', '2026-12-07 13:29:43')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/48e1f351f7b029c237cb757887252fbe.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-66465-STD', 1287, 0, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/48e1f351f7b029c237cb757887252fbe.png', TRUE, '2026-12-07 13:29:43', '2026-12-07 13:29:43')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #65983 WILD Holographic Member Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'WILD Holographic Member Keyring', 'katseye-wild-holographic-member-keyring-65983', 'Official KATSEYE merchandise (Accessories) — WILD Holographic Member Keyring. Catalog ref #65983 (USD $39.27). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/65983', 3927, 'https://cdn-contents.weverseshop.io/public/shop/2d71fdfaa50f144d6680c2e9310473ec.png', '["https://cdn-contents.weverseshop.io/public/shop/2d71fdfaa50f144d6680c2e9310473ec.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 374, '2026-12-07 13:28:57', '2026-12-07 13:28:57')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/2d71fdfaa50f144d6680c2e9310473ec.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-65983-STD', 3927, 59, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/2d71fdfaa50f144d6680c2e9310473ec.png', TRUE, '2026-12-07 13:28:57', '2026-12-07 13:28:57')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [KATSEYE] #65982 WILD Large Tote Bag
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('KATSEYE') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'WILD Large Tote Bag', 'katseye-wild-large-tote-bag-65982', 'Official KATSEYE merchandise (Accessories) — WILD Large Tote Bag. Catalog ref #65982 (USD $53.58). Source: https://shop.weverse.io/en/shop/USD/artists/206/sales/65982', 5358, 'https://cdn-contents.weverseshop.io/public/shop/1c2e7d00a5f35a40a99bd8d4394abe69.png', '["https://cdn-contents.weverseshop.io/public/shop/1c2e7d00a5f35a40a99bd8d4394abe69.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 92, '2026-12-07 13:28:54', '2026-12-07 13:28:54')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/1c2e7d00a5f35a40a99bd8d4394abe69.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-KATS-65982-STD', 5358, 55, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/1c2e7d00a5f35a40a99bd8d4394abe69.png', TRUE, '2026-12-07 13:28:54', '2026-12-07 13:28:54')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75234 Acrylic Stand Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Acrylic Stand Set', 'seventeen-acrylic-stand-set-75234', 'Official SEVENTEEN merchandise (Home & Living) — Acrylic Stand Set. Catalog ref #75234 (USD $22.89). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75234', 2289, 'https://cdn-contents.weverseshop.io/public/shop/2cae7044286b1cb0bb53efb451235efb.jpg', '["https://cdn-contents.weverseshop.io/public/shop/2cae7044286b1cb0bb53efb451235efb.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 351, '2026-12-07 13:25:58', '2026-12-07 13:25:58')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/2cae7044286b1cb0bb53efb451235efb.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75234-STD', 2289, 34, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/2cae7044286b1cb0bb53efb451235efb.jpg', TRUE, '2026-12-07 13:25:58', '2026-12-07 13:25:58')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75231 Bag
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Bag', 'seventeen-bag-75231', 'Official SEVENTEEN merchandise (Accessories) — Bag. Catalog ref #75231 (USD $30.76). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75231', 3076, 'https://cdn-contents.weverseshop.io/public/shop/671af030f3ad7ed719a2cd7bd36f1fa7.jpg', '["https://cdn-contents.weverseshop.io/public/shop/671af030f3ad7ed719a2cd7bd36f1fa7.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 361, '2026-12-07 13:25:29', '2026-12-07 13:25:29')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/671af030f3ad7ed719a2cd7bd36f1fa7.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75231-STD', 3076, 31, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/671af030f3ad7ed719a2cd7bd36f1fa7.jpg', TRUE, '2026-12-07 13:25:29', '2026-12-07 13:25:29')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75226 Can Badge Cover
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Can Badge Cover', 'seventeen-can-badge-cover-75226', 'Official SEVENTEEN merchandise (Accessories) — Can Badge Cover. Catalog ref #75226 (USD $11.45). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75226', 1145, 'https://cdn-contents.weverseshop.io/public/shop/edaf6a32d30ac36a59300043806fd7c7.jpg', '["https://cdn-contents.weverseshop.io/public/shop/edaf6a32d30ac36a59300043806fd7c7.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 55, '2026-12-07 13:25:09', '2026-12-07 13:25:09')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/edaf6a32d30ac36a59300043806fd7c7.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75226-STD', 1145, 52, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/edaf6a32d30ac36a59300043806fd7c7.jpg', TRUE, '2026-12-07 13:25:09', '2026-12-07 13:25:09')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #71100 DK & JEONGHAN'S "NO-CLUE" TRIP PHOTOBOOK
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'DK & JEONGHAN''S "NO-CLUE" TRIP PHOTOBOOK', 'seventeen-dk-jeonghan-s-no-clue-trip-photobook-71100', 'Official SEVENTEEN merchandise (Stationery & Photo) — DK & JEONGHAN''S "NO-CLUE" TRIP PHOTOBOOK. Catalog ref #71100 (USD $23.61). Release date: 2026-11-30. Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/71100', 2361, 'https://cdn-contents.weverseshop.io/public/shop/621aedfd85e688d6411a3887dbedd9ec.png', '["https://cdn-contents.weverseshop.io/public/shop/621aedfd85e688d6411a3887dbedd9ec.png"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, '2026-11-30 00:00:00', TRUE, 0.00, 0, 482, '2026-12-07 13:25:02', '2026-12-07 13:25:02')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/621aedfd85e688d6411a3887dbedd9ec.png', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-71100-STD', 2361, 52, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/621aedfd85e688d6411a3887dbedd9ec.png', TRUE, '2026-12-07 13:25:02', '2026-12-07 13:25:02')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75229 Hand Warmer Cushion
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'home-living' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Hand Warmer Cushion', 'seventeen-hand-warmer-cushion-75229', 'Official SEVENTEEN merchandise (Home & Living) — Hand Warmer Cushion. Catalog ref #75229 (USD $30.05). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75229', 3005, 'https://cdn-contents.weverseshop.io/public/shop/df6851edd5778eb5f298a0ee46a412b5.jpg', '["https://cdn-contents.weverseshop.io/public/shop/df6851edd5778eb5f298a0ee46a412b5.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 276, '2026-12-07 13:25:22', '2026-12-07 13:25:22')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/df6851edd5778eb5f298a0ee46a412b5.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75229-STD', 3005, 62, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/df6851edd5778eb5f298a0ee46a412b5.jpg', TRUE, '2026-12-07 13:25:22', '2026-12-07 13:25:22')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75225 Lucky Draw (Can Badge)
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Lucky Draw (Can Badge)', 'seventeen-lucky-draw-can-badge-75225', 'Official SEVENTEEN merchandise (Accessories) — Lucky Draw (Can Badge). Catalog ref #75225 (USD $4.29). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75225', 429, 'https://cdn-contents.weverseshop.io/public/shop/efa9b2e73d6935924675446446b08f46.jpg', '["https://cdn-contents.weverseshop.io/public/shop/efa9b2e73d6935924675446446b08f46.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 420, '2026-12-07 13:25:05', '2026-12-07 13:25:05')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/efa9b2e73d6935924675446446b08f46.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75225-STD', 429, 64, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/efa9b2e73d6935924675446446b08f46.jpg', TRUE, '2026-12-07 13:25:05', '2026-12-07 13:25:05')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75232 Mini Plush Pin
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Mini Plush Pin', 'seventeen-mini-plush-pin-75232', 'Official SEVENTEEN merchandise (Accessories) — Mini Plush Pin. Catalog ref #75232 (USD $12.87). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75232', 1287, 'https://cdn-contents.weverseshop.io/public/shop/0f4a7edf23fcf0ca231c96098bbdc1a2.jpg', '["https://cdn-contents.weverseshop.io/public/shop/0f4a7edf23fcf0ca231c96098bbdc1a2.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 76, '2026-12-07 13:25:51', '2026-12-07 13:25:51')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/0f4a7edf23fcf0ca231c96098bbdc1a2.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75232-STD', 1287, 50, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/0f4a7edf23fcf0ca231c96098bbdc1a2.jpg', TRUE, '2026-12-07 13:25:51', '2026-12-07 13:25:51')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75227 Plush Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Plush Keyring', 'seventeen-plush-keyring-75227', 'Official SEVENTEEN merchandise (Accessories) — Plush Keyring. Catalog ref #75227 (USD $20.03). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75227', 2003, 'https://cdn-contents.weverseshop.io/public/shop/71ff3d4b2053a3e4d4566e34ab6d992c.jpg', '["https://cdn-contents.weverseshop.io/public/shop/71ff3d4b2053a3e4d4566e34ab6d992c.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 83, '2026-12-07 13:25:15', '2026-12-07 13:25:15')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/71ff3d4b2053a3e4d4566e34ab6d992c.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75227-STD', 2003, 72, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/71ff3d4b2053a3e4d4566e34ab6d992c.jpg', TRUE, '2026-12-07 13:25:15', '2026-12-07 13:25:15')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75230 Pouch
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Pouch', 'seventeen-pouch-75230', 'Official SEVENTEEN merchandise (Accessories) — Pouch. Catalog ref #75230 (USD $22.89). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75230', 2289, 'https://cdn-contents.weverseshop.io/public/shop/2c0590ae2802f472f4eb8479459244fe.jpg', '["https://cdn-contents.weverseshop.io/public/shop/2c0590ae2802f472f4eb8479459244fe.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 402, '2026-12-07 13:25:25', '2026-12-07 13:25:25')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/2c0590ae2802f472f4eb8479459244fe.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75230-STD', 2289, 21, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/2c0590ae2802f472f4eb8479459244fe.jpg', TRUE, '2026-12-07 13:25:25', '2026-12-07 13:25:25')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75624 SEVENTEEN 2027 SEASON’S GREETINGS
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'seasons-greetings' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'SEVENTEEN 2027 SEASON’S GREETINGS', 'seventeen-seventeen-2027-season-s-greetings-75624', 'Official SEVENTEEN merchandise (Season''s Greetings) — SEVENTEEN 2027 SEASON’S GREETINGS. Catalog ref #75624 (USD $35.05). Release date: 2026-12-09. Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75624', 3505, 'https://cdn-contents.weverseshop.io/public/shop/8d30d91cf624038ff8611d8069095761.jpg', '["https://cdn-contents.weverseshop.io/public/shop/8d30d91cf624038ff8611d8069095761.jpg"]'::jsonb, 'PRE_ORDER', '["PRE-ORDER", "SEASON''S GREETINGS"]'::jsonb, 2, '2026-12-09 00:00:00', TRUE, 0.00, 0, 188, '2026-12-07 13:26:05', '2026-12-07 13:26:05')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/8d30d91cf624038ff8611d8069095761.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75624-STD', 3505, 53, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/8d30d91cf624038ff8611d8069095761.jpg', TRUE, '2026-12-07 13:26:05', '2026-12-07 13:26:05')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75494 SEVENTEEN 2027 WALL CALENDAR
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'seasons-greetings' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'SEVENTEEN 2027 WALL CALENDAR', 'seventeen-seventeen-2027-wall-calendar-75494', 'Official SEVENTEEN merchandise (Season''s Greetings) — SEVENTEEN 2027 WALL CALENDAR. Catalog ref #75494 (USD $15.74). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75494', 1574, 'https://cdn-contents.weverseshop.io/public/shop/4219a7ddf88049182228490608f7606d.jpg', '["https://cdn-contents.weverseshop.io/public/shop/4219a7ddf88049182228490608f7606d.jpg"]'::jsonb, 'STANDARD', '["SEASON''S GREETINGS"]'::jsonb, 2, NULL, TRUE, 0.00, 0, 193, '2026-12-07 13:24:58', '2026-12-07 13:24:58')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/4219a7ddf88049182228490608f7606d.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75494-STD', 1574, 30, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/4219a7ddf88049182228490608f7606d.jpg', TRUE, '2026-12-07 13:24:58', '2026-12-07 13:24:58')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75228 Snowman Keyring
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Snowman Keyring', 'seventeen-snowman-keyring-75228', 'Official SEVENTEEN merchandise (Accessories) — Snowman Keyring. Catalog ref #75228 (USD $20.03). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75228', 2003, 'https://cdn-contents.weverseshop.io/public/shop/08a05cedd155d2b9e063ad82f331d444.jpg', '["https://cdn-contents.weverseshop.io/public/shop/08a05cedd155d2b9e063ad82f331d444.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 428, '2026-12-07 13:25:18', '2026-12-07 13:25:18')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/08a05cedd155d2b9e063ad82f331d444.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75228-STD', 2003, 62, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/08a05cedd155d2b9e063ad82f331d444.jpg', TRUE, '2026-12-07 13:25:18', '2026-12-07 13:25:18')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75233 Spinning Pin Badge
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'accessories' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Spinning Pin Badge', 'seventeen-spinning-pin-badge-75233', 'Official SEVENTEEN merchandise (Accessories) — Spinning Pin Badge. Catalog ref #75233 (USD $8.58). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75233', 858, 'https://cdn-contents.weverseshop.io/public/shop/dfc09464efed7e2d99fc9b9fe729b12d.jpg', '["https://cdn-contents.weverseshop.io/public/shop/dfc09464efed7e2d99fc9b9fe729b12d.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 512, '2026-12-07 13:25:55', '2026-12-07 13:25:55')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/dfc09464efed7e2d99fc9b9fe729b12d.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75233-STD', 858, 71, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/dfc09464efed7e2d99fc9b9fe729b12d.jpg', TRUE, '2026-12-07 13:25:55', '2026-12-07 13:25:55')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

    -- [SEVENTEEN] #75235 Sticker Set
    SELECT id INTO v_fandom_id FROM public.official_fandom WHERE UPPER(name) = UPPER('SEVENTEEN') LIMIT 1;
    SELECT id INTO v_cat_id FROM public.category WHERE slug = 'stationery-photo' LIMIT 1;
    INSERT INTO public.product (fandom_id, name, slug, description, base_price, thumbnail_url, gallery_urls, sale_type, badges, max_per_order, preorder_release_at, is_published, avg_rating, review_count, sold_count, created_at, updated_at)
    VALUES (v_fandom_id, 'Sticker Set', 'seventeen-sticker-set-75235', 'Official SEVENTEEN merchandise (Stationery & Photo) — Sticker Set. Catalog ref #75235 (USD $7.15). Source: https://shop.weverse.io/en/shop/USD/artists/7/sales/75235', 715, 'https://cdn-contents.weverseshop.io/public/shop/5f9e225f1450236f51d4af99afc0b3b5.jpg', '["https://cdn-contents.weverseshop.io/public/shop/5f9e225f1450236f51d4af99afc0b3b5.jpg"]'::jsonb, 'STANDARD', '["OFFICIAL MERCH"]'::jsonb, 5, NULL, TRUE, 0.00, 0, 368, '2026-12-07 13:26:01', '2026-12-07 13:26:01')
    ON CONFLICT (slug) DO UPDATE SET
        fandom_id = EXCLUDED.fandom_id,
        name = EXCLUDED.name,
        description = EXCLUDED.description,
        base_price = EXCLUDED.base_price,
        thumbnail_url = EXCLUDED.thumbnail_url,
        gallery_urls = EXCLUDED.gallery_urls,
        sale_type = EXCLUDED.sale_type,
        badges = EXCLUDED.badges,
        max_per_order = EXCLUDED.max_per_order,
        preorder_release_at = EXCLUDED.preorder_release_at,
        is_published = TRUE,
        sold_count = EXCLUDED.sold_count,
        updated_at = CURRENT_TIMESTAMP
    RETURNING id INTO v_prod_id;

    IF v_cat_id IS NOT NULL THEN
        INSERT INTO public.product_category (category_id, product_id) VALUES (v_cat_id, v_prod_id) ON CONFLICT DO NOTHING;
    END IF;

    SELECT id INTO v_opt_id FROM public.product_option WHERE product_id = v_prod_id AND name = 'Edition' LIMIT 1;
    IF v_opt_id IS NULL THEN
        INSERT INTO public.product_option (product_id, name, "position") VALUES (v_prod_id, 'Edition', 1) RETURNING id INTO v_opt_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.product_value WHERE option_id = v_opt_id AND value = 'Standard') THEN
        INSERT INTO public.product_value (option_id, value, image, display_order) VALUES (v_opt_id, 'Standard', 'https://cdn-contents.weverseshop.io/public/shop/5f9e225f1450236f51d4af99afc0b3b5.jpg', 1);
    END IF;
    INSERT INTO public.product_sku (product_id, code, price, stock, attribute_combination, image_url, is_active, created_at, updated_at)
    VALUES (v_prod_id, 'WEV-SVT-75235-STD', 715, 54, '{"Edition": "Standard"}'::jsonb, 'https://cdn-contents.weverseshop.io/public/shop/5f9e225f1450236f51d4af99afc0b3b5.jpg', TRUE, '2026-12-07 13:26:01', '2026-12-07 13:26:01')
    ON CONFLICT (code) DO UPDATE SET product_id = EXCLUDED.product_id, price = EXCLUDED.price, stock = EXCLUDED.stock, attribute_combination = EXCLUDED.attribute_combination, image_url = EXCLUDED.image_url, is_active = TRUE, updated_at = CURRENT_TIMESTAMP;

END $$;

COMMIT;
