import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { GroupsPage } from './GroupsPage';

type Handler = (url: string, init?: RequestInit) => { status?: number; body: unknown };

function mockFetch(handler: Handler) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const { status = 200, body } = handler(url, init);
    return new Response(status === 204 ? null : JSON.stringify(body), { status });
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

  it('renames a person everywhere', async () => {
    const fetchMock = mockFetch((_url, init) =>
      init?.method === 'PUT' ? { body: { id: 1, name: 'Anna' } } : { body: [house] },
    );
    render(<GroupsPage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Edit people in Unit 4B' }));
    const name = screen.getByLabelText('Name for Ana');
    await userEvent.clear(name);
    await userEvent.type(name, 'Anna');
    await userEvent.click(screen.getByRole('button', { name: 'Rename Ana' }));

    expect(await screen.findByText('Renamed Ana to Anna.')).toBeInTheDocument();
    expect(fetchMock).toHaveBeenLastCalledWith(
      '/api/groups/1/members/1',
      expect.objectContaining({ method: 'PUT', body: '{"name":"Anna"}' }),
    );
    await userEvent.click(screen.getByRole('button', { name: 'Done editing in Unit 4B' }));
    expect(screen.getByRole('list', { name: 'People in Unit 4B' })).toHaveTextContent('Anna');
  });

  it('removes a person, or says why they have to stay', async () => {
    let inUse = true;
    mockFetch((_url, init) => {
      if (init?.method !== 'DELETE') return { body: [house] };
      return inUse
        ? { status: 409, body: { detail: "Ana is in this group's expenses or payments." } }
        : { status: 204, body: null };
    });
    render(<GroupsPage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Edit people in Unit 4B' }));
    await userEvent.click(screen.getByRole('button', { name: 'Remove Ana' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('expenses or payments');

    inUse = false;
    await userEvent.click(screen.getByRole('button', { name: 'Remove Ana' }));
    expect(await screen.findByText('Removed Ana.')).toHaveFocus();
    expect(screen.getByText(/^No one yet/)).toBeInTheDocument();
  });

  it('does not say there are no groups when they failed to load', async () => {
    mockFetch(() => ({ status: 500, body: { detail: 'The database is down.' } }));
    render(<GroupsPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('The database is down.');
    expect(screen.queryByText('No groups yet.')).not.toBeInTheDocument();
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
