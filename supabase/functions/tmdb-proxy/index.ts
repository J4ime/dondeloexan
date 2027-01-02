import { handleProxyRequest, tmdbProxy } from "../_shared/proxy.ts";

Deno.serve((request) => handleProxyRequest(request, tmdbProxy));
