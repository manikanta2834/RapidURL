import { copyToClipboard } from './clipboard';

function triggerDownload(blob: Blob, filename: string): void {
  const href = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = href;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(href);
}

export function downloadQrSvg(svg: SVGSVGElement, filename: string): void {
  const serialized = new XMLSerializer().serializeToString(svg);
  const blob = new Blob([serialized], { type: 'image/svg+xml;charset=utf-8' });
  triggerDownload(blob, filename);
}

export function svgToPngBlob(
  svg: SVGSVGElement,
  sizePx = 1024,
  bgColor = '#FFFFFF'
): Promise<Blob> {
  return new Promise((resolve, reject) => {
    const serialized = new XMLSerializer().serializeToString(svg);
    const svgBlob = new Blob([serialized], { type: 'image/svg+xml;charset=utf-8' });
    const url = URL.createObjectURL(svgBlob);
    const img = new Image();

    img.onload = () => {
      try {
        const canvas = document.createElement('canvas');
        canvas.width = sizePx;
        canvas.height = sizePx;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          URL.revokeObjectURL(url);
          reject(new Error('Canvas 2D context is unavailable.'));
          return;
        }
        ctx.fillStyle = bgColor;
        ctx.fillRect(0, 0, sizePx, sizePx);
        ctx.drawImage(img, 0, 0, sizePx, sizePx);
        canvas.toBlob((pngBlob) => {
          URL.revokeObjectURL(url);
          if (pngBlob) {
            resolve(pngBlob);
          } else {
            reject(new Error('Unable to encode PNG image.'));
          }
        }, 'image/png');
      } catch (err) {
        URL.revokeObjectURL(url);
        reject(err instanceof Error ? err : new Error('PNG export failed.'));
      }
    };

    img.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error('Unable to render QR SVG to image.'));
    };

    img.src = url;
  });
}

export async function downloadQrPng(
  svg: SVGSVGElement,
  filename: string,
  sizePx = 1024,
  bgColor = '#FFFFFF'
): Promise<void> {
  const blob = await svgToPngBlob(svg, sizePx, bgColor);
  triggerDownload(blob, filename);
}

export async function copyQrImage(
  svg: SVGSVGElement,
  bgColor = '#FFFFFF'
): Promise<'copied' | 'unsupported'> {
  if (
    typeof navigator === 'undefined' ||
    !navigator.clipboard?.write ||
    typeof ClipboardItem === 'undefined'
  ) {
    return 'unsupported';
  }
  const blob = await svgToPngBlob(svg, 1024, bgColor);
  await navigator.clipboard.write([new ClipboardItem({ 'image/png': blob })]);
  return 'copied';
}

export async function shareShortLink(
  url: string,
  title: string
): Promise<'shared' | 'copied' | 'failed'> {
  if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
    try {
      await navigator.share({ title, url });
      return 'shared';
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') {
        return 'shared';
      }
    }
  }
  const ok = await copyToClipboard(url);
  return ok ? 'copied' : 'failed';
}
