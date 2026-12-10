import { after, afterEach, before, describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import {
  doc, getDoc, getDocs, collection, setDoc, updateDoc, deleteDoc, serverTimestamp, writeBatch,
} from 'firebase/firestore';
import { admin, anon, createEnv, user, USER_UID, OTHER_UID } from './helpers.mjs';

let env;
before(async () => { env = await createEnv('demo-harbs-firestore'); });
after(async () => { await env.cleanup(); });
afterEach(async () => { await env.clearFirestore(); });

const herb = (extra = {}) => ({
  name: 'نعناع', category_id: 'c1', benefits: 'b', warnings: 'w', harms: 'h', usage: 'u', notes: 'n',
  image_url: null, scientific_name: 'Mentha', ...extra,
});

async function seed(path, data) {
  await env.withSecurityRulesDisabled(async (ctx) => { await setDoc(doc(ctx.firestore(), path), data); });
}

describe('catalog (herbs / categories / blends / meta)', () => {
  it('anyone can read a herb, nobody but the admin can write', async () => {
    await seed('herbs/h1', herb());
    await assertSucceeds(getDoc(doc(anon(env).firestore(), 'herbs/h1')));
    await assertSucceeds(getDocs(collection(anon(env).firestore(), 'herbs')));
    await assertFails(setDoc(doc(user(env).firestore(), 'herbs/h2'), herb()));
    await assertFails(setDoc(doc(anon(env).firestore(), 'herbs/h2'), herb()));
    await assertSucceeds(setDoc(doc(admin(env).firestore(), 'herbs/h2'), herb()));
  });

  it('admin may stamp created_at and updated_at on create (delta sync relies on updated_at)', async () => {
    const db = admin(env).firestore();
    await assertSucceeds(setDoc(doc(db, 'herbs/h3'), herb({ created_at: serverTimestamp(), updated_at: serverTimestamp() })));
    await assertSucceeds(setDoc(doc(db, 'categories/c9'), { name: 'تصنيف', created_at: serverTimestamp(), updated_at: serverTimestamp() }));
    await assertSucceeds(setDoc(doc(db, 'blends/b9'), {
      name: 'خلطة', herb_ids: ['h1'], benefits: 'b', usage: 'u', warnings: 'w', notes: 'n', image_url: null,
      created_at: serverTimestamp(), updated_at: serverTimestamp(),
    }));
  });

  it('rejects unknown fields and oversized values even for the admin', async () => {
    const db = admin(env).firestore();
    await assertFails(setDoc(doc(db, 'herbs/h4'), herb({ extra_field: 1 })));
    await assertFails(setDoc(doc(db, 'herbs/h4'), herb({ name: 'x'.repeat(201) })));
    await assertFails(setDoc(doc(db, 'herbs/h4'), herb({ image_url: 'x'.repeat(700001) })));
  });

  it('a Storage URL fits the image_url limit', async () => {
    const url = 'https://firebasestorage.googleapis.com/v0/b/semoharbs.firebasestorage.app/o/herb_images%2F' +
      'a'.repeat(40) + '.webp?alt=media&token=' + 'b'.repeat(36);
    await assertSucceeds(setDoc(doc(admin(env).firestore(), 'herbs/h5'), herb({ image_url: url })));
  });

  it('admin can batch-set (restore backup style) and delete; users cannot delete', async () => {
    const db = admin(env).firestore();
    const batch = writeBatch(db);
    batch.set(doc(db, 'herbs/h6'), herb({ updated_at: serverTimestamp() }), { merge: true });
    batch.set(doc(db, 'categories/c6'), { name: 'c', icon: null, updated_at: serverTimestamp() }, { merge: true });
    await assertSucceeds(batch.commit());
    await assertFails(deleteDoc(doc(user(env).firestore(), 'herbs/h6')));
    await assertSucceeds(deleteDoc(doc(db, 'herbs/h6')));
  });

  it('meta/catalog: public get (listener), no list, admin-only write', async () => {
    await seed('meta/catalog', { version: 1 });
    await assertSucceeds(getDoc(doc(anon(env).firestore(), 'meta/catalog')));
    await assertFails(getDocs(collection(anon(env).firestore(), 'meta')));
    await assertFails(updateDoc(doc(user(env).firestore(), 'meta/catalog'), { version: 2 }));
    await assertSucceeds(updateDoc(doc(admin(env).firestore(), 'meta/catalog'), { version: 2 }));
  });
});

describe('semo_learned (moderated)', () => {
  const learned = (uid, extra = {}) => ({
    pattern: 'ما فوائد النعناع', response: 'يساعد على الهضم', status: 'pending', submitted_by: uid,
    upvotes: 1, downvotes: 0, voters: [uid], down_voters: [], created_at: serverTimestamp(), updated_at: serverTimestamp(),
    ...extra,
  });
  const id = 'a'.repeat(32);

  it('users create only pending docs they own', async () => {
    const db = user(env).firestore();
    await assertSucceeds(setDoc(doc(db, `semo_learned/${id}`), learned(USER_UID)));
    await assertFails(setDoc(doc(db, `semo_learned/${'b'.repeat(32)}`), learned(USER_UID, { status: 'approved' })));
    await assertFails(setDoc(doc(db, `semo_learned/${'c'.repeat(32)}`), learned(OTHER_UID)));
    await assertFails(setDoc(doc(anon(env).firestore(), `semo_learned/${'d'.repeat(32)}`), learned(USER_UID)));
  });

  it('pending docs are hidden from other users, approved ones are public', async () => {
    await seed(`semo_learned/${id}`, {
      pattern: 'p', response: 'r', status: 'pending', submitted_by: OTHER_UID, upvotes: 1, downvotes: 0,
      voters: [OTHER_UID], down_voters: [],
    });
    await seed(`semo_learned/${'e'.repeat(32)}`, {
      pattern: 'p', response: 'r', status: 'approved', submitted_by: OTHER_UID, upvotes: 1, downvotes: 0,
      voters: [OTHER_UID], down_voters: [],
    });
    await assertFails(getDoc(doc(user(env).firestore(), `semo_learned/${id}`)));
    await assertSucceeds(getDoc(doc(user(env).firestore(), `semo_learned/${'e'.repeat(32)}`)));
    await assertSucceeds(getDoc(doc(admin(env).firestore(), `semo_learned/${id}`)));
  });

  it('legacy documents without a status field are unreadable by non-admins until migrated', async () => {
    await seed(`semo_learned/${'f'.repeat(32)}`, { pattern: 'p', response: 'r' });
    await assertFails(getDoc(doc(user(env).firestore(), `semo_learned/${'f'.repeat(32)}`)));
    await assertSucceeds(getDoc(doc(admin(env).firestore(), `semo_learned/${'f'.repeat(32)}`)));
  });

  it('only the admin can approve', async () => {
    await seed(`semo_learned/${id}`, {
      pattern: 'p', response: 'r', status: 'pending', submitted_by: USER_UID, upvotes: 1, downvotes: 0,
      voters: [USER_UID], down_voters: [],
    });
    await assertFails(updateDoc(doc(user(env).firestore(), `semo_learned/${id}`), { status: 'approved' }));
    await assertSucceeds(updateDoc(doc(admin(env).firestore(), `semo_learned/${id}`), {
      status: 'approved', reviewed_by: 'OWssFNrZDaZfeSlrLF8ReS8O6LM2', updated_at: serverTimestamp(),
    }));
  });
});

describe('closed by default', () => {
  it('unknown collections are not readable or writable', async () => {
    await assertFails(getDoc(doc(admin(env).firestore(), 'secrets/s1')));
    await assertFails(setDoc(doc(admin(env).firestore(), 'secrets/s1'), { a: 1 }));
  });

  it('feedback and devices are not readable by ordinary users', async () => {
    await seed('feedback/11111111-1111-1111-1111-111111111111', { message: 'm', sender_uid: OTHER_UID });
    await assertFails(getDoc(doc(user(env).firestore(), 'feedback/11111111-1111-1111-1111-111111111111')));
    await seed(`devices/${OTHER_UID}`, { edition: 'public' });
    await assertFails(getDoc(doc(user(env).firestore(), `devices/${OTHER_UID}`)));
  });
});
