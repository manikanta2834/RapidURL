# Free 24/7 Cloud Deployment Guide (\$0 / No Credit Card)

Deploy RapidURL 24/7 on free managed tiers:
- **PostgreSQL:** [Neon](https://neon.tech) (Free tier)
- **Redis:** [Upstash](https://upstash.com) (Free tier, TLS enabled)
- **Backend API:** [Koyeb](https://www.koyeb.com) or [Render](https://render.com) (Free Web Service using `Dockerfile.cloud`)
- **Frontend & Edge Proxy:** [Cloudflare Pages](https://pages.cloudflare.com) (`frontend/` + Pages Functions in `frontend/functions/`)

---

## Step 1: Create Free PostgreSQL (Neon)
1. Create a free project in **Neon** (`shortener` database).
2. Copy the connection details:
   - `POSTGRES_HOST` (e.g., `ep-xxx.us-east-2.aws.neon.tech`)
   - `POSTGRES_PORT=5432`
   - `POSTGRES_DB=shortener` (or `neondb`)
   - `POSTGRES_USER` & `POSTGRES_PASSWORD`
   - `POSTGRES_SSL_MODE=require`

## Step 2: Create Free Redis (Upstash)
1. Create a free Redis database in **Upstash**.
2. Copy:
   - `REDIS_HOST` (e.g., `xxx.upstash.io`)
   - `REDIS_PORT=6379`
   - `REDIS_PASSWORD`
   - `REDIS_SSL_ENABLED=true`

## Step 3: Deploy Backend (Koyeb or Render)
1. Connect your GitHub repo `manikanta2834/RapidURL`.
2. Set **Dockerfile path** to `Dockerfile.cloud`.
3. Add Environment Variables:
   - `SPRING_PROFILES_ACTIVE=prod`
   - `APP_BASE_URL=https://<your-pages-project>.pages.dev` *(update after Step 4)*
   - `AUTH_COOKIE_SECURE=true`
   - `JWT_SECRET=<random-32+-char-secret>`
   - `ANALYTICS_IP_HASH_SALT=<random-16+-char-salt>`
   - `POSTGRES_HOST`, `POSTGRES_PORT=5432`, `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_SSL_MODE=require`
   - `REDIS_HOST`, `REDIS_PORT=6379`, `REDIS_PASSWORD`, `REDIS_SSL_ENABLED=true`
   - `TRUSTED_PROXY_CIDRS=0.0.0.0/0,::/0` *(Cloudflare Pages / PaaS proxies)*
   - `GEMINI_API_KEY=<optional>`
4. Deploy and copy your backend URL (e.g., `https://rapidurl-api.koyeb.app`).

## Step 4: Deploy Frontend on Cloudflare Pages
1. In **Cloudflare Dashboard -> Workers & Pages -> Create -> Pages -> Connect to Git**, select `manikanta2834/RapidURL`.
2. Set build settings:
   - **Root directory:** `frontend`
   - **Build command:** `npm run build`
   - **Build output directory:** `dist`
3. In **Settings -> Environment Variables**, add:
   - `BACKEND_ORIGIN=https://rapidurl-api.koyeb.app` *(your Step 3 URL, no trailing slash)*
4. Deploy! Cloudflare Pages automatically bundles `frontend/functions/` so `/api/*` and `/{code}` proxy seamlessly on the same `https://<your-pages-project>.pages.dev` origin.
5. Update `APP_BASE_URL` in Step 3 to `https://<your-pages-project>.pages.dev`.
