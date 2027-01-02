export type ProxyConfig = {
  functionName: string;
  provider: "tmdb" | "omdb";
  upstreamBaseUrl: string;
  credentialEnv: string;
  credentialPlacement: "bearer" | "query";
  allowedPath: RegExp;
  allowedQueryParams: ReadonlySet<string>;
  requestsPerMinute: number;
  maxPage: number;
};

const tmdbPath =
  /^(search\/(multi|movie|tv|person|company)|discover\/(movie|tv)|trending\/all\/week|find\/tt[0-9]+|movie\/[0-9]+(\/(watch\/providers|release_dates|credits|external_ids|recommendations))?|tv\/[0-9]+(\/(watch\/providers|credits|external_ids|recommendations|season\/[0-9]+))?|person\/[0-9]+(\/(external_ids|tv_credits|movie_credits))?|collection\/[0-9]+)$/;

export const tmdbProxy: ProxyConfig = {
  functionName: "tmdb-proxy",
  provider: "tmdb",
  upstreamBaseUrl: "https://api.themoviedb.org/3/",
  credentialEnv: "TMDB_ACCESS_TOKEN",
  credentialPlacement: "bearer",
  allowedPath: tmdbPath,
  allowedQueryParams: new Set([
    "append_to_response",
    "external_source",
    "first_air_date.gte",
    "first_air_date.lte",
    "language",
    "page",
    "primary_release_date.gte",
    "primary_release_date.lte",
    "query",
    "sort_by",
    "vote_count.gte",
    "watch_region",
    "with_companies",
    "with_people",
    "with_watch_providers",
    "year",
  ]),
  requestsPerMinute: 120,
  maxPage: 500,
};

export const omdbProxy: ProxyConfig = {
  functionName: "omdb-proxy",
  provider: "omdb",
  upstreamBaseUrl: "https://www.omdbapi.com/",
  credentialEnv: "OMDB_API_KEY",
  credentialPlacement: "query",
  allowedPath: /^$/,
  allowedQueryParams: new Set(["i", "page", "plot", "s", "t", "type", "y"]),
  requestsPerMinute: 30,
  maxPage: 100,
};

export function extractFunctionPath(
  pathname: string,
  functionName: string,
): string | null {
  const prefixes = [
    `/functions/v1/${functionName}`,
    `/${functionName}`,
  ];
  const prefix = prefixes.find((candidate) =>
    pathname === candidate || pathname.startsWith(`${candidate}/`)
  );
  if (!prefix) return null;
  return pathname.slice(prefix.length).replace(/^\/+/, "").replace(/\/+$/, "");
}

export function copyAllowedQueryParams(
  source: URLSearchParams,
  allowed: ReadonlySet<string>,
  maxPage: number,
): URLSearchParams | null {
  const result = new URLSearchParams();
  const seen = new Set<string>();

  for (const [key, value] of source) {
    if (!allowed.has(key) || seen.has(key) || value.length > 256) return null;
    if (key === "page") {
      const page = Number(value);
      if (!Number.isInteger(page) || page < 1 || page > maxPage) return null;
    }
    seen.add(key);
    result.append(key, value);
  }

  return result;
}

function jsonResponse(
  status: number,
  body: Record<string, string>,
  extraHeaders: Record<string, string> = {},
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...extraHeaders,
    },
  });
}

function getClientIp(request: Request): string | null {
  const forwardedFor = request.headers.get("x-forwarded-for");
  const ip = forwardedFor?.split(",").map((value) => value.trim()).at(-1);
  return ip && ip.length <= 64 && /^[0-9a-fA-F:.]+$/.test(ip) ? ip : null;
}

async function hashRateLimitKey(provider: string, ip: string, salt: string) {
  const input = new TextEncoder().encode(`${provider}:${salt}:${ip}`);
  const digest = await crypto.subtle.digest("SHA-256", input);
  return `${provider}:${Array.from(new Uint8Array(digest), (byte) =>
    byte.toString(16).padStart(2, "0")
  ).join("")}`;
}

async function consumeRateLimit(
  request: Request,
  config: ProxyConfig,
): Promise<boolean> {
  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const ip = getClientIp(request);
  if (!supabaseUrl || !serviceRoleKey || !ip) {
    throw new Error("Rate-limit configuration or client IP is unavailable");
  }

  const key = await hashRateLimitKey(config.provider, ip, serviceRoleKey);
  const response = await fetch(
    `${supabaseUrl.replace(/\/+$/, "")}/rest/v1/rpc/consume_api_proxy_rate_limit`,
    {
      method: "POST",
      headers: {
        apikey: serviceRoleKey,
        Authorization: `Bearer ${serviceRoleKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        p_key: key,
        p_limit: config.requestsPerMinute,
        p_window_seconds: 60,
      }),
    },
  );
  if (!response.ok) {
    throw new Error(`Rate-limit RPC returned HTTP ${response.status}`);
  }

  const allowed: unknown = await response.json();
  if (typeof allowed !== "boolean") {
    throw new Error("Rate-limit RPC returned an invalid response");
  }
  return allowed;
}

export async function handleProxyRequest(
  request: Request,
  config: ProxyConfig,
): Promise<Response> {
  if (request.method !== "GET") {
    return jsonResponse(405, { error: "method_not_allowed" }, { Allow: "GET" });
  }

  const requestUrl = new URL(request.url);
  const path = extractFunctionPath(requestUrl.pathname, config.functionName);
  if (path === null || !config.allowedPath.test(path)) {
    return jsonResponse(404, { error: "not_found" });
  }

  const query = copyAllowedQueryParams(
    requestUrl.searchParams,
    config.allowedQueryParams,
    config.maxPage,
  );
  if (query === null) {
    return jsonResponse(400, { error: "invalid_query" });
  }

  const credential = Deno.env.get(config.credentialEnv);
  if (!credential) {
    console.error(`Missing required secret ${config.credentialEnv}`);
    return jsonResponse(503, { error: "proxy_not_configured" });
  }

  let allowed: boolean;
  try {
    allowed = await consumeRateLimit(request, config);
  } catch (error) {
    console.error("Rate-limit check failed", error);
    return jsonResponse(503, { error: "rate_limit_unavailable" });
  }
  if (!allowed) {
    return jsonResponse(429, { error: "rate_limit_exceeded" }, {
      "Retry-After": "60",
    });
  }

  const upstreamUrl = new URL(path, config.upstreamBaseUrl);
  query.forEach((value, key) => upstreamUrl.searchParams.set(key, value));
  const headers = new Headers({ Accept: "application/json" });
  if (config.credentialPlacement === "bearer") {
    headers.set("Authorization", `Bearer ${credential}`);
  } else {
    upstreamUrl.searchParams.set("apikey", credential);
  }

  let upstreamResponse: Response;
  try {
    upstreamResponse = await fetch(upstreamUrl, {
      headers,
      signal: AbortSignal.timeout(8_000),
    });
  } catch (error) {
    console.error(`${config.provider} upstream request failed`, error);
    return jsonResponse(502, { error: "upstream_unavailable" });
  }

  const responseHeaders = new Headers({
    "Content-Type": upstreamResponse.headers.get("content-type") ??
      "application/json",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
  });
  const retryAfter = upstreamResponse.headers.get("retry-after");
  if (retryAfter) responseHeaders.set("Retry-After", retryAfter);

  return new Response(upstreamResponse.body, {
    status: upstreamResponse.status,
    headers: responseHeaders,
  });
}
