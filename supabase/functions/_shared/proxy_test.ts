import {
  copyAllowedQueryParams,
  extractFunctionPath,
  omdbProxy,
  tmdbProxy,
} from "./proxy.ts";

Deno.test("TMDB proxy extracts only its own function route", () => {
  if (
    extractFunctionPath(
      "/functions/v1/tmdb-proxy/movie/123",
      "tmdb-proxy",
    ) !== "movie/123"
  ) {
    throw new Error("Expected TMDB movie path to be extracted");
  }
  if (
    extractFunctionPath("/functions/v1/omdb-proxy/", "tmdb-proxy") !== null
  ) {
    throw new Error("Expected unrelated function path to be rejected");
  }
  if (
    extractFunctionPath("/tmdb-proxy/movie/123", "tmdb-proxy") !== "movie/123"
  ) {
    throw new Error("Expected Supabase's internal route to be extracted");
  }
});

Deno.test("TMDB proxy allows app endpoints and rejects arbitrary paths", () => {
  if (!tmdbProxy.allowedPath.test("movie/123/watch/providers")) {
    throw new Error("Expected watch providers endpoint to be allowed");
  }
  if (tmdbProxy.allowedPath.test("configuration")) {
    throw new Error("Expected unneeded TMDB endpoint to be rejected");
  }
});

Deno.test("OMDb proxy accepts only its root endpoint", () => {
  if (!omdbProxy.allowedPath.test("")) {
    throw new Error("Expected OMDb root endpoint to be allowed");
  }
  if (omdbProxy.allowedPath.test("admin")) {
    throw new Error("Expected OMDb subpaths to be rejected");
  }
});

Deno.test("query validation preserves allowed values and rejects unsafe input", () => {
  const valid = copyAllowedQueryParams(
    new URLSearchParams("query=La+chica+zurda&page=2"),
    tmdbProxy.allowedQueryParams,
    tmdbProxy.maxPage,
  );
  if (valid?.get("query") !== "La chica zurda" || valid.get("page") !== "2") {
    throw new Error("Expected allowed TMDB parameters to be preserved");
  }

  const unknown = copyAllowedQueryParams(
    new URLSearchParams("api_key=unexpected"),
    tmdbProxy.allowedQueryParams,
    tmdbProxy.maxPage,
  );
  if (unknown !== null) throw new Error("Expected unknown parameter rejection");

  const excessivePage = copyAllowedQueryParams(
    new URLSearchParams("page=501"),
    tmdbProxy.allowedQueryParams,
    tmdbProxy.maxPage,
  );
  if (excessivePage !== null) throw new Error("Expected excessive page rejection");
});

Deno.test("query validation rejects duplicate keys and oversized pages", () => {
  const duplicate = copyAllowedQueryParams(
    new URLSearchParams("page=1&page=2"),
    tmdbProxy.allowedQueryParams,
    tmdbProxy.maxPage,
  );
  if (duplicate !== null) throw new Error("Expected duplicate key rejection");

  const excessiveOmdbPage = copyAllowedQueryParams(
    new URLSearchParams("page=101"),
    omdbProxy.allowedQueryParams,
    omdbProxy.maxPage,
  );
  if (excessiveOmdbPage !== null) {
    throw new Error("Expected excessive OMDb page rejection");
  }
});
