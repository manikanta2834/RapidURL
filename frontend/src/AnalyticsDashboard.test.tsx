import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import AnalyticsDashboard from './pages/AnalyticsDashboard';

describe('AnalyticsDashboard', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('renders KPIs, daily chart, and recent activity for a short code', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({
          shortCode: '6LAze',
          totalClicks: 15,
          dailyClicks: [{ date: '2026-12-18', clicks: 15 }],
          recentActivity: [
            {
              eventId: '550e8400-e29b-41d4-a716-446655440000',
              timestamp: '2026-12-18T00:05:00Z',
              referrer: 'https://github.com',
              userAgent: 'Mozilla/5.0',
            },
          ],
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(
      <MemoryRouter initialEntries={['/dashboard/6LAze']}>
        <Routes>
          <Route path="/dashboard/:code" element={<AnalyticsDashboard onDeleted={vi.fn()} />} />
        </Routes>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('Total Clicks')).toBeInTheDocument();
    });
    expect(screen.getByLabelText('Daily clicks bar chart')).toBeInTheDocument();
    expect(screen.getByText('https://github.com')).toBeInTheDocument();
  });

  it('displays error banner when short code is not found (404)', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({ message: 'Short URL not found for code: nope' }),
        { status: 404, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(
      <MemoryRouter initialEntries={['/dashboard/nope']}>
        <Routes>
          <Route path="/dashboard/:code" element={<AnalyticsDashboard onDeleted={vi.fn()} />} />
        </Routes>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(/Short URL not found/i);
    });
    expect(screen.queryByRole('button', { name: /Delete Link/i })).not.toBeInTheDocument();
  });

  it('deletes link after confirmation and invokes onDeleted', async () => {
    const onDeleted = vi.fn();
    const fetchMock = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            shortCode: '6LAze',
            totalClicks: 0,
            dailyClicks: [],
            recentActivity: [],
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        )
      )
      .mockResolvedValueOnce(new Response(null, { status: 204 }));

    render(
      <MemoryRouter initialEntries={['/dashboard/6LAze']}>
        <Routes>
          <Route path="/" element={<div>Home</div>} />
          <Route path="/dashboard/:code" element={<AnalyticsDashboard onDeleted={onDeleted} />} />
        </Routes>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Delete Link/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Delete Link/i }));
    expect(screen.getByRole('button', { name: /Cancel/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Confirm Delete/i }));

    await waitFor(() => {
      expect(screen.getByText('Home')).toBeInTheDocument();
    });
    expect(onDeleted).toHaveBeenCalledWith('6LAze');
    expect(fetchMock).toHaveBeenLastCalledWith('/api/v1/urls/6LAze', { method: 'DELETE' });
  });

  it('loads AI Traffic Summary when AI Insights is clicked', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            shortCode: '6LAze',
            totalClicks: 20,
            dailyClicks: [{ date: '2026-12-21', clicks: 20 }],
            recentActivity: [],
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        )
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            shortCode: '6LAze',
            summary: 'Traffic peaked with 20 clicks today.',
            aiGenerated: true,
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        )
      );

    render(
      <MemoryRouter initialEntries={['/dashboard/6LAze']}>
        <Routes>
          <Route path="/dashboard/:code" element={<AnalyticsDashboard onDeleted={vi.fn()} />} />
        </Routes>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /AI Insights/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /AI Insights/i }));

    await waitFor(() => {
      expect(screen.getByLabelText('AI Traffic Summary')).toHaveTextContent(
        'Traffic peaked with 20 clicks today.'
      );
    });
  });

  it('renders Analytics overview, filters links, and edits destination via PATCH', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = typeof input === 'string' ? input : input.toString();
      if (url.startsWith('/api/v1/urls/me')) {
        return new Response(
          JSON.stringify({
            items: [
              {
                code: 'act1',
                shortUrl: 'http://localhost:8080/act1',
                originalUrl: 'https://example.com/active',
                createdAt: '2026-12-20T00:00:00Z',
                expiresAt: '2099-01-01T00:00:00Z',
                totalClicks: 42,
              },
              {
                code: 'exp1',
                shortUrl: 'http://localhost:8080/exp1',
                originalUrl: 'https://example.com/expired',
                createdAt: '2026-12-10T00:00:00Z',
                expiresAt: '2020-01-01T00:00:00Z',
                totalClicks: 5,
              },
            ],
            page: 0,
            size: 50,
            totalElements: 2,
            totalPages: 1,
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url === '/api/v1/urls/act1') {
        return new Response(
          JSON.stringify({
            code: 'act1',
            shortUrl: 'http://localhost:8080/act1',
            originalUrl: 'https://example.com/updated',
            createdAt: '2026-12-20T00:00:00Z',
            expiresAt: null,
            totalClicks: 42,
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      return new Response(null, { status: 404 });
    });

    render(
      <MemoryRouter initialEntries={['/dashboard']}>
        <Routes>
          <Route path="/dashboard" element={<AnalyticsDashboard onDeleted={vi.fn()} />} />
        </Routes>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByLabelText('Links overview summary')).toBeInTheDocument();
    });
    expect(screen.getByText('47')).toBeInTheDocument(); // Total Clicks (42 + 5)

    // Filter to Expired only
    fireEvent.click(screen.getByRole('radio', { name: 'Expired' }));
    expect(screen.queryByText('http://localhost:8080/act1')).not.toBeInTheDocument();
    expect(screen.getByText('http://localhost:8080/exp1')).toBeInTheDocument();

    // Filter back to All and edit act1
    fireEvent.click(screen.getByRole('radio', { name: 'All' }));
    fireEvent.click(screen.getByRole('button', { name: 'Edit act1' }));

    await waitFor(() => {
      expect(screen.getByRole('dialog')).toBeInTheDocument();
    });
    fireEvent.change(screen.getByLabelText('Destination URL'), {
      target: { value: 'https://example.com/updated' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Save changes' }));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/urls/act1',
      expect.objectContaining({ method: 'PATCH' })
    );
    expect(screen.getByText('https://example.com/updated')).toBeInTheDocument();
  });

  it('displays QR scans and referrer/device/country breakdowns with 7 and 30 day filters', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = typeof input === 'string' ? input : input.toString();
      const isSevenDays = url.includes('days=7');
      return new Response(
        JSON.stringify({
          shortCode: 'qrStat1',
          totalClicks: isSevenDays ? 5 : 18,
          days: isSevenDays ? 7 : 30,
          qrScans: isSevenDays ? 3 : 9,
          dailyClicks: [{ date: '2026-12-21', clicks: isSevenDays ? 5 : 18 }],
          byReferrer: [{ label: 'Direct', clicks: isSevenDays ? 5 : 18 }],
          byDevice: [{ label: 'Mobile', clicks: isSevenDays ? 4 : 12 }],
          byCountry: [{ label: 'IN', clicks: isSevenDays ? 5 : 18 }],
          recentActivity: [],
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      );
    });

    render(
      <MemoryRouter initialEntries={['/dashboard/qrStat1']}>
        <Routes>
          <Route path="/dashboard/:code" element={<AnalyticsDashboard onDeleted={vi.fn()} />} />
        </Routes>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('QR Scans')).toBeInTheDocument();
    });
    expect(screen.getByText('9')).toBeInTheDocument();
    expect(screen.getByText('Mobile')).toBeInTheDocument();
    expect(screen.getByText('IN')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('radio', { name: '7 days' }));

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith('/api/v1/analytics/qrStat1?days=7');
    });
    expect(screen.getByText('3')).toBeInTheDocument();
  });
});
