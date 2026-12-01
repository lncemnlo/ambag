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
  return (await response.json()) as T;
}

export const api = {
  listGroups: () => request<Group[]>('/api/groups'),
  createGroup: (name: string) =>
    request<Group>('/api/groups', { method: 'POST', body: JSON.stringify({ name }) }),
  addMember: (groupId: number, name: string) =>
    request<Member>(`/api/groups/${groupId}/members`, {
      method: 'POST',
      body: JSON.stringify({ name }),
    }),
};
