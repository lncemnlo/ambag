import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { api, ApiError, type Expense, type Group } from './api';
import { GroupExpenses } from './GroupExpenses';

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

const rent: Expense = {
  id: 5,
  description: 'Rent',
  amountCentavos: 900000,
  paidBy: 2,
  spentOn: '2026-12-01',
  splitType: 'SHARES',
  shares: [
    { memberId: 1, shareCentavos: 600000, weight: 2 },
    { memberId: 2, shareCentavos: 300000, weight: 1 },
  ],
};

/** The server's list: each test changes it when the mocked call "saves". */
let expenses: Expense[];

beforeEach(() => {
  expenses = [rent];
  vi.spyOn(api, 'listExpenses').mockImplementation(async () => expenses);
  vi.spyOn(api, 'getBalances').mockResolvedValue({ members: [], payments: [] });
  vi.spyOn(api, 'listPayments').mockResolvedValue([]);
});
afterEach(() => vi.restoreAllMocks());

const click = (name: string) => userEvent.click(screen.getByRole('button', { name }));
const open = async () => {
  render(<GroupExpenses group={house} />);
  await screen.findByRole('list', { name: 'Expenses' });
};

describe('fixing an expense', () => {
  it('says what each person owes in a custom split', async () => {
    await open();
    expect(screen.getByRole('list', { name: 'Expenses' })).toHaveTextContent(
      'split: Ana ₱6,000.00, Ben ₱3,000.00',
    );
  });

  it('opens with everything filled in and saves the change', async () => {
    const update = vi.spyOn(api, 'updateExpense').mockImplementation(async () => {
      expenses = [{ ...rent, description: 'Rent, December' }];
      return expenses[0];
    });
    await open();
    await click('Edit Rent');

    expect(screen.getByRole('form', { name: 'Edit Rent' })).toBeInTheDocument();
    const [, description] = screen.getAllByLabelText('What for');
    expect(description).toHaveFocus();
    expect(description).toHaveValue('Rent');
    expect(screen.getAllByLabelText('Who paid')[1]).toHaveDisplayValue('Ben');
    expect(screen.getByRole('textbox', { name: 'Ana' })).toHaveValue('2');
    expect(screen.getByRole('textbox', { name: 'Cy' })).toHaveValue('');
    await userEvent.type(description, ', December');
    await click('Save changes');

    expect(update).toHaveBeenCalledWith(1, 5, {
      description: 'Rent, December',
      amountCentavos: 900000,
      paidBy: 2,
      spentOn: '2026-12-01',
      splitType: 'SHARES',
      parts: [
        { memberId: 1, value: 2 },
        { memberId: 2, value: 1 },
      ],
    });
    expect(await screen.findByText('Saved Rent, December, ₱9,000.00.')).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Edit Rent, December' })).toHaveFocus();
  });

  it('cancelling changes nothing and returns to the Edit button', async () => {
    const update = vi.spyOn(api, 'updateExpense');
    await open();
    await click('Edit Rent');
    await click('Cancel');
    expect(screen.getByRole('button', { name: 'Edit Rent' })).toHaveFocus();
    expect(update).not.toHaveBeenCalled();
  });

  it('asks before deleting', async () => {
    const remove = vi.spyOn(api, 'deleteExpense').mockImplementation(async () => {
      expenses = [];
    });
    await open();
    await click('Delete Rent');
    expect(screen.getByRole('button', { name: 'Keep it' })).toHaveFocus();
    expect(remove).not.toHaveBeenCalled();
    await click('Yes, delete');

    expect(remove).toHaveBeenCalledWith(1, 5);
    expect(await screen.findByText('No expenses yet.')).toBeInTheDocument();
    expect(screen.getByText('Deleted Rent, ₱9,000.00.')).toHaveFocus();
  });

  it("keeps the expense and shows the API's message when deleting fails", async () => {
    vi.spyOn(api, 'deleteExpense').mockRejectedValue(
      new ApiError('It may have been deleted already.', 404),
    );
    await open();
    await click('Delete Rent');
    await click('Yes, delete');
    expect(await screen.findByRole('alert')).toHaveTextContent('deleted already');
  });
});
