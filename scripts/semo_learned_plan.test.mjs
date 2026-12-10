import { test } from 'node:test';
import assert from 'node:assert/strict';
import { chunk, planDocument } from './semo_learned_plan.mjs';

test('legacy document gets status and down_voters', () => {
  const p = planDocument({ pattern: 'p', response: 'r', upvotes: 3, downvotes: 1, voters: ['a'] }, { status: 'pending' });
  assert.deepEqual(p, { status: 'pending', down_voters: [] });
});

test('compliant document is left alone (idempotent)', () => {
  const doc = { status: 'approved', down_voters: [], upvotes: 1, downvotes: 0, voters: ['a'] };
  assert.equal(planDocument(doc, { status: 'pending' }), null);
});

test('existing status is never overwritten', () => {
  const p = planDocument({ status: 'rejected', voters: [], upvotes: 0, downvotes: 0 }, { status: 'approved' });
  assert.deepEqual(p, { down_voters: [] });
});

test('invalid status value is repaired', () => {
  const p = planDocument({ status: 'legacy', down_voters: [], voters: [], upvotes: 0, downvotes: 0 }, { status: 'pending' });
  assert.deepEqual(p, { status: 'pending' });
});

test('missing counters are derived without inventing votes', () => {
  const p = planDocument({ status: 'pending', voters: ['a', 'b'] }, { status: 'pending' });
  assert.deepEqual(p, { down_voters: [], downvotes: 0, upvotes: 2 });
});

test('chunk respects the 500 limit', () => {
  assert.deepEqual(chunk([1, 2, 3, 4, 5], 2), [[1, 2], [3, 4], [5]]);
  assert.throws(() => chunk([1], 501));
  assert.throws(() => chunk([1], 0));
});
