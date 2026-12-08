'use strict';

// SW-012 experiment only. Never imported into a release application source set.
window.storageProbe = (() => {
  const events = [];
  const stores = ['programMetadata', 'sessionLogs'];
  let held;

  function open(name, version = 2, abortUpgrade = false) {
    if (!/^sw012-[a-z0-9-]+$/.test(name)) throw new Error('Dedicated fixture database required');
    return new Promise((resolve, reject) => {
      const request = indexedDB.open(name, version);
      request.onblocked = () => events.push('blocked');
      request.onerror = () => reject(request.error);
      request.onupgradeneeded = event => {
        const db = request.result;
        const tx = request.transaction;
        if (event.oldVersion < 1) {
          for (const store of stores) db.createObjectStore(store, { keyPath: ['accountId', 'id'] });
        }
        if (event.oldVersion < 2 && version >= 2) {
          db.createObjectStore('preferences', { keyPath: 'accountId' });
          for (const name of stores) {
            const store = tx.objectStore(name);
            store.createIndex('byAccount', 'accountId');
            const cursor = store.openCursor();
            cursor.onsuccess = () => {
              const item = cursor.result;
              if (item) { item.update({ ...item.value, schemaVersion: 2 }); item.continue(); }
            };
          }
        }
        // Deliberate test trigger exercises the browser's real upgrade transaction abort.
        if (abortUpgrade) tx.abort();
      };
      request.onsuccess = () => {
        const db = request.result;
        db.onversionchange = () => db.close();
        resolve(db);
      };
    });
  }

  function transaction(db, names, mode, work) {
    return new Promise((resolve, reject) => {
      const tx = db.transaction(names, mode);
      let value;
      tx.oncomplete = () => resolve(value); // Request success alone is not a committed save.
      tx.onabort = () => reject(tx.error || new DOMException('Aborted fixture transaction', 'AbortError'));
      try { work(tx, result => { value = result; }); }
      catch (error) { tx.abort(); reject(error); }
    });
  }

  async function using(name, action, version = 2) {
    const db = await open(name, version);
    try { return await action(db); }
    finally { db.close(); }
  }

  async function seedVersionOne(name) {
    return using(name, db => transaction(db, stores, 'readwrite', tx => {
      tx.objectStore('programMetadata').put({ accountId: 'fixture-a', id: 'same-id',
        programVersionId: 'program-v1', title: 'برنامهٔ نمونه / authored title' });
      tx.objectStore('sessionLogs').put({ accountId: 'fixture-a', id: 'same-id',
        programVersionId: 'program-v1', clientSetId: 'set-001', reps: 8, weightKg: '12.5',
        recordedAt: '2026-12-07T00:00:00Z' });
    }), 1);
  }

  async function inspect(name, version = 2) {
    return using(name, db => {
      const names = Array.from(db.objectStoreNames);
      const result = { version: db.version, storeNames: names, rows: {}, indexes: {} };
      return transaction(db, names, 'readonly', (tx, set) => {
        set(result);
        for (const name of names) {
          const store = tx.objectStore(name);
          result.indexes[name] = Array.from(store.indexNames);
          store.getAll().onsuccess = event => { result.rows[name] = event.target.result; };
        }
      });
    }, version);
  }

  async function putAccount(name, accountId) {
    return using(name, db => transaction(db, stores, 'readwrite', tx => {
      tx.objectStore('programMetadata').put({ accountId, id: 'same-id', schemaVersion: 2, programVersionId: 'program-v1', title: accountId });
      tx.objectStore('sessionLogs').put({ accountId, id: 'same-id', schemaVersion: 2, clientSetId: 'set-001', reps: 8, weightKg: '12.5' });
    }));
  }

  async function readAccount(name, accountId) {
    return using(name, db => {
      const result = {};
      return transaction(db, stores, 'readonly', (tx, set) => {
        set(result);
        for (const name of stores) {
          tx.objectStore(name).index('byAccount').getAll(accountId).onsuccess = event => { result[name] = event.target.result; };
        }
      });
    });
  }

  async function preferences(name, accountId, language, appearance) {
    return using(name, db => transaction(db, ['preferences'], 'readwrite', tx => {
      tx.objectStore('preferences').put({ accountId, language, appearance });
    }));
  }

  async function duplicateAbort(name) {
    return using(name, db => transaction(db, stores, 'readwrite', tx => {
      tx.objectStore('programMetadata').put({ accountId: 'fixture-a', id: 'same-id', title: 'MUST ROLL BACK' });
      tx.objectStore('sessionLogs').add({ accountId: 'fixture-a', id: 'same-id', clientSetId: 'duplicate' });
    }));
  }

  async function quotaWrite(name) {
    const bytes = new Uint8Array(2 * 1024 * 1024);
    for (let offset = 0; offset < bytes.length; offset += 65536) crypto.getRandomValues(bytes.subarray(offset, offset + 65536));
    const payload = bytes.buffer;
    return using(name, db => transaction(db, stores, 'readwrite', tx => {
      tx.objectStore('programMetadata').put({ accountId: 'fixture-a', id: 'quota-marker', title: 'MUST ROLL BACK' });
      tx.objectStore('sessionLogs').put({ accountId: 'fixture-a', id: 'quota-payload', payload });
    }));
  }

  async function removeAccount(name, accountId) {
    return using(name, db => transaction(db, [...stores, 'preferences'], 'readwrite', tx => {
      for (const name of stores) {
        const request = tx.objectStore(name).index('byAccount').openCursor(IDBKeyRange.only(accountId));
        request.onsuccess = () => {
          const cursor = request.result;
          if (cursor) { cursor.delete(); cursor.continue(); }
        };
      }
      tx.objectStore('preferences').delete(accountId);
    }));
  }

  async function holdVersionOne(name) {
    held = await open(name, 1);
    held.onversionchange = () => events.push('versionchange-held-for-test');
  }

  return { events, seedVersionOne, inspect, putAccount, readAccount, preferences,
    duplicateAbort, quotaWrite, removeAccount, holdVersionOne,
    releaseHeld: () => { held.close(); held = undefined; },
    migrate: async (name, abortUpgrade = false) => { const db = await open(name, 2, abortUpgrade); const version = db.version; db.close(); return version; },
    oldClient: async name => { const db = await open(name, 1); db.close(); },
  };
})();
