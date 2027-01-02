import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { gzipSync } from 'node:zlib';

const MAX_INITIAL_GZIP_BYTES = 100 * 1024; // 100 KB budget
const distDir = join(process.cwd(), 'dist');
const assetsDir = join(distDir, 'assets');

let totalGzipBytes = gzipSync(readFileSync(join(distDir, 'index.html'))).length;

for (const file of readdirSync(assetsDir)) {
  if (
    file.startsWith('AnalyticsDashboard-') ||
    file.startsWith('AuthPage-') ||
    file.startsWith('ShortResultCard-') ||
    file.startsWith('CompressionScene-') ||
    file.startsWith('QrCodeDisplay-') ||
    file.startsWith('QrCodePanel-') ||
    file.startsWith('QrDialog-')
  ) {
    continue; // Lazy-loaded chunks excluded from initial load budget
  }
  if (file.endsWith('.js') || file.endsWith('.css')) {
    totalGzipBytes += gzipSync(readFileSync(join(assetsDir, file))).length;
  }
}

const kb = (totalGzipBytes / 1024).toFixed(2);
console.log(`Initial bundle gzip size: ${kb} KB (budget: 100.00 KB)`);

if (totalGzipBytes > MAX_INITIAL_GZIP_BYTES) {
  console.error(`ERROR: Initial bundle (${kb} KB) exceeds 100.00 KB budget!`);
  process.exit(1);
}
