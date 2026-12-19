import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { api, ApiError, type Expense, type Group } from './api';
import { today } from './dates';
import { ExpenseForm } from './ExpenseForm';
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
  amountCentavos: 125050,
  paidBy: 2,
  spentOn: '2026-12-12',
  splitType: 'EQUAL',
  shares: [{ memberId: 2, shareCentavos: 125050 }],
};

describe('ExpenseForm', () => {
  it('sends centavos, who paid and only the ticked people', async () => {
    const add = vi.spyOn(api, 'addExpense').mockResolvedValue(groceries);
    const onSaved = vi.fn();
    const user = userEvent.setup();
    render(<ExpenseForm group={house} onSaved={onSaved} />);

    await user.type(screen.getByLabelText('What for'), 'Groceries');
    await user.type(screen.getByLabelText('Amount (₱)'), '1,250.50');
    await user.selectOptions(screen.getByLabelText('Who paid'), 'Ben');
    await user.click(screen.getByRole('checkbox', { name: 'Cy' }));
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    expect(add).toHaveBeenCalledWith(1, {
      description: 'Groceries',
      amountCentavos: 125050,
      paidBy: 2,
      splitType: 'EQUAL',
      splitWith: [1, 2],
      spentOn: today(),
    });
    expect(onSaved).toHaveBeenCalledWith(groceries);
    expect(screen.getByLabelText('What for')).toHaveValue('');
    expect(screen.getByLabelText('Who paid')).toHaveDisplayValue('Ben');
  });

  it('checks every field before calling the API', async () => {
    const add = vi.spyOn(api, 'addExpense');
    const user = userEvent.setup();
    render(<ExpenseForm group={house} onSaved={vi.fn()} />);

    await user.type(screen.getByLabelText('Amount (₱)'), 'libre');
    for (const name of ['Ana', 'Ben', 'Cy']) {
      await user.click(screen.getByRole('checkbox', { name }));
    }
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    expect(screen.getByLabelText('What for')).toHaveAccessibleDescription(/Say what it was for/);
    expect(screen.getByLabelText('Amount (₱)')).toHaveAccessibleDescription(
      'Enter an amount, like 1,250.50.',
    );
    expect(screen.getByText('Choose at least one person to split with.')).toBeInTheDocument();
    expect(add).not.toHaveBeenCalled();
  });

  it("puts the API's message under its field and keeps what was typed", async () => {
    vi.spyOn(api, 'addExpense').mockRejectedValue(
      new ApiError('Check the fields.', 400, { amountCentavos: 'That is too much.' }),
    );
    const user = userEvent.setup();
    render(<ExpenseForm group={house} onSaved={vi.fn()} />);

    await user.type(screen.getByLabelText('What for'), 'Yacht');
    await user.type(screen.getByLabelText('Amount (₱)'), '99999999');
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    expect(await screen.findByText('That is too much.')).toBeInTheDocument();
    expect(screen.getByLabelText('What for')).toHaveValue('Yacht');
  });

  it('shows other problems as a message for the whole form', async () => {
    vi.spyOn(api, 'addExpense').mockRejectedValue(new ApiError("Couldn't reach the Ambag API.", 0));
    const user = userEvent.setup();
    render(<ExpenseForm group={house} onSaved={vi.fn()} />);

    await user.type(screen.getByLabelText('What for'), 'Water');
    await user.type(screen.getByLabelText('Amount (₱)'), '50');
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't reach the Ambag API.");
  });

  it('updates the list and balances after adding', async () => {
    vi.spyOn(api, 'listExpenses').mockResolvedValueOnce([]).mockResolvedValueOnce([groceries]);
    vi.spyOn(api, 'getBalances').mockResolvedValue({ members: [], payments: [] });
    vi.spyOn(api, 'listPayments').mockResolvedValue([]);
    vi.spyOn(api, 'addExpense').mockResolvedValue(groceries);
    const user = userEvent.setup();
    render(<GroupExpenses group={house} />);

    await user.type(await screen.findByLabelText('What for'), 'Groceries');
    await user.type(screen.getByLabelText('Amount (₱)'), '1250.50');
    await user.click(screen.getByRole('button', { name: 'Add expense' }));

    const list = await screen.findByRole('list', { name: 'Expenses' });
    expect(within(list).getByText(/Groceries/)).toBeInTheDocument();
    expect(screen.getByText('Added Groceries, ₱1,250.50.')).toBeInTheDocument();
  });
});

describe('custom splits', () => {
  const fill = async (type: string, amounts: Record<string, string>) => {
    render(<ExpenseForm group={house} onSaved={vi.fn()} />);
    await userEvent.type(screen.getByLabelText('What for'), 'Rent');
    await userEvent.type(screen.getByLabelText('Amount (₱)'), '1000');
    await userEvent.selectOptions(screen.getByLabelText('Split'), type);
    for (const [name, text] of Object.entries(amounts)) {
      await userEvent.clear(screen.getByRole('textbox', { name }));
      if (text) await userEvent.type(screen.getByRole('textbox', { name }), text);
    }
  };
  const submit = () => userEvent.click(screen.getByRole('button', { name: 'Add expense' }));

  it('sends exact amounts and leaves out anyone blank', async () => {
    const add = vi.spyOn(api, 'addExpense').mockResolvedValue(groceries);
    await fill('By exact amounts', { Ana: '750', Ben: '250.00' });
    expect(screen.getByText('Adds up to ₱1,000.00.')).toBeInTheDocument();
    await submit();
    expect(add.mock.calls[0][1]).toMatchObject({
      splitType: 'EXACT',
      parts: [
        { memberId: 1, value: 75000 },
        { memberId: 2, value: 25000 },
      ],
    });
    expect(add.mock.calls[0][1]).not.toHaveProperty('splitWith');
  });

  it('shows what is left and refuses amounts that do not add up', async () => {
    const add = vi.spyOn(api, 'addExpense');
    await fill('By exact amounts', { Ana: '750' });
    expect(screen.getByText('₱250.00 left to split.')).toBeInTheDocument();
    await submit();
    expect(screen.getByText('The amounts have to add up to ₱1,000.00.')).toBeInTheDocument();
    await userEvent.type(screen.getByRole('textbox', { name: 'Ben' }), '300');
    expect(screen.getByText('₱50.00 too much.')).toBeInTheDocument();
    expect(add).not.toHaveBeenCalled();
  });

  it('sends shares, one each unless changed, and 0 leaves someone out', async () => {
    const add = vi.spyOn(api, 'addExpense').mockResolvedValue(groceries);
    await fill('By shares', { Ana: '2', Cy: '0' });
    await submit();
    expect(add.mock.calls[0][1]).toMatchObject({
      splitType: 'SHARES',
      parts: [
        { memberId: 1, value: 2 },
        { memberId: 2, value: 1 },
      ],
    });
  });

  it('names the person whose value needs fixing', async () => {
    const add = vi.spyOn(api, 'addExpense');
    await fill('By shares', { Ben: '1.5' });
    await submit();
    expect(screen.getByText(/^For Ben, enter a whole number/)).toBeInTheDocument();
    expect(add).not.toHaveBeenCalled();
  });

  it("shows the API's message about the parts", async () => {
    vi.spyOn(api, 'addExpense').mockRejectedValue(
      new ApiError('Use whole shares.', 400, { parts: 'Use whole shares.' }),
    );
    await fill('By shares', {});
    await submit();
    expect(await screen.findByText('Use whole shares.')).toBeInTheDocument();
  });
});

describe('today', () => {
  it("uses the device's own calendar day", () => {
    expect(today(new Date(2026, 0, 5, 1))).toBe('2026-01-05');
  });
});
