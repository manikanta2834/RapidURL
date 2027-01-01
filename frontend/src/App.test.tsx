import { render, screen } from '@testing-library/react';
import '@testing-library/jest-dom';
import { describe, it, expect } from 'vitest';
import App from './App';

describe('App', () => {
  it('shows the separate login page first when unauthenticated', async () => {
    render(<App />);
    expect(screen.getByText('RapidURL')).toBeInTheDocument();
    expect(await screen.findByText(/Sign in to RapidURL/i, {}, { timeout: 5000 })).toBeInTheDocument();
  });
});
