import { handleProxyRequest, omdbProxy } from "../_shared/proxy.ts";

Deno.serve((request) => handleProxyRequest(request, omdbProxy));
