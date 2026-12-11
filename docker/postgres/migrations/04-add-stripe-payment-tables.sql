-- Add Stripe payment tracking table and Stripe session/payment_intent columns on "order"
-- Idempotent migration for smedia PostgreSQL
BEGIN;

CREATE TABLE IF NOT EXISTS public.payment_attempt (
    id BIGSERIAL PRIMARY KEY,
    user_id INTEGER NOT NULL REFERENCES public."user"(id) ON DELETE CASCADE,
    provider VARCHAR(30) NOT NULL DEFAULT 'STRIPE',
    reference_type VARCHAR(30) NOT NULL,
    reference_id BIGINT,
    pack_id VARCHAR(60),
    checkout_session_id VARCHAR(120) NOT NULL UNIQUE,
    payment_intent_id VARCHAR(120),
    idempotency_key VARCHAR(120),
    amount_cents INTEGER NOT NULL,
    currency VARCHAR(10) NOT NULL DEFAULT 'usd',
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    checkout_url TEXT,
    failure_reason TEXT,
    expires_at TIMESTAMP WITHOUT TIME ZONE,
    completed_at TIMESTAMP WITHOUT TIME ZONE,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITHOUT TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_payment_attempt_ref
    ON public.payment_attempt (reference_type, reference_id);

CREATE INDEX IF NOT EXISTS idx_payment_attempt_user_created
    ON public.payment_attempt (user_id, created_at DESC);

ALTER TABLE public."order"
    ADD COLUMN IF NOT EXISTS stripe_checkout_session_id VARCHAR(120);

ALTER TABLE public."order"
    ADD COLUMN IF NOT EXISTS stripe_payment_intent_id VARCHAR(120);

COMMIT;
