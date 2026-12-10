#!/usr/bin/env node
/**
 * Backfills `status` and `down_voters` (plus missing vote counters) on legacy semo_learned documents.
 * Firestore rules let non-admins read only status == 'approved', so legacy documents without a status are invisible
 * to every normal client and can never be moderated from the app until they carry the new fields.
 *
 * DRY RUN BY DEFAULT: nothing is written unless --apply is passed.
 *
 *   export GOOGLE_APPLICATION_CREDENTIALS=/secure/path/service-account.json
 *   node migrate_semo_learned.mjs                       # report only
 *   node migrate_semo_learned.mjs --apply               # write, status "pending" (recommended: admin reviews them)
 *   node migrate_semo_learned.mjs --apply --status approved   # only if you have already reviewed the content
 *
 * Options: --project <id> (default: semoharbs)   --batch <1..500> (default 400)
 * Idempotent: re-running changes nothing that is already compliant. Writes use update(), so a document deleted
 * meanwhile is skipped instead of being re-created.
 */
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { chunk, planDocument, VALID_STATUSES } from './semo_learned_plan.mjs';

const args = process.argv.slice(2);
const flag = (name) => args.includes(name);
const value = (name, fallback) => {
  const i = args.indexOf(name);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
};

const apply = flag('--apply');
const status = value('--status', 'pending');
const projectId = value('--project', 'semoharbs');
const batchSize = Number(value('--batch', '400'));

if (!VALID_STATUSES.includes(status)) {
  console.error(`--status must be one of ${VALID_STATUSES.join(', ')}`);
  process.exit(2);
}
if (!(batchSize >= 1 && batchSize <= 500)) {
  console.error('--batch must be between 1 and 500');
  process.exit(2);
}

initializeApp({ credential: applicationDefault(), projectId });
const db = getFirestore();

console.log(`${apply ? 'APPLY' : 'DRY RUN'} on project "${projectId}", status for legacy docs = "${status}", batch = ${batchSize}`);

const PAGE = 500;
const toUpdate = [];
let scanned = 0;
let last = null;
for (;;) {
  let q = db.collection('semo_learned').orderBy('__name__').limit(PAGE);
  if (last) q = q.startAfter(last);
  const page = await q.get();
  if (page.empty) break;
  for (const doc of page.docs) {
    scanned++;
    const patch = planDocument(doc.data(), { status });
    if (patch) toUpdate.push({ ref: doc.ref, id: doc.id, patch });
  }
  last = page.docs[page.docs.length - 1];
  if (page.size < PAGE) break;
}

console.log(`scanned ${scanned} documents, ${toUpdate.length} need migration, ${scanned - toUpdate.length} already compliant`);
for (const u of toUpdate.slice(0, 20)) console.log(`  ${u.id}: ${JSON.stringify(u.patch)}`);
if (toUpdate.length > 20) console.log(`  ... and ${toUpdate.length - 20} more`);

if (!apply) {
  console.log('Dry run only. Re-run with --apply to write these changes.');
  process.exit(0);
}

let written = 0;
let failedBatches = 0;
for (const group of chunk(toUpdate, batchSize)) {
  const batch = db.batch();
  for (const u of group) batch.update(u.ref, u.patch);
  try {
    await batch.commit();
    written += group.length;
  } catch (e) {
    failedBatches++;
    console.error(`batch failed (${group.length} docs, first id ${group[0].id}): ${e.message}`);
  }
}
console.log(`done: ${written} documents updated, ${failedBatches} failed batches`);
process.exit(failedBatches ? 1 : 0);
