import { render, screen } from '@testing-library/react';
import '@testing-library/jest-dom';
import { describe, it, expect } from 'vitest';
import App from './App';

describe('App', () => {
  it('renders the RapidURL landing page', () => {
    render(<App />);
    expect(screen.getByText('RapidURL')).toBeInTheDocument();
    expect(screen.getByText(/Shorten links at edge speed/i)).toBeInTheDocument();
  });
});
