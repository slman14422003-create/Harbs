import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { initializeTestEnvironment } from '@firebase/rules-unit-testing';

const root = join(dirname(fileURLToPath(import.meta.url)), '..', '..');

export const ADMIN_UID = 'OWssFNrZDaZfeSlrLF8ReS8O6LM2';
export const USER_UID = 'user-1';
export const OTHER_UID = 'user-2';

export async function createEnv(projectId) {
  return initializeTestEnvironment({
    projectId,
    firestore: { rules: readFileSync(join(root, 'firestore.rules'), 'utf8') },
    storage: { rules: readFileSync(join(root, 'storage.rules'), 'utf8') },
  });
}

export const admin = (env) => env.authenticatedContext(ADMIN_UID);
export const user = (env) => env.authenticatedContext(USER_UID);
export const anon = (env) => env.unauthenticatedContext();
