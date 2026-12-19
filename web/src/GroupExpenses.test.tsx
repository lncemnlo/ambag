import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { api, ApiError, type Balances, type Expense, type Group } from './api';
import { formatDay } from './dates';
import { GroupExpenses } from './GroupExpenses';

afterEach(() => vi.restoreAllMocks());

const house: Group = {
  id: 1,
  name: 'Unit 4B',
  createdAt: '2026-12-01T00:00:00Z',
  members: [
    { id: 1, name: 'Ana' },
    { id: 2, name: 'Ben' },
    { id: 3, name: 'Cy' },
  ],
};

const groceries: Expense = {
  id: 5,
  description: 'Groceries',
  amountCentavos: 100000,
  paidBy: 1,
  spentOn: '2026-12-12',
  splitType: 'EQUAL',
  shares: [
    { memberId: 1, shareCentavos: 50000 },
    { memberId: 2, shareCentavos: 50000 },
  ],
};

function mockApi(expenses: Expense[], balances: Balances) {
  vi.spyOn(api, 'listExpenses').mockResolvedValue(expenses);
  vi.spyOn(api, 'getBalances').mockResolvedValue(balances);
  vi.spyOn(api, 'listPayments').mockResolvedValue([]);
}

describe('GroupExpenses', () => {
  it('shows who pays whom, each balance and the expenses', async () => {
    mockApi([groceries], {
      members: [
        { memberId: 1, name: 'Ana', balanceCentavos: 50000 },
        { memberId: 2, name: 'Ben', balanceCentavos: -50000 },
        { memberId: 3, name: 'Cy', balanceCentavos: 0 },
      ],
      payments: [
        { fromMemberId: 2, fromName: 'Ben', toMemberId: 1, toName: 'Ana', amountCentavos: 50000 },
      ],
    });
    render(<GroupExpenses group={house} />);

    expect(await screen.findByRole('list', { name: 'Payments to settle up' })).toHaveTextContent(
      'Ben pays Ana₱500.00',
    );
    const balances = screen.getByRole('list', { name: 'Balances' });
    expect(balances).toHaveTextContent('Anagets back ₱500.00');
    expect(balances).toHaveTextContent('Benowes ₱500.00');
    expect(balances).toHaveTextContent('Cysettled');
    const expenses = screen.getByRole('list', { name: 'Expenses' });
    expect(expenses).toHaveTextContent('Ana paid · Dec 12, 2026 · split with Ana, Ben');
    expect(expenses).toHaveTextContent('₱1,000.00');
  });

  it('says when everyone is settled', async () => {
    mockApi([groceries], { members: [], payments: [] });
    render(<GroupExpenses group={house} />);
    expect(await screen.findByText('Everyone is settled.')).toBeInTheDocument();
  });

  it('has an empty state', async () => {
    mockApi([], { members: [], payments: [] });
    render(<GroupExpenses group={house} />);
    expect(await screen.findByText('No expenses yet.')).toBeInTheDocument();
  });

  it("shows the API's message when loading fails", async () => {
    mockApi([], { members: [], payments: [] });
    vi.spyOn(api, 'getBalances').mockRejectedValue(new ApiError('It may have been removed.', 404));
    render(<GroupExpenses group={house} />);
    expect(await screen.findByRole('alert')).toHaveTextContent('It may have been removed.');

    vi.spyOn(api, 'getBalances').mockResolvedValue({ members: [], payments: [] });
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('No expenses yet.')).toBeInTheDocument();
  });
});

describe('formatDay', () => {
  it('keeps the calendar day in every time zone', () => {
    expect(formatDay('2026-01-01')).toBe('Jan 1, 2026');
  });
});
