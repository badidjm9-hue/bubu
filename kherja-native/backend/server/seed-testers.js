#!/usr/bin/env node
// Seed / list / purge the FICTIONAL pre-launch tester accounts (see tester.js, design/status/tester_accounts.md).
//   node seed-testers.js            idempotent seed (same DB selection as server.js: KHERJA_DB or DB_DRIVER=postgres + DATABASE_URL)
//   node seed-testers.js --list
//   node seed-testers.js --purge    hard-deletes every users.is_tester=1 row and what references it
// The accounts can only sign in while the SERVER runs with TESTER_MODE=true.
'use strict';
const { openDb } = require('./db');
const tester = require('./tester');
const db = openDb();
const arg = process.argv[2];
try {
  if (arg === '--purge') console.log('purged:', JSON.stringify(tester.purgeTesters(db)));
  else if (arg === '--list') console.table(db.prepare('SELECT phone, full_name, role, gender, status FROM users WHERE is_tester = 1 ORDER BY phone').all());
  else if (arg === undefined) {
    const { withTransaction } = require('./db');
    console.table(withTransaction(db, () => tester.seedTesters(db)));
    if (!tester.TESTER_MODE) console.log('NOTE: TESTER_MODE is not "true" in this shell. Accounts are seeded but sign-in stays disabled until the server runs with TESTER_MODE=true.');
    else console.log('Tester OTP for the listed phones: ' + (tester.hasExplicitOtp() ? '(from TESTER_OTP)' : tester.TESTER_OTP + ' (default; set TESTER_OTP to change)'));
  } else { console.error('usage: node seed-testers.js [--list|--purge]'); process.exitCode = 2; }
} finally { db.close(); }
