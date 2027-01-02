import { useCallback, useState } from 'react';
import type { ShortenResponse } from '../types/api';

const STORAGE_KEY = 'rapidurl:recent:v1';
const MAX_ITEMS = 10;

function loadStoredLinks(): ShortenResponse[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function useRecentLinks() {
  const [links, setLinks] = useState<ShortenResponse[]>(loadStoredLinks);

  const addLink = useCallback((item: ShortenResponse) => {
    setLinks((prev) => {
      const next = [item, ...prev.filter((x) => x.code !== item.code)].slice(0, MAX_ITEMS);
      try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
      } catch {
        // Ignore storage quota errors
      }
      return next;
    });
  }, []);

  const clearLinks = useCallback(() => {
    setLinks([]);
    try {
      localStorage.removeItem(STORAGE_KEY);
    } catch {
      // Ignore
    }
  }, []);

  const removeLink = useCallback((code: string) => {
    setLinks((prev) => {
      const next = prev.filter((x) => x.code !== code);
      try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
      } catch {
        // Ignore
      }
      return next;
    });
  }, []);

  const updateLink = useCallback((updated: ShortenResponse) => {
    setLinks((prev) => {
      const next = prev.map((x) => (x.code === updated.code ? { ...x, ...updated } : x));
      try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
      } catch {
        // Ignore
      }
      return next;
    });
  }, []);

  return { links, addLink, clearLinks, removeLink, updateLink };
}
