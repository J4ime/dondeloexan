CREATE TABLE IF NOT EXISTS public.api_proxy_rate_limits (
    rate_key TEXT PRIMARY KEY,
    window_started_at TIMESTAMPTZ NOT NULL,
    request_count INTEGER NOT NULL CHECK (request_count > 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS api_proxy_rate_limits_updated_at_idx
    ON public.api_proxy_rate_limits (updated_at);

ALTER TABLE public.api_proxy_rate_limits ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.api_proxy_rate_limits FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION public.consume_api_proxy_rate_limit(
    p_key TEXT,
    p_limit INTEGER,
    p_window_seconds INTEGER
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    request_allowed BOOLEAN;
BEGIN
    IF p_key IS NULL
       OR p_key !~ '^(tmdb|omdb):[a-f0-9]{64}$'
       OR p_limit IS NULL
       OR p_limit < 1
       OR p_window_seconds IS NULL
       OR p_window_seconds < 1 THEN
        RAISE EXCEPTION 'Invalid rate-limit request';
    END IF;

    DELETE FROM public.api_proxy_rate_limits
    WHERE updated_at < now() - INTERVAL '1 day';

    INSERT INTO public.api_proxy_rate_limits AS current_limit (
        rate_key,
        window_started_at,
        request_count,
        updated_at
    )
    VALUES (p_key, now(), 1, now())
    ON CONFLICT (rate_key) DO UPDATE
    SET
        window_started_at = CASE
            WHEN current_limit.window_started_at
                <= now() - make_interval(secs => p_window_seconds)
            THEN now()
            ELSE current_limit.window_started_at
        END,
        request_count = CASE
            WHEN current_limit.window_started_at
                <= now() - make_interval(secs => p_window_seconds)
            THEN 1
            ELSE current_limit.request_count + 1
        END,
        updated_at = now()
    RETURNING request_count <= p_limit INTO request_allowed;

    RETURN request_allowed;
END;
$$;

REVOKE ALL ON FUNCTION public.consume_api_proxy_rate_limit(TEXT, INTEGER, INTEGER)
    FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.consume_api_proxy_rate_limit(TEXT, INTEGER, INTEGER)
    TO service_role;
