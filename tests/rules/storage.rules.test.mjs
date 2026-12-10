import { after, afterEach, before, describe, it } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { ref, uploadBytes, getBytes, deleteObject } from 'firebase/storage';
import { admin, anon, createEnv, user } from './helpers.mjs';

let env;
before(async () => { env = await createEnv('demo-harbs-storage'); });
after(async () => { await env.cleanup(); });
afterEach(async () => { await env.clearStorage(); });

const bytes = (n) => new Uint8Array(n).fill(7);
const WEBP = { contentType: 'image/webp' };
const ONE_AND_A_HALF_MIB = 1572864;

describe('herb_images/ and blend_images/', () => {
  it('admin may upload a small WebP/JPEG/PNG', async () => {
    const s = admin(env).storage();
    await assertSucceeds(uploadBytes(ref(s, 'herb_images/a.webp'), bytes(100), WEBP));
    await assertSucceeds(uploadBytes(ref(s, 'herb_images/b.jpg'), bytes(100), { contentType: 'image/jpeg' }));
    await assertSucceeds(uploadBytes(ref(s, 'blend_images/c.png'), bytes(100), { contentType: 'image/png' }));
  });

  it('admin upload at or above 1.5 MiB is rejected, just below is accepted', async () => {
    const s = admin(env).storage();
    await assertFails(uploadBytes(ref(s, 'herb_images/big.webp'), bytes(ONE_AND_A_HALF_MIB), WEBP));
    await assertSucceeds(uploadBytes(ref(s, 'herb_images/ok.webp'), bytes(ONE_AND_A_HALF_MIB - 1), WEBP));
  });

  it('disallowed content types are rejected', async () => {
    const s = admin(env).storage();
    await assertFails(uploadBytes(ref(s, 'herb_images/x.svg'), bytes(10), { contentType: 'image/svg+xml' }));
    await assertFails(uploadBytes(ref(s, 'herb_images/x.html'), bytes(10), { contentType: 'text/html' }));
    await assertFails(uploadBytes(ref(s, 'herb_images/x.gif'), bytes(10), { contentType: 'image/gif' }));
  });

  it('non-admins and anonymous users cannot write or delete', async () => {
    await assertFails(uploadBytes(ref(user(env).storage(), 'herb_images/u.webp'), bytes(10), WEBP));
    await assertFails(uploadBytes(ref(anon(env).storage(), 'herb_images/u.webp'), bytes(10), WEBP));
    await assertSucceeds(uploadBytes(ref(admin(env).storage(), 'herb_images/d.webp'), bytes(10), WEBP));
    await assertFails(deleteObject(ref(user(env).storage(), 'herb_images/d.webp')));
    await assertSucceeds(deleteObject(ref(admin(env).storage(), 'herb_images/d.webp')));
  });

  it('everyone can read', async () => {
    await assertSucceeds(uploadBytes(ref(admin(env).storage(), 'blend_images/r.webp'), bytes(10), WEBP));
    await assertSucceeds(getBytes(ref(anon(env).storage(), 'blend_images/r.webp')));
    await assertSucceeds(getBytes(ref(user(env).storage(), 'blend_images/r.webp')));
  });

  it('writes outside the two image folders are rejected, even for the admin', async () => {
    const s = admin(env).storage();
    await assertFails(uploadBytes(ref(s, 'other/a.webp'), bytes(10), WEBP));
    await assertFails(uploadBytes(ref(s, 'a.webp'), bytes(10), WEBP));
    await assertFails(uploadBytes(ref(s, 'herb_images/sub/a.webp'), bytes(10), WEBP));
  });

  it('unsafe file names are rejected', async () => {
    const s = admin(env).storage();
    await assertFails(uploadBytes(ref(s, 'herb_images/' + 'a'.repeat(129) + '.webp'), bytes(10), WEBP));
    await assertFails(uploadBytes(ref(s, 'herb_images/has space.webp'), bytes(10), WEBP));
  });

  it('paths outside the image folders are not readable', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await uploadBytes(ref(ctx.storage(), 'private/secret.webp'), bytes(10), WEBP);
    });
    await assertFails(getBytes(ref(anon(env).storage(), 'private/secret.webp')));
  });
});
