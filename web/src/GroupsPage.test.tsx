import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { GroupsPage } from './GroupsPage';

type Handler = (url: string, init?: RequestInit) => { status?: number; body: unknown };

function mockFetch(handler: Handler) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const { status = 200, body } = handler(url, init);
    return new Response(JSON.stringify(body), { status });
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

afterEach(() => vi.unstubAllGlobals());

const house = {
  id: 1,
  name: 'Unit 4B',
  createdAt: '2026-12-01T00:00:00Z',
  members: [{ id: 1, name: 'Ana' }],
};

describe('GroupsPage', () => {
  it('lists groups with their people', async () => {
    mockFetch(() => ({ body: [house] }));
    render(<GroupsPage />);

    expect(await screen.findByRole('heading', { name: 'Unit 4B' })).toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'People in Unit 4B' })).toHaveTextContent('Ana');
  });

  it('loads the expenses only when they are opened', async () => {
    const fetchMock = mockFetch((url) => ({
      body: url.endsWith('/balances')
        ? { members: [], payments: [] }
        : url.endsWith('/expenses') || url.endsWith('/payments')
          ? []
          : [house],
    }));
    const user = userEvent.setup();
    render(<GroupsPage />);

    const toggle = await screen.findByRole('button', { name: 'Show expenses for Unit 4B' });
    expect(fetchMock).toHaveBeenCalledTimes(1);
    await user.click(toggle);

    expect(await screen.findByText('No expenses yet.')).toBeInTheDocument();
    expect(toggle).toHaveAttribute('aria-expanded', 'true');
  });

  it('creates a group and shows it first', async () => {
    const fetchMock = mockFetch((_url, init) =>
      init?.method === 'POST'
        ? { status: 201, body: { id: 2, name: 'Siargao 2026', createdAt: '', members: [] } }
        : { body: [house] },
    );
    const user = userEvent.setup();
    render(<GroupsPage />);
    await screen.findByText('Unit 4B');

    await user.type(screen.getByLabelText('New group'), 'Siargao 2026');
    await user.click(screen.getByRole('button', { name: 'Create group' }));

    const headings = await screen.findAllByRole('heading', { level: 2 });
    expect(headings.map((h) => h.textContent)).toEqual(['Siargao 2026', 'Unit 4B']);
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/groups',
      expect.objectContaining({ method: 'POST' }),
    );
  });

  it('asks for a name before calling the API', async () => {
    const fetchMock = mockFetch(() => ({ body: [] }));
    const user = userEvent.setup();
    render(<GroupsPage />);
    await screen.findByText('No groups yet.');

    await user.click(screen.getByRole('button', { name: 'Create group' }));

    expect(
      screen.getByText('Enter a group name, like Unit 4B or Siargao 2026.'),
    ).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(1); // only the initial list
  });

  it("shows the API's message when a name is already in the group", async () => {
    mockFetch((_url, init) =>
      init?.method === 'POST'
        ? {
            status: 409,
            body: { title: 'Name already in this group', detail: 'Ana is already in Unit 4B.' },
          }
        : { body: [house] },
    );
    const user = userEvent.setup();
    render(<GroupsPage />);

    await user.type(await screen.findByLabelText('Add someone to Unit 4B'), 'ana');
    await user.click(screen.getByRole('button', { name: 'Add' }));

    expect(await screen.findByText('Ana is already in Unit 4B.')).toBeInTheDocument();
    expect(screen.getByLabelText('Add someone to Unit 4B')).toHaveAttribute('aria-invalid', 'true');
  });
});
