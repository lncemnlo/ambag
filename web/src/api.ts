export interface Member {
  id: number;
  name: string;
}

export interface Group {
  id: number;
  name: string;
  createdAt: string;
  members: Member[];
}

/** EQUAL: the same each. EXACT: an amount each. SHARES: 2 pays twice as much as 1. */
export type SplitType = 'EQUAL' | 'EXACT' | 'SHARES';

export interface Expense {
  id: number;
  description: string;
  amountCentavos: number;
  /** Member id of who paid. */
  paidBy: number;
  /** "2026-12-12": a day, not a moment, so it has no time zone. */
  spentOn: string;
  splitType: SplitType;
  /** `weight` is only there when splitType is SHARES. */
  shares: { memberId: number; shareCentavos: number; weight?: number }[];
}

export interface ExpenseInput {
  description: string;
  amountCentavos: number;
  paidBy: number;
  splitType: SplitType;
  /** Who shares it, for an equal split. */
  splitWith?: number[];
  /** Each person's centavos (EXACT) or number of shares (SHARES). */
  parts?: { memberId: number; value: number }[];
  spentOn: string;
}

/** One member paid another back. */
export interface Payment {
  id: number;
  fromMemberId: number;
  toMemberId: number;
  amountCentavos: number;
  paidOn: string;
}

export interface Balances {
  /** Positive: the group owes this person. Negative: they owe the group. */
  members: { memberId: number; name: string; balanceCentavos: number }[];
  /** Suggested payments that settle everyone. */
  payments: {
    fromMemberId: number;
    fromName: string;
    toMemberId: number;
    toName: string;
    amountCentavos: number;
  }[];
}

/** RFC 7807 problem details from the API, with per-field messages for 400s. */
export class ApiError extends Error {
  readonly status: number;
  readonly fieldErrors: Record<string, string>;

  constructor(message: string, status: number, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(path, {
      ...init,
      headers: { 'Content-Type': 'application/json', ...init?.headers },
    });
  } catch {
    throw new ApiError("Couldn't reach the Ambag API. Check that it's running.", 0);
  }
  if (!response.ok) {
    const problem = (await response.json().catch(() => ({}))) as {
      detail?: string;
      errors?: Record<string, string>;
    };
    throw new ApiError(
      problem.detail ?? 'Something went wrong. Try again.',
      response.status,
      problem.errors,
    );
  }
  // 204: done, with nothing to send back.
  if (response.status === 204) return undefined as T;
  return (await response.json()) as T;
}

export const api = {
  listGroups: () => request<Group[]>('/api/groups'),
  createGroup: (name: string) =>
    request<Group>('/api/groups', { method: 'POST', body: JSON.stringify({ name }) }),
  listExpenses: (groupId: number) => request<Expense[]>(`/api/groups/${groupId}/expenses`),
  addExpense: (groupId: number, input: ExpenseInput) =>
    request<Expense>(`/api/groups/${groupId}/expenses`, {
      method: 'POST',
      body: JSON.stringify(input),
    }),
  updateExpense: (groupId: number, expenseId: number, input: ExpenseInput) =>
    request<Expense>(`/api/groups/${groupId}/expenses/${expenseId}`, {
      method: 'PUT',
      body: JSON.stringify(input),
    }),
  deleteExpense: (groupId: number, expenseId: number) =>
    request<void>(`/api/groups/${groupId}/expenses/${expenseId}`, { method: 'DELETE' }),
  getBalances: (groupId: number) => request<Balances>(`/api/groups/${groupId}/balances`),
  listPayments: (groupId: number) => request<Payment[]>(`/api/groups/${groupId}/payments`),
  recordPayment: (groupId: number, input: Omit<Payment, 'id'>) =>
    request<Payment>(`/api/groups/${groupId}/payments`, {
      method: 'POST',
      body: JSON.stringify(input),
    }),
  undoPayment: (groupId: number, paymentId: number) =>
    request<void>(`/api/groups/${groupId}/payments/${paymentId}`, { method: 'DELETE' }),
  addMember: (groupId: number, name: string) =>
    request<Member>(`/api/groups/${groupId}/members`, {
      method: 'POST',
      body: JSON.stringify({ name }),
    }),
  renameMember: (groupId: number, memberId: number, name: string) =>
    request<Member>(`/api/groups/${groupId}/members/${memberId}`, {
      method: 'PUT',
      body: JSON.stringify({ name }),
    }),
  removeMember: (groupId: number, memberId: number) =>
    request<void>(`/api/groups/${groupId}/members/${memberId}`, { method: 'DELETE' }),
};
