import { useState, type FormEvent } from 'react';

import { api, ApiError, type Group, type Member } from './api';

function PersonRow({
  group,
  member,
  onRenamed,
  onRemoved,
}: {
  group: Group;
  member: Member;
  onRenamed: (member: Member) => void;
  onRemoved: () => void;
}) {
  const [name, setName] = useState(member.name);
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const inputId = `rename-${member.id}`;

  async function run(action: () => Promise<void>) {
    setSaving(true);
    setError('');
    try {
      await action();
    } catch (e) {
      setError(e instanceof ApiError ? (e.fieldErrors.name ?? e.message) : 'Something went wrong.');
    } finally {
      setSaving(false);
    }
  }

  function rename(event: FormEvent) {
    event.preventDefault();
    if (!name.trim()) {
      setError("Enter the person's name.");
      return;
    }
    void run(async () => {
      const renamed = await api.renameMember(group.id, member.id, name);
      setName(renamed.name);
      onRenamed(renamed);
    });
  }

  const remove = () =>
    run(async () => {
      await api.removeMember(group.id, member.id);
      onRemoved();
    });

  return (
    <li>
      <form className="inline-form" onSubmit={rename} noValidate>
        <label htmlFor={inputId} className="visually-hidden">
          Name for {member.name}
        </label>
        <input
          id={inputId}
          value={name}
          onChange={(e) => {
            setName(e.target.value);
            setError('');
          }}
          maxLength={40}
          aria-invalid={Boolean(error)}
          aria-describedby={error ? `${inputId}-error` : undefined}
        />
        <button type="submit" disabled={saving} aria-label={`Rename ${member.name}`}>
          Rename
        </button>
        <button
          type="button"
          className="danger"
          disabled={saving}
          onClick={remove}
          aria-label={`Remove ${member.name}`}
        >
          Remove
        </button>
        {error ? (
          <p id={`${inputId}-error`} role="alert" className="error">
            {error}
          </p>
        ) : null}
      </form>
    </li>
  );
}

/** Rename people, or remove anyone who isn't in an expense or payment yet. */
export function EditPeople({
  group,
  onChanged,
}: {
  group: Group;
  onChanged: (members: Member[], message: string) => void;
}) {
  return (
    <ul className="people" aria-label={`Edit people in ${group.name}`}>
      {group.members.map((member) => (
        <PersonRow
          key={member.id}
          group={group}
          member={member}
          onRenamed={(renamed) =>
            onChanged(
              group.members.map((m) => (m.id === renamed.id ? renamed : m)),
              `Renamed ${member.name} to ${renamed.name}.`,
            )
          }
          onRemoved={() =>
            onChanged(
              group.members.filter((m) => m.id !== member.id),
              `Removed ${member.name}.`,
            )
          }
        />
      ))}
    </ul>
  );
}
