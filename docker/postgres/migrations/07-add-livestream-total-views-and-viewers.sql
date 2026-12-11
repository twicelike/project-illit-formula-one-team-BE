ALTER TABLE public.livestream
    ADD COLUMN IF NOT EXISTS total_views INTEGER NOT NULL DEFAULT 0;

UPDATE public.livestream
SET total_views = COALESCE(peak_viewers, 0)
WHERE total_views = 0 AND COALESCE(peak_viewers, 0) > 0;

CREATE TABLE IF NOT EXISTS public.livestream_viewer (
    livestream_id INTEGER NOT NULL REFERENCES public.livestream(id) ON DELETE CASCADE,
    viewer_key VARCHAR(120) NOT NULL,
    first_joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_seen_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (livestream_id, viewer_key)
);

CREATE INDEX IF NOT EXISTS idx_livestream_viewer_live_id
    ON public.livestream_viewer (livestream_id);
