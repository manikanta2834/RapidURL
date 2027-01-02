const MAX_URL_LENGTH = 2048;

export function validateHttpUrl(raw: string): string | null {
  const trimmed = raw.trim();
  if (!trimmed) {
    return 'Please enter a URL to shorten.';
  }
  if (trimmed.length > MAX_URL_LENGTH) {
    return `URL must not exceed ${MAX_URL_LENGTH} characters.`;
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
      return 'Only http:// and https:// URLs are supported.';
    }
    if (!parsed.hostname) {
      return 'URL must include a valid hostname.';
    }
    if (parsed.username || parsed.password) {
      return 'URL must not contain embedded credentials.';
    }
    if (
      typeof window !== 'undefined' &&
      window.location?.host &&
      parsed.host.toLowerCase() === window.location.host.toLowerCase()
    ) {
      return 'You cannot shorten a RapidURL short link.';
    }
    return null;
  } catch {
    return 'Please enter a valid URL (e.g. https://example.com/path).';
  }
}
