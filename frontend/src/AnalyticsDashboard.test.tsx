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
});
