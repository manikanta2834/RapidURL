interface Env {
  BACKEND_ORIGIN: string;
}

const SPA_ROUTES = new Set(['login', 'register', 'dashboard', 'favicon.ico']);
const SHORT_CODE_RE = /^[0-9a-zA-Z_-]{1,16}$/;

export const onRequestGet = async (context: {
  request: Request;
  env: Env;
  params: { code?: string };
  next: () => Promise<Response>;
}): Promise<Response> => {
  const code = context.params.code ?? '';
  if (!code || SPA_ROUTES.has(code) || !SHORT_CODE_RE.test(code)) {
    return context.next();
  }

  const origin = context.env.BACKEND_ORIGIN?.replace(/\/+$/, '');
  if (!origin) {
    return context.next();
  }

  const url = new URL(context.request.url);
  const headers = new Headers(context.request.headers);
  headers.set('X-Forwarded-Host', url.host);
  headers.set('X-Forwarded-Proto', 'https');

  return fetch(`${origin}/${code}${url.search}`, {
    method: 'GET',
    headers,
    redirect: 'manual',
  });
};
