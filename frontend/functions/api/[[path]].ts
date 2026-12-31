interface Env {
  BACKEND_ORIGIN: string;
}

export const onRequest = async (context: { request: Request; env: Env }): Promise<Response> => {
  const origin = context.env.BACKEND_ORIGIN?.replace(/\/+$/, '');
  if (!origin) {
    return new Response(JSON.stringify({ message: 'BACKEND_ORIGIN is not configured' }), {
      status: 502,
      headers: { 'Content-Type': 'application/json' },
    });
  }

  const url = new URL(context.request.url);
  const target = `${origin}${url.pathname}${url.search}`;
  const headers = new Headers(context.request.headers);
  headers.set('X-Forwarded-Host', url.host);
  headers.set('X-Forwarded-Proto', 'https');

  const init: RequestInit = {
    method: context.request.method,
    headers,
    redirect: 'manual',
  };
  if (context.request.method !== 'GET' && context.request.method !== 'HEAD') {
    init.body = context.request.body;
  }

  return fetch(target, init);
};
