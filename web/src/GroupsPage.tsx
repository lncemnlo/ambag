import { useEffect, useState, type FormEvent } from 'react';

import { api, ApiError, type Group } from './api';
import { GroupExpenses } from './GroupExpenses';

function AddMemberForm({ group, onAdded }: { group: Group; onAdded: (group: Group) => void }) {
  const [name, setName] = useState('');
  const [error, setError] = useState('');
  const inputId = `member-${group.id}`;

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError('');
    if (!name.trim()) {
      setError("Enter the person's name.");
      return;
    }
    try {
      const member = await api.addMember(group.id, name);
      onAdded({ ...group, members: [...group.members, member] });
      setName('');
    } catch (e) {
      setError(e instanceof ApiError ? (e.fieldErrors.name ?? e.message) : 'Something went wrong.');
    }
  }

  return (
    <form className="inline-form" onSubmit={submit} noValidate>
      <label htmlFor={inputId} className="visually-hidden">
        Add someone to {group.name}
      </label>
      <input
        id={inputId}
        value={name}
        onChange={(e) => {
          setName(e.target.value);
          setError('');
        }}
        placeholder="Add a person"
        maxLength={40}
        aria-invalid={Boolean(error)}
        aria-describedby={error ? `${inputId}-error` : undefined}
      />
      <button type="submit">Add</button>
      {error ? (
        <p id={`${inputId}-error`} className="error">
          {error}
        </p>
      ) : null}
    </form>
  );
}

/** Expenses load only when opened, so a long list of groups stays quick. */
function ExpensesToggle({ group }: { group: Group }) {
  const [open, setOpen] = useState(false);
  const panelId = `expenses-${group.id}`;
  return (
    <>
      <button
        type="button"
        className="toggle"
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => setOpen(!open)}
      >
        {open ? 'Hide expenses' : 'Show expenses'}{' '}
        <span className="visually-hidden">for {group.name}</span>
      </button>
      <div id={panelId} hidden={!open}>
        {open ? <GroupExpenses group={group} /> : null}
      </div>
    </>
  );
}

export function GroupsPage() {
  const [groups, setGroups] = useState<Group[] | null>(null);
  const [loadError, setLoadError] = useState('');
  const [name, setName] = useState('');
  const [nameError, setNameError] = useState('');

  useEffect(() => {
    api
      .listGroups()
      .then(setGroups)
      .catch((e: unknown) => {
        setLoadError(e instanceof ApiError ? e.message : "Couldn't load your groups.");
        setGroups([]);
      });
  }, []);

  async function createGroup(event: FormEvent) {
    event.preventDefault();
    setNameError('');
    if (!name.trim()) {
      setNameError('Enter a group name, like Unit 4B or Siargao 2026.');
      return;
    }
    try {
      const group = await api.createGroup(name);
      setGroups((list) => [group, ...(list ?? [])]);
      setName('');
    } catch (e) {
      setNameError(
        e instanceof ApiError ? (e.fieldErrors.name ?? e.message) : 'Something went wrong.',
      );
    }
  }

  const replace = (updated: Group) =>
    setGroups((list) => list?.map((g) => (g.id === updated.id ? updated : g)) ?? null);

  return (
    <main className="page">
      <header>
        <h1>Ambag</h1>
        <p className="muted">Shared expenses for housemates and barkada trips.</p>
      </header>

      <form className="card new-group" onSubmit={createGroup} noValidate>
        <label htmlFor="group-name">New group</label>
        <div className="row">
          <input
            id="group-name"
            value={name}
            onChange={(e) => {
              setName(e.target.value);
              setNameError('');
            }}
            placeholder="Unit 4B"
            maxLength={60}
            aria-invalid={Boolean(nameError)}
            aria-describedby={nameError ? 'group-name-error' : undefined}
          />
          <button type="submit" className="primary">
            Create group
          </button>
        </div>
        {nameError ? (
          <p id="group-name-error" className="error">
            {nameError}
          </p>
        ) : null}
      </form>

      {loadError ? (
        <p role="alert" className="error">
          {loadError}
        </p>
      ) : null}

      {groups === null ? (
        <p className="muted">Loading groups…</p>
      ) : groups.length === 0 ? (
        <div className="empty">
          <p>
            <strong>No groups yet.</strong>
          </p>
          <p className="muted">
            Create one for your house or your next trip, then add the people in it.
          </p>
        </div>
      ) : (
        <ul className="groups">
          {groups.map((group) => (
            <li key={group.id} className="card">
              <h2>{group.name}</h2>
              {group.members.length ? (
                <ul className="members" aria-label={`People in ${group.name}`}>
                  {group.members.map((m) => (
                    <li key={m.id}>{m.name}</li>
                  ))}
                </ul>
              ) : (
                <p className="muted">No one yet. Add the people who share expenses.</p>
              )}
              <AddMemberForm group={group} onAdded={replace} />
              {group.members.length ? <ExpensesToggle group={group} /> : null}
            </li>
          ))}
        </ul>
      )}
    </main>
  );
}
