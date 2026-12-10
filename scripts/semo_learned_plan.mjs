// Pure planning logic (no Firebase import) so it can be unit-tested offline.

export const VALID_STATUSES = ['pending', 'approved', 'rejected'];

/**
 * Returns the fields to write for one legacy semo_learned document, or null when it is already compliant.
 * Only missing fields are ever added; existing values are never overwritten (idempotent).
 */
export function planDocument(data, { status }) {
  const patch = {};
  if (typeof data.status !== 'string' || !VALID_STATUSES.includes(data.status)) patch.status = status;
  if (!Array.isArray(data.down_voters)) patch.down_voters = [];
  if (typeof data.downvotes !== 'number') patch.downvotes = 0;
  if (typeof data.upvotes !== 'number') patch.upvotes = Array.isArray(data.voters) ? data.voters.length : 0;
  if (!Array.isArray(data.voters)) patch.voters = [];
  return Object.keys(patch).length ? patch : null;
}

export function chunk(items, size) {
  if (!(size >= 1 && size <= 500)) throw new Error('batch size must be between 1 and 500');
  const out = [];
  for (let i = 0; i < items.length; i += size) out.push(items.slice(i, i + size));
  return out;
}
