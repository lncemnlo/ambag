import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { api, ApiError, type Balances, type Group, type Payment } from './api';
import { today } from './dates';
import { GroupExpenses } from './GroupExpenses';

const house: Group = {
  id: 1,
  name: 'Unit 4B',
  createdAt: '2026-12-01T00:00:00Z',
  members: [
    { id: 1, name: 'Ana' },
    { id: 2, name: 'Ben' },
  ],
};

const benOwes: Balances = {
  members: [
    { memberId: 1, name: 'Ana', balanceCentavos: 125050 },
    { memberId: 2, name: 'Ben', balanceCentavos: -125050 },
  ],
  payments: [
    { fromMemberId: 2, fromName: 'Ben', toMemberId: 1, toName: 'Ana', amountCentavos: 125050 },
  ],
};
const settled: Balances = { members: [], payments: [] };

const paid: Payment = {
  id: 9,
  fromMemberId: 2,
  toMemberId: 1,
  amountCentavos: 125050,
  paidOn: '2026-12-13',
};

/** The server's state: each test changes it when the mocked call "saves". */
let balances: Balances;
let payments: Payment[];

beforeEach(() => {
  balances = benOwes;
  payments = [];
  vi.spyOn(api, 'listExpenses').mockResolvedValue([
    {
      id: 1,
      description: 'Rent',
      amountCentavos: 250100,
      paidBy: 1,
      spentOn: '2026-12-01',
      splitType: 'EQUAL',
      shares: [],
    },
  ]);
  vi.spyOn(api, 'getBalances').mockImplementation(async () => balances);
  vi.spyOn(api, 'listPayments').mockImplementation(async () => payments);
});
afterEach(() => vi.restoreAllMocks());

const openForm = async () => {
  render(<GroupExpenses group={house} />);
  await userEvent.click(await screen.findByRole('button', { name: 'Record Ben paying Ana' }));
  return screen.getByLabelText(/How much did Ben pay/);
};
const save = () => userEvent.click(screen.getByRole('button', { name: 'Save payment' }));

describe('settling up', () => {
  it('records the whole suggested amount and updates the balances', async () => {
    const record = vi.spyOn(api, 'recordPayment').mockImplementation(async () => {
      balances = settled;
      payments = [paid];
      return paid;
    });
    const amount = await openForm();
    expect(amount).toHaveValue('1250.50');
    expect(amount).toHaveFocus();
    await save();

    expect(record).toHaveBeenCalledWith(1, {
      fromMemberId: 2,
      toMemberId: 1,
      amountCentavos: 125050,
      paidOn: today(),
    });
    expect(await screen.findByText('Everyone is settled.')).toBeInTheDocument();
    expect(screen.getByText('Recorded: Ben paid Ana ₱1,250.50.')).toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'Payments made' })).toHaveTextContent(
      'Ben paid AnaDec 13, 2026₱1,250.50',
    );
  });

  it('records part of what is owed', async () => {
    const record = vi.spyOn(api, 'recordPayment').mockResolvedValue(paid);
    const amount = await openForm();
    await userEvent.clear(amount);
    await userEvent.type(amount, '500');
    await save();
    expect(record).toHaveBeenCalledWith(1, expect.objectContaining({ amountCentavos: 50000 }));
  });

  it('asks for a real amount without calling the API', async () => {
    const record = vi.spyOn(api, 'recordPayment');
    const amount = await openForm();
    await userEvent.clear(amount);
    await save();
    expect(screen.getByRole('alert')).toHaveTextContent('Enter an amount');
    expect(amount).toHaveAttribute('aria-invalid', 'true');
    expect(record).not.toHaveBeenCalled();
  });

  it("keeps the amount and shows the API's message when saving fails", async () => {
    vi.spyOn(api, 'recordPayment').mockRejectedValue(
      new ApiError("Couldn't reach the Ambag API.", 0),
    );
    const amount = await openForm();
    await save();
    expect(screen.getByRole('alert')).toHaveTextContent("Couldn't reach the Ambag API.");
    expect(amount).toHaveValue('1250.50');
  });

  it('undoes a payment recorded by mistake', async () => {
    balances = settled;
    payments = [paid];
    const undo = vi.spyOn(api, 'undoPayment').mockImplementation(async () => {
      balances = benOwes;
      payments = [];
    });
    render(<GroupExpenses group={house} />);
    const made = await screen.findByRole('list', { name: 'Payments made' });
    await userEvent.click(
      within(made).getByRole('button', { name: 'Undo Ben paying Ana ₱1,250.50' }),
    );

    expect(undo).toHaveBeenCalledWith(1, 9);
    expect(await screen.findByRole('list', { name: 'Payments to settle up' })).toHaveTextContent(
      'Ben pays Ana',
    );
    expect(screen.queryByRole('list', { name: 'Payments made' })).not.toBeInTheDocument();
    expect(screen.getByText('Undone: Ben paying Ana ₱1,250.50.')).toBeInTheDocument();
  });

  it('says so when a payment could not be undone', async () => {
    payments = [paid];
    vi.spyOn(api, 'undoPayment').mockRejectedValue(
      new ApiError('It may have been undone already.', 404),
    );
    render(<GroupExpenses group={house} />);
    await userEvent.click(await screen.findByRole('button', { name: /^Undo/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent('undone already');
  });
});
