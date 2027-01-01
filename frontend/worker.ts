interface Env {
  ASSETS: { fetch: (req: Request) => Promise<Response> };
  BACKEND_ORIGIN: string;
}

const SPA_ROUTES = new Set(['/', '/login', '/register', '/dashboard']);
const SHORT_CODE_RE = /^\/[0-9a-zA-Z_-]{1,16}$/;

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    const origin = env.BACKEND_ORIGIN?.replace(/\/+$/, '');

    const isApi = url.pathname.startsWith('/api/');
    const isShortCode =
      request.method === 'GET' &&
      !SPA_ROUTES.has(url.pathname) &&
      !url.pathname.startsWith('/dashboard/') &&
      !url.pathname.startsWith('/assets/') &&
      SHORT_CODE_RE.test(url.pathname);

    if ((isApi || isShortCode) && origin) {
      const headers = new Headers(request.headers);
      headers.set('X-Forwarded-Host', url.host);
      headers.set('X-Forwarded-Proto', 'https');

      const init: RequestInit = {
        method: request.method,
        headers,
        redirect: 'manual',
      };
      if (request.method !== 'GET' && request.method !== 'HEAD') {
        init.body = request.body;
      }
      return fetch(`${origin}${url.pathname}${url.search}`, init);
    }

    return env.ASSETS.fetch(request);
  },
};
