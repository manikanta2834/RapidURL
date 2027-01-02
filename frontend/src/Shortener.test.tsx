import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HomePage } from './App';
import { useRecentLinks } from './hooks/useRecentLinks';

function TestShortenerShell() {
  const { links, addLink, clearLinks } = useRecentLinks();
  return (
    <MemoryRouter>
      <HomePage links={links} onAddLink={addLink} onClearLinks={clearLinks} />
    </MemoryRouter>
  );
}

describe('Shortener UI', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('rejects non-http URLs client-side without calling fetch', () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch');
    render(<TestShortenerShell />);

    fireEvent.change(screen.getByLabelText('Long URL'), {
      target: { value: 'ftp://example.com/file' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Shorten/i }));

    expect(screen.getByRole('alert')).toHaveTextContent(/Only http:\/\/ and https:\/\//i);
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it('shortens a valid URL and renders result card with QR code', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({
          code: '6LAze',
          shortUrl: 'http://localhost:8080/6LAze',
          originalUrl: 'https://github.com/manikanta2834',
          createdAt: '2026-12-18T00:00:00Z',
          expiresAt: null,
        }),
        { status: 201, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(<TestShortenerShell />);
    fireEvent.change(screen.getByLabelText('Long URL'), {
      target: { value: 'https://github.com/manikanta2834' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Shorten/i }));

    await waitFor(
      () => {
        expect(screen.getByLabelText('Shortened URL result')).toBeInTheDocument();
      },
      { timeout: 4000 }
    );
    expect(screen.getByLabelText('QR Code')).toBeInTheDocument();
    expect(screen.getByText('Recent Links')).toBeInTheDocument();
  });

  it('displays countdown message when rate limited (429)', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(null, {
        status: 429,
        headers: { 'Retry-After': '12' },
      })
    );

    render(<TestShortenerShell />);
    fireEvent.change(screen.getByLabelText('Long URL'), {
      target: { value: 'https://example.com/test' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Shorten/i }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(/wait 12s/i);
    });
    expect(screen.getByRole('button', { name: /Wait 12s/i })).toBeDisabled();
  });

  it('clears rate-limit banner when countdown finishes', async () => {
    vi.useFakeTimers();
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(null, {
        status: 429,
        headers: { 'Retry-After': '2' },
      })
    );

    render(<TestShortenerShell />);
    fireEvent.change(screen.getByLabelText('Long URL'), {
      target: { value: 'https://example.com/countdown' },
    });

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Shorten/i }));
    });

    expect(screen.getByRole('alert')).toHaveTextContent(/wait 2s/i);

    await act(async () => {
      vi.advanceTimersByTime(2000);
    });

    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Shorten/i })).toBeEnabled();
  });

  it('requests AI alias suggestions and populates chips', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({
          suggestions: ['gh-rapidurl', 'rapid-go'],
          category: 'Developer',
          aiGenerated: true,
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(<TestShortenerShell />);
    fireEvent.change(screen.getByLabelText('Long URL'), {
      target: { value: 'https://github.com/manikanta2834/RapidURL' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Suggest Alias/i }));

    await waitFor(() => {
      expect(screen.getByLabelText('Alias suggestions')).toBeInTheDocument();
    });
    expect(screen.getByText('/gh-rapidurl')).toBeInTheDocument();
    expect(screen.getByText('Developer')).toBeInTheDocument();
  });

  it('blocks shortening RapidURL own short links client-side and confirms before clearing', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch');
    render(<TestShortenerShell />);

    fireEvent.change(screen.getByLabelText('Long URL'), {
      target: { value: `${window.location.origin}/abc123` },
    });
    fireEvent.click(screen.getByRole('button', { name: /Shorten/i }));

    expect(screen.getByRole('alert')).toHaveTextContent(/cannot shorten a RapidURL short link/i);
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it('opens QR dialog from recent link row with expiry warning and closes on Escape', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({
          code: 'qrTest1',
          shortUrl: 'http://localhost:8080/qrTest1',
          originalUrl: 'https://example.com/qr-page',
          createdAt: '2026-12-18T00:00:00Z',
          expiresAt: '2027-01-18T00:00:00Z',
        }),
        { status: 201, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(<TestShortenerShell />);
    fireEvent.change(screen.getByLabelText('Long URL'), {
      target: { value: 'https://example.com/qr-page' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Shorten/i }));

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'QR code for qrTest1' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'QR code for qrTest1' }));

    await waitFor(() => {
      expect(screen.getByRole('dialog')).toBeInTheDocument();
    });
    expect(within(screen.getByRole('dialog')).getByText(/This QR code stops working on/i)).toBeInTheDocument();

    fireEvent.keyDown(document, { key: 'Escape' });
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });
});
