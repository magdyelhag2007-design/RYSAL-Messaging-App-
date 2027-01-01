const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const { createRequire } = require("node:module");
const { arrayUnion } = createRequire(require.resolve("@firebase/rules-unit-testing"))("firebase/firestore");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const MAGDY_UID = "uid_magdy_owner";
const USER2_UID = "uid_alice_two";
const USER3_UID = "uid_bob_three";
const INTRUDER_UID = "uid_intruder_four";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowMinus(ms = 1000) {
  return new Date(Date.now() - ms);
}

function makeUserPayload(uid, username, displayName, role, ts) {
  return {
    uid,
    username,
    displayName,
    bio: "RYSAL member",
    role,
    accountStatus: "ACTIVE",
    privacyLastSeen: "FRIENDS",
    privacyPhoto: "EVERYONE",
    privacyStories: "FRIENDS",
    online: true,
    appVersionCode: 1,
    lastSeenAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
}

const MAGDY_EMAIL = "magdyelhaag2@gmail.com";

function magdyCtx() {
  return testEnv.authenticatedContext(MAGDY_UID, { email: MAGDY_EMAIL, email_verified: true });
}

function userCtx(uid, email = "user@example.com") {
  return testEnv.authenticatedContext(uid, { email, email_verified: true });
}

async function seedOwnerAndUsers(openReg = true) {
  const ts = nowMinus(5000);
  const magdyDb = magdyCtx().firestore();
  const batch = magdyDb.batch();
  batch.set(magdyDb.collection("system").doc("owner_lock"), {
    ownerUid: MAGDY_UID,
    ownerUsername: "magdy",
    registrationOpen: false,
    establishedAt: ts,
    updatedAt: ts,
  });
  batch.set(magdyDb.collection("users").doc(MAGDY_UID), makeUserPayload(MAGDY_UID, "magdy", "Magdy", "OWNER", ts));
  batch.set(magdyDb.collection("usernames").doc("magdy"), {
    uid: MAGDY_UID,
    username: "magdy",
    displayName: "Magdy",
    bio: "Founder",
    createdAt: ts,
    updatedAt: ts,
  });
  await batch.commit();

  if (openReg) {
    // Only AFTER Magdy's OWNER lock is committed does Magdy open registration!
    await magdyDb.collection("system").doc("owner_lock").update({
      registrationOpen: true,
      updatedAt: nowMinus(4000),
    });

    const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
    await u2Db.collection("users").doc(USER2_UID).set(makeUserPayload(USER2_UID, "alice", "Alice", "USER", ts));
    await u2Db.collection("usernames").doc("alice").set({
      uid: USER2_UID, username: "alice", displayName: "Alice", bio: "Hi", createdAt: ts, updatedAt: ts,
    });

    const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
    await u3Db.collection("users").doc(USER3_UID).set(makeUserPayload(USER3_UID, "bob", "Bob", "USER", ts));
    await u3Db.collection("usernames").doc("bob").set({
      uid: USER3_UID, username: "bob", displayName: "Bob", bio: "Hello", createdAt: ts, updatedAt: ts,
    });
  }
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("01. Unauthenticated requests denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("system").doc("owner_lock").get());
  await assertFails(unauth.collection("usernames").doc("magdy").get());
  await assertFails(unauth.collection("users").get());
  await assertFails(unauth.collection("conversations").get());
  await assertFails(unauth.collection("stories").get());
  await assertFails(unauth.collection("releases").get());
});

test("02. First account (Magdy verified email) establishes sole OWNER with registration CLOSED; strangers & unverified rejected", async () => {
  const ts = nowMinus(2000);
  // Stranger trying to claim OWNER before Magdy MUST fail
  const strangerDb = userCtx(USER2_UID, "stranger@example.com").firestore();
  await assertFails(strangerDb.collection("system").doc("owner_lock").set({
    ownerUid: USER2_UID, ownerUsername: "stranger", registrationOpen: false, establishedAt: ts, updatedAt: ts,
  }));
  // Unverified Magdy email trying to claim OWNER MUST fail
  const unverifiedDb = testEnv.authenticatedContext(MAGDY_UID, { email: MAGDY_EMAIL, email_verified: false }).firestore();
  await assertFails(unverifiedDb.collection("system").doc("owner_lock").set({
    ownerUid: MAGDY_UID, ownerUsername: "magdy", registrationOpen: false, establishedAt: ts, updatedAt: ts,
  }));
  // Magdy trying to bootstrap with registrationOpen=true MUST fail (must stay closed until after lock!)
  const magdyDb = magdyCtx().firestore();
  await assertFails(magdyDb.collection("system").doc("owner_lock").set({
    ownerUid: MAGDY_UID, ownerUsername: "magdy", registrationOpen: true, establishedAt: ts, updatedAt: ts,
  }));
  // Valid atomic bootstrap by verified Magdy with registrationOpen=false SUCCEEDS
  const batch = magdyDb.batch();
  batch.set(magdyDb.collection("system").doc("owner_lock"), {
    ownerUid: MAGDY_UID, ownerUsername: "magdy", registrationOpen: false, establishedAt: ts, updatedAt: ts,
  });
  batch.set(magdyDb.collection("users").doc(MAGDY_UID), makeUserPayload(MAGDY_UID, "magdy", "Magdy", "OWNER", ts));
  batch.set(magdyDb.collection("usernames").doc("magdy"), {
    uid: MAGDY_UID, username: "magdy", displayName: "Magdy", bio: "Owner", createdAt: ts, updatedAt: ts,
  });
  batch.set(magdyDb.collection("users").doc(MAGDY_UID).collection("private").doc("account"), {
    uid: MAGDY_UID, email: MAGDY_EMAIL, emailVerified: true, createdAt: ts, updatedAt: ts,
  });
  await assertSucceeds(batch.commit());
});

test("03. Registration & username reservation blocked while registrationOpen is false after owner bootstrap", async () => {
  await seedOwnerAndUsers(false);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  await assertFails(u2Db.collection("users").doc(USER2_UID).set(makeUserPayload(USER2_UID, "alice", "Alice", "USER", ts)));
  await assertFails(u2Db.collection("usernames").doc("alice").set({
    uid: USER2_UID, username: "alice", displayName: "Alice", bio: "Hi", createdAt: ts, updatedAt: ts,
  }));
});

test("04. Concurrent owner claims allow ONLY Magdy as 1 OWNER and reject the second", async () => {
  const ts = nowMinus(1000);
  const magdyDb = magdyCtx().firestore();
  const u2Db = userCtx(USER2_UID, "attacker@example.com").firestore();
  const results = await Promise.allSettled([
    magdyDb.collection("system").doc("owner_lock").set({
      ownerUid: MAGDY_UID, ownerUsername: "magdy", registrationOpen: false, establishedAt: ts, updatedAt: ts,
    }),
    u2Db.collection("system").doc("owner_lock").set({
      ownerUid: USER2_UID, ownerUsername: "attacker", registrationOpen: false, establishedAt: ts, updatedAt: ts,
    }),
  ]);
  const ok = results.filter((r) => r.status === "fulfilled").length;
  const fail = results.filter((r) => r.status === "rejected").length;
  if (ok !== 1 || fail !== 1) throw new Error(`Race failed: ok=${ok}, fail=${fail}`);
});

test("05. Second/third accounts get USER only; cannot self-promote, be promoted, or access ANY admin endpoint", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(500);
  const magdyDb = magdyCtx().firestore();
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  // User self-promotion blocked (USER2 & USER3)
  await assertFails(u2Db.collection("users").doc(USER2_UID).update({ role: "OWNER", updatedAt: ts }));
  await assertFails(u3Db.collection("users").doc(USER3_UID).update({ role: "OWNER", updatedAt: ts }));
  // Even changing username cannot grant OWNER
  await assertFails(u2Db.collection("users").doc(USER2_UID).update({ username: "magdy", role: "OWNER", updatedAt: ts }));
  // Even OWNER cannot create a second OWNER
  await assertFails(magdyDb.collection("users").doc(USER2_UID).update({ role: "OWNER", updatedAt: ts }));
  // Intruder trying to sign up as OWNER blocked
  const intDb = userCtx(INTRUDER_UID, "evil@example.com").firestore();
  await assertFails(intDb.collection("users").doc(INTRUDER_UID).set(makeUserPayload(INTRUDER_UID, "evil", "Evil", "OWNER", ts)));
  // Direct Owner-Panel / Admin API calls by USER2 and USER3 MUST ALL BE REJECTED by server!
  for (const db of [u2Db, u3Db]) {
    await assertFails(db.collection("users").get());
    await assertFails(db.collection("audit_logs").get());
    await assertFails(db.collection("owner_metrics").get());
    await assertFails(db.collection("reports").get());
    await assertFails(db.collection("system").doc("owner_lock").update({ registrationOpen: false, updatedAt: ts }));
    await assertFails(db.collection("system").doc("config").set({
      maintenanceMode: true, maxFileSizeMb: 1, announcement: "hacked",
      minSupportedVersionCode: 1, latestVersionCode: 1, updatedAt: ts,
    }));
    await assertFails(db.collection("users").doc(USER2_UID).update({ accountStatus: "BANNED", updatedAt: ts }));
    await assertFails(db.collection("releases").doc("fake_rel").set({
      versionCode: 99, versionName: "9.9.9", changelog: "fake", downloadUrl: "https://evil.test",
      sha256: "abc", mandatory: true, active: true, publishedByUid: USER2_UID, createdAt: ts, updatedAt: ts,
    }));
  }
});

test("06. Banned user cannot unban self; Owner CAN suspend/ban/reactivate", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(500);
  const magdyDb = testEnv.authenticatedContext(MAGDY_UID).firestore();
  const u2Db = testEnv.authenticatedContext(USER2_UID).firestore();
  await assertSucceeds(magdyDb.collection("users").doc(USER2_UID).update({ accountStatus: "BANNED", updatedAt: ts }));
  await assertFails(u2Db.collection("users").doc(USER2_UID).update({ accountStatus: "ACTIVE", updatedAt: nowMinus(100) }));
  await assertSucceeds(magdyDb.collection("users").doc(USER2_UID).update({ accountStatus: "ACTIVE", updatedAt: nowMinus(50) }));
});

test("07. PII email isolation: private account readable only by its own UID", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(500);
  const u2Db = testEnv.authenticatedContext(USER2_UID).firestore();
  const magdyDb = testEnv.authenticatedContext(MAGDY_UID).firestore();
  await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("private").doc("account").set({
    uid: USER2_UID, email: "alice@example.com", emailVerified: true, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("private").doc("account").get());
  await assertFails(magdyDb.collection("users").doc(USER2_UID).collection("private").doc("account").get());
});

test("08. Exact @username lookup works; directory listing & duplicate username blocked", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(500);
  const u2Db = testEnv.authenticatedContext(USER2_UID).firestore();
  const u3Db = testEnv.authenticatedContext(USER3_UID).firestore();
  await assertSucceeds(u2Db.collection("usernames").doc("bob").get());
  await assertFails(u2Db.collection("usernames").get());
  // Duplicate claim blocked
  await assertFails(u3Db.collection("usernames").doc("alice").set({
    uid: USER3_UID, username: "alice", displayName: "Fake", bio: "", createdAt: ts, updatedAt: ts,
  }));
});

test("09. Friend request full flow: pre-check non-existent docs, send, block duplicates, receive, accept (BOTH contacts), reject, cancel, block outsiders", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "evil@example.com").firestore();
  const reqId = `${USER2_UID}_${USER3_UID}`;
  const reverseReqId = `${USER3_UID}_${USER2_UID}`;

  // EXACT reproduction of RysalRepository.sendFriendRequest() BEFORE doc exists!
  await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID).get());
  await assertSucceeds(u2Db.collection("friend_requests").doc(reverseReqId).get());
  await assertSucceeds(u2Db.collection("friend_requests").doc(reqId).get());

  // Outsider CANNOT probe existence of Alice<->Bob request (before OR after creation)
  await assertFails(intDb.collection("friend_requests").doc(reqId).get());

  // Alice sends friend request to Bob
  await assertSucceeds(u2Db.collection("friend_requests").doc(reqId).set({
    fromUid: USER2_UID, toUid: USER3_UID, fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "bob", toDisplayName: "Bob", status: "PENDING", memberUids: [USER2_UID, USER3_UID],
    createdAt: ts, updatedAt: ts,
  }));

  // Duplicate create on existing request blocked
  await assertFails(u2Db.collection("friend_requests").doc(reqId).set({
    fromUid: USER2_UID, toUid: USER3_UID, fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "bob", toDisplayName: "Bob", status: "PENDING", memberUids: [USER2_UID, USER3_UID],
    createdAt: nowMinus(400), updatedAt: nowMinus(400),
  }));

  // Bob receives request via get & list query
  const received = await assertSucceeds(u3Db.collection("friend_requests").doc(reqId).get());
  if (!received.exists || received.data().status !== "PENDING") {
    throw new Error("Bob did not receive PENDING friend request");
  }
  await assertSucceeds(u3Db.collection("friend_requests").where("memberUids", "array-contains", USER3_UID).get());

  // Outsider STILL cannot read Alice<->Bob request after creation
  await assertFails(intDb.collection("friend_requests").doc(reqId).get());

  // Sender cannot fake accept
  await assertFails(u2Db.collection("friend_requests").doc(reqId).update({ status: "ACCEPTED", updatedAt: nowMinus(300) }));

  // Bob accepts atomically creating BOTH contact docs
  const batch = u3Db.batch();
  batch.update(u3Db.collection("friend_requests").doc(reqId), { status: "ACCEPTED", updatedAt: nowMinus(200) });
  batch.set(u3Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID), {
    ownerUid: USER3_UID, friendUid: USER2_UID, friendUsername: "alice", friendDisplayName: "Alice",
    relation: "FRIEND", createdAt: ts, updatedAt: ts,
  });
  batch.set(u3Db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID), {
    ownerUid: USER2_UID, friendUid: USER3_UID, friendUsername: "bob", friendDisplayName: "Bob",
    relation: "FRIEND", createdAt: ts, updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Verify friendship appears in BOTH users' contact lists
  const aliceContact = await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID).get());
  const bobContact = await assertSucceeds(u3Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).get());
  if (!aliceContact.exists || aliceContact.data().relation !== "FRIEND") throw new Error("Missing contact for Alice");
  if (!bobContact.exists || bobContact.data().relation !== "FRIEND") throw new Error("Missing contact for Bob");

  // Reject & resend & cancel lifecycle using Intruder
  const rejId = `${USER2_UID}_${INTRUDER_UID}`;
  await assertSucceeds(u2Db.collection("friend_requests").doc(rejId).get());
  await assertSucceeds(u2Db.collection("friend_requests").doc(rejId).set({
    fromUid: USER2_UID, toUid: INTRUDER_UID, fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "evil", toDisplayName: "Evil", status: "PENDING", memberUids: [USER2_UID, INTRUDER_UID],
    createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(intDb.collection("friend_requests").doc(rejId).update({ status: "REJECTED", updatedAt: nowMinus(150) }));
  await assertSucceeds(u2Db.collection("friend_requests").doc(rejId).update({ status: "PENDING", updatedAt: nowMinus(100) }));
  await assertSucceeds(u2Db.collection("friend_requests").doc(rejId).update({ status: "CANCELLED", updatedAt: nowMinus(50) }));
});

test("10. Direct chat messaging lifecycle: pre-check non-existent DM, send, reply, edit, pin, delete-for-all, read receipt, block OWNER spying", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const magdyDb = magdyCtx().firestore();
  const convId = `dm_${USER2_UID}_${USER3_UID}`;
  const convRef = u2Db.collection("conversations").doc(convId);

  // Member pre-check before DM exists SUCCEEDS; outsider/OWNER spying FAILS even before creation!
  await assertSucceeds(convRef.get());
  await assertFails(magdyDb.collection("conversations").doc(convId).get());

  await assertSucceeds(convRef.set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob" },
    participantUsernames: { [USER2_UID]: "alice", [USER3_UID]: "bob" },
    lastMessageText: "", lastMessageType: "TEXT", lastMessageSenderUid: USER2_UID,
    lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [], createdAt: ts, updatedAt: ts,
  }));

  // Alice sends msg1
  const m1 = convRef.collection("messages").doc("msg_001");
  await assertSucceeds(m1.set({
    conversationId: convId, senderUid: USER2_UID, senderName: "Alice", memberUids: [USER2_UID, USER3_UID],
    text: "السلام عليكم", type: "TEXT", status: "SENT", forwarded: false, edited: false,
    pinned: false, deletedForAll: false, deletedForUids: [], deliveredToUids: [], readByUids: [],
    createdAt: ts, updatedAt: ts,
  }));

  // Alice edits msg1
  await assertSucceeds(m1.update({ text: "السلام عليكم ورحمة الله", edited: true, updatedAt: nowMinus(1000) }));

  // Sender cannot fake recipient READ status before recipient reads
  await assertFails(m1.update({ status: "READ", readByUids: [USER3_UID], updatedAt: nowMinus(600) }));

  // Bob marks DELIVERED & READ
  const bobM1 = u3Db.collection("conversations").doc(convId).collection("messages").doc("msg_001");
  await assertSucceeds(bobM1.update({
    status: "READ", deliveredToUids: [USER3_UID], readByUids: [USER3_UID], updatedAt: nowMinus(500),
  }));

  // Bob cannot edit Alice's message text
  await assertFails(bobM1.update({ text: "Hacked!", edited: true, updatedAt: nowMinus(400) }));

  // No-op updatedAt-only write is rejected by tightened rule
  await assertFails(m1.update({ status: "READ", readByUids: [USER3_UID], updatedAt: nowMinus(300) }));

  // Bob replies quoting msg_001
  const bobM2 = u3Db.collection("conversations").doc(convId).collection("messages").doc("msg_002");
  await assertSucceeds(bobM2.set({
    conversationId: convId, senderUid: USER3_UID, senderName: "Bob", memberUids: [USER2_UID, USER3_UID],
    text: "وعليكم السلام", type: "TEXT", status: "SENT", replyToId: "msg_001",
    replyToText: "السلام عليكم ورحمة الله", replyToSender: "Alice",
    forwarded: false, edited: false, pinned: false, deletedForAll: false,
    deletedForUids: [], deliveredToUids: [], readByUids: [], createdAt: nowMinus(200), updatedAt: nowMinus(200),
  }));

  // Alice pins & deletes msg_001 for everyone
  await assertSucceeds(m1.update({ pinned: true, deletedForUids: [], updatedAt: nowMinus(150) }));
  await assertSucceeds(m1.update({ text: "", deletedForAll: true, mediaInlineData: "", updatedAt: nowMinus(100) }));

  // Even OWNER cannot spy on private messages!
  await assertFails(magdyDb.collection("conversations").doc(convId).get());
  await assertFails(magdyDb.collection("conversations").doc(convId).collection("messages").doc("msg_002").get());
});

test("11. Voice note, compressed image, and file metadata payloads accepted within bounds", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = testEnv.authenticatedContext(USER2_UID).firestore();
  const convId = `dm_${USER2_UID}_${USER3_UID}`;
  await u2Db.collection("conversations").doc(convId).set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    createdAt: ts, updatedAt: ts,
  });
  const msgs = u2Db.collection("conversations").doc(convId).collection("messages");
  await assertSucceeds(msgs.doc("voice_1").set({
    conversationId: convId, senderUid: USER2_UID, senderName: "Alice", memberUids: [USER2_UID, USER3_UID],
    text: "", type: "VOICE", status: "SENT", forwarded: false, edited: false, pinned: false,
    deletedForAll: false, deletedForUids: [], deliveredToUids: [], readByUids: [],
    mediaInlineData: "AAAA", voiceDurationSec: 12, waveform: [15, 45, 70, 30], createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(msgs.doc("file_1").set({
    conversationId: convId, senderUid: USER2_UID, senderName: "Alice", memberUids: [USER2_UID, USER3_UID],
    text: "contract.pdf", type: "FILE", status: "SENT", forwarded: false, edited: false, pinned: false,
    deletedForAll: false, deletedForUids: [], deliveredToUids: [], readByUids: [],
    attachmentName: "contract.pdf", attachmentMime: "application/pdf", attachmentSizeBytes: 123456,
    createdAt: ts, updatedAt: ts,
  }));
});

test("12. Group permissions: admin updates info, non-admin cannot tamper members, owner deletes", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = testEnv.authenticatedContext(USER2_UID).firestore();
  const u3Db = testEnv.authenticatedContext(USER3_UID).firestore();
  const grpId = "grp_team_rysal";
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).set({
    type: "GROUP", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID], ownerUid: USER2_UID,
    title: "RYSAL VIP", description: "Launch team", inviteCode: "INVITE123",
    participantNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob" },
    participantUsernames: { [USER2_UID]: "alice", [USER3_UID]: "bob" },
    lastMessageText: "Created", lastMessageType: "SYSTEM", lastMessageSenderUid: USER2_UID,
    lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [], createdAt: ts, updatedAt: ts,
  }));
  // Non-admin Bob cannot rename group
  await assertFails(u3Db.collection("conversations").doc(grpId).update({ title: "Hijacked", updatedAt: nowMinus(100) }));
  // Non-admin Bob cannot delete group
  await assertFails(u3Db.collection("conversations").doc(grpId).delete());
  // Non-admin Bob CAN leave group himself
  await assertSucceeds(u3Db.collection("conversations").doc(grpId).update({ memberUids: [USER2_UID], adminUids: [USER2_UID], updatedAt: nowMinus(50) }));
  // Owner Alice CAN delete group
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).delete());
});

test("13. Stories 24h visibility, viewer tracking, archive, and outsider denial", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = testEnv.authenticatedContext(USER2_UID).firestore();
  const u3Db = testEnv.authenticatedContext(USER3_UID).firestore();
  const intDb = testEnv.authenticatedContext(INTRUDER_UID).firestore();
  const sid = "st_001";
  await assertSucceeds(u2Db.collection("stories").doc(sid).set({
    authorUid: USER2_UID, authorUsername: "alice", authorDisplayName: "Alice", caption: "Evening gold",
    mediaType: "TEXT", bgColorHex: "#1C1609", allowedUids: [USER2_UID, USER3_UID],
    hiddenFromUids: [INTRUDER_UID], viewerUids: [], archived: false, createdAt: ts,
    expiresAtMs: Date.now() + 86400000,
  }));
  // Allowed friend Bob can view & record himself in viewerUids
  await assertSucceeds(u3Db.collection("stories").doc(sid).update({ viewerUids: [USER3_UID] }));
  // Hidden intruder CANNOT read
  await assertFails(intDb.collection("stories").doc(sid).get());
  // Author can archive and delete
  await assertSucceeds(u2Db.collection("stories").doc(sid).update({ archived: true }));
  await assertSucceeds(u2Db.collection("stories").doc(sid).delete());
});

test("14. Sessions isolation: remote revoke only by session owner", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = testEnv.authenticatedContext(USER2_UID).firestore();
  const u3Db = testEnv.authenticatedContext(USER3_UID).firestore();
  await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("sessions").doc("sess_1").set({
    uid: USER2_UID, deviceName: "Pixel 9", platform: "Android", appVersionCode: 1,
    revoked: false, createdAt: ts, lastActiveAt: ts,
  }));
  await assertFails(u3Db.collection("users").doc(USER2_UID).collection("sessions").doc("sess_1").update({ revoked: true, lastActiveAt: nowMinus(100) }));
  await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("sessions").doc("sess_1").update({ revoked: true, lastActiveAt: nowMinus(100) }));
});

test("15. Reports & Audit logs: USER submits report, only OWNER reads/resolves, audit immutable", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const magdyDb = testEnv.authenticatedContext(MAGDY_UID).firestore();
  const u2Db = testEnv.authenticatedContext(USER2_UID).firestore();
  await assertSucceeds(u2Db.collection("reports").doc("rep_1").set({
    reporterUid: USER2_UID, targetUid: USER3_UID, targetUsername: "bob",
    reason: "Spam", details: "Repeated requests", status: "OPEN", createdAt: ts, updatedAt: ts,
  }));
  await assertFails(u2Db.collection("reports").get());
  await assertSucceeds(magdyDb.collection("reports").get());
  await assertSucceeds(magdyDb.collection("reports").doc("rep_1").update({ status: "RESOLVED", updatedAt: nowMinus(100) }));
  await assertSucceeds(magdyDb.collection("audit_logs").doc("log_1").set({
    actorUid: MAGDY_UID, action: "REPORT_RESOLVED", targetId: "rep_1", result: "SUCCESS", details: "Reviewed", createdAt: ts,
  }));
  await assertFails(u2Db.collection("audit_logs").get());
  await assertFails(magdyDb.collection("audit_logs").doc("log_1").delete());
});

test("16. Owner Update Center: USER sees active releases only, cannot publish/pause; future timestamps rejected", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const magdyDb = testEnv.authenticatedContext(MAGDY_UID).firestore();
  const u2Db = testEnv.authenticatedContext(USER2_UID).firestore();
  await assertFails(u2Db.collection("releases").doc("rel_evil").set({
    versionCode: 99, versionName: "9.9", changelog: "Evil", downloadUrl: "https://x.com/a.apk",
    sha256: "abc", mandatory: true, active: true, publishedByUid: USER2_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertFails(magdyDb.collection("releases").doc("rel_future").set({
    versionCode: 2, versionName: "1.1", changelog: "Future", downloadUrl: "https://x.com/a.apk",
    sha256: "abc", mandatory: false, active: true, publishedByUid: MAGDY_UID,
    createdAt: new Date(Date.now() + 90000), updatedAt: new Date(Date.now() + 90000),
  }));
  await assertSucceeds(magdyDb.collection("releases").doc("rel_v2").set({
    versionCode: 2, versionName: "1.1", changelog: "Fixes", downloadUrl: "https://x.com/v2.apk",
    sha256: "deadbeef1234", mandatory: false, active: true, publishedByUid: MAGDY_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(u2Db.collection("releases").where("active", "==", true).get());
  await assertSucceeds(magdyDb.collection("releases").doc("rel_v2").update({ active: false, updatedAt: nowMinus(100) }));
  await assertFails(u2Db.collection("releases").doc("rel_v2").get());
});

test("17. Verified blue-tick registry: signed-in read OK, regular user write DENIED, OWNER create/update OK, delete DENIED", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const magdyDb = magdyCtx().firestore();
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();

  // Unauthenticated cannot read or write verified registry
  await assertFails(unauthDb.collection("system").doc("verified_registry").get());

  // Regular user CANNOT self-verify or create/modify registry
  await assertFails(u2Db.collection("system").doc("verified_registry").set({
    verifiedUids: [USER2_UID], verifiedUsernames: ["alice"], updatedAt: ts,
  }));

  // Sole OWNER creates registry granting blue tick to Alice
  await assertSucceeds(magdyDb.collection("system").doc("verified_registry").set({
    verifiedUids: [MAGDY_UID, USER2_UID], verifiedUsernames: ["magdy", "alice"], updatedAt: ts,
  }));

  // Signed-in users CAN read the verified registry to render blue ticks
  const snap = await assertSucceeds(u3Db.collection("system").doc("verified_registry").get());
  if (!snap.exists || !snap.data().verifiedUids.includes(USER2_UID)) {
    throw new Error("Expected Alice to appear verified to Bob");
  }

  // Regular user CANNOT list /system/verified_registry or update/delete it
  await assertFails(u2Db.collection("system").doc("verified_registry").update({
    verifiedUids: [MAGDY_UID, USER2_UID, USER3_UID], verifiedUsernames: ["magdy", "alice", "bob"], updatedAt: nowMinus(200),
  }));
  await assertFails(u2Db.collection("system").doc("verified_registry").delete());
  await assertFails(magdyDb.collection("system").doc("verified_registry").delete());

  // Extra unexpected field rejected
  await assertFails(magdyDb.collection("system").doc("verified_registry").update({
    verifiedUids: [MAGDY_UID], verifiedUsernames: ["magdy"], extra: true, updatedAt: nowMinus(100),
  }));

  // Sole OWNER CAN revoke Alice's blue tick
  await assertSucceeds(magdyDb.collection("system").doc("verified_registry").set({
    verifiedUids: [MAGDY_UID], verifiedUsernames: ["magdy"], updatedAt: nowMinus(50),
  }));
});

test("18. Phase 2 reactions: per-UID isolation blocks forging or deleting another user's reaction", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "evil@example.com").firestore();
  const convId = `dm_${USER2_UID}_${USER3_UID}`;

  await assertSucceeds(u2Db.collection("conversations").doc(convId).set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    disappearingTtlSec: 86400, createdAt: ts, updatedAt: ts,
  }));

  const msgRef = u2Db.collection("conversations").doc(convId).collection("messages").doc("m_react");
  await assertSucceeds(msgRef.set({
    conversationId: convId, senderUid: USER2_UID, senderName: "Alice", memberUids: [USER2_UID, USER3_UID],
    text: "Hello", type: "TEXT", status: "SENT", forwarded: false, edited: false, pinned: false,
    deletedForAll: false, deletedForUids: [], deliveredToUids: [], readByUids: [],
    reactions: {}, reactionNames: {}, createdAt: ts, updatedAt: ts,
  }));

  // Alice adds her own reaction
  await assertSucceeds(msgRef.update({
    reactions: { [USER2_UID]: "👍" },
    reactionNames: { [USER2_UID]: "Alice" },
    updatedAt: nowMinus(500),
  }));

  // Bob adds his own reaction without touching Alice's
  const bobMsgRef = u3Db.collection("conversations").doc(convId).collection("messages").doc("m_react");
  await assertSucceeds(bobMsgRef.update({
    reactions: { [USER2_UID]: "👍", [USER3_UID]: "❤️" },
    reactionNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob" },
    updatedAt: nowMinus(400),
  }));

  // Bob CANNOT delete or alter Alice's reaction
  await assertFails(bobMsgRef.update({
    reactions: { [USER3_UID]: "❤️" },
    reactionNames: { [USER3_UID]: "Bob" },
    updatedAt: nowMinus(300),
  }));
  await assertFails(bobMsgRef.update({
    reactions: { [USER2_UID]: "😂", [USER3_UID]: "❤️" },
    reactionNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob" },
    updatedAt: nowMinus(200),
  }));

  // Outsider CANNOT react
  await assertFails(intDb.collection("conversations").doc(convId).collection("messages").doc("m_react").update({
    reactions: { [USER2_UID]: "👍", [USER3_UID]: "❤️", [INTRUDER_UID]: "🔥" },
    reactionNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob", [INTRUDER_UID]: "Evil" },
    updatedAt: nowMinus(100),
  }));
});

test("19. Phase 2 disappearing TTL: valid TTL synced in DM, invalid/excessive TTL rejected", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const convId = `dm_${USER2_UID}_${USER3_UID}`;

  await assertSucceeds(u2Db.collection("conversations").doc(convId).set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    disappearingTtlSec: 0, createdAt: ts, updatedAt: ts,
  }));

  // Peer Bob syncs disappearing timer to 1 hour (3600s)
  await assertSucceeds(u3Db.collection("conversations").doc(convId).update({
    disappearingTtlSec: 3600, updatedAt: nowMinus(500),
  }));
  // Negative or >30 days TTL rejected
  await assertFails(u3Db.collection("conversations").doc(convId).update({
    disappearingTtlSec: -10, updatedAt: nowMinus(400),
  }));
  await assertFails(u3Db.collection("conversations").doc(convId).update({
    disappearingTtlSec: 9999999, updatedAt: nowMinus(300),
  }));
});

test("20. Phase 2 group permissions: permMembersCanSend=false blocks non-admin messages while admins still send", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const grpId = "grp_locked";

  await assertSucceeds(u2Db.collection("conversations").doc(grpId).set({
    type: "GROUP", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID], ownerUid: USER2_UID,
    title: "Announcements", description: "Admin only", inviteCode: "LOCK1",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "SYSTEM",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    permMembersCanSend: false, permMembersCanEditInfo: false, createdAt: ts, updatedAt: ts,
  }));

  // Non-admin Bob CANNOT send normal message
  await assertFails(u3Db.collection("conversations").doc(grpId).collection("messages").doc("bob_msg").set({
    conversationId: grpId, senderUid: USER3_UID, senderName: "Bob", memberUids: [USER2_UID, USER3_UID],
    text: "Trying to bypass lock", type: "TEXT", status: "SENT", forwarded: false, edited: false,
    pinned: false, deletedForAll: false, deletedForUids: [], deliveredToUids: [], readByUids: [],
    createdAt: ts, updatedAt: ts,
  }));

  // Non-admin Bob CANNOT flip permMembersCanSend back to true
  await assertFails(u3Db.collection("conversations").doc(grpId).update({
    permMembersCanSend: true, updatedAt: nowMinus(200),
  }));

  // Non-admin Bob CANNOT edit group info when permMembersCanEditInfo=false
  await assertFails(u3Db.collection("conversations").doc(grpId).update({
    title: "Hacked", updatedAt: nowMinus(150),
  }));

  // Admin Alice CAN send announcement message
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).collection("messages").doc("admin_msg").set({
    conversationId: grpId, senderUid: USER2_UID, senderName: "Alice", memberUids: [USER2_UID, USER3_UID],
    text: "Official update", type: "TEXT", status: "SENT", forwarded: false, edited: false,
    pinned: false, deletedForAll: false, deletedForUids: [], deliveredToUids: [], readByUids: [],
    isAnnouncement: true, createdAt: ts, updatedAt: ts,
  }));
});

test("21. Phase 2 group polls: per-UID vote isolation and admin-only close", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const grpId = "grp_poll";

  await assertSucceeds(u2Db.collection("conversations").doc(grpId).set({
    type: "GROUP", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID], ownerUid: USER2_UID,
    title: "Polls", description: "", inviteCode: "POLL1",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "SYSTEM",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    createdAt: ts, updatedAt: ts,
  }));

  const pollRef = u2Db.collection("conversations").doc(grpId).collection("polls").doc("poll_1");
  await assertSucceeds(pollRef.set({
    conversationId: grpId, question: "Meeting time?", options: ["10 AM", "8 PM"],
    allowMultiple: false, hideResultsUntilClosed: true, closed: false,
    votesByUid: {}, voterNames: {}, createdByUid: USER2_UID, createdByName: "Alice",
    memberUids: [USER2_UID, USER3_UID], createdAt: ts,
  }));

  // Bob votes for option 1
  const bobPoll = u3Db.collection("conversations").doc(grpId).collection("polls").doc("poll_1");
  await assertSucceeds(bobPoll.update({
    votesByUid: { [USER3_UID]: [1] },
    voterNames: { [USER3_UID]: "Bob" },
  }));

  // Alice CANNOT overwrite Bob's vote
  await assertFails(pollRef.update({
    votesByUid: { [USER3_UID]: [0] },
    voterNames: { [USER3_UID]: "Bob" },
  }));

  // Alice adds her own vote preserving Bob's
  await assertSucceeds(pollRef.update({
    votesByUid: { [USER3_UID]: [1], [USER2_UID]: [0] },
    voterNames: { [USER3_UID]: "Bob", [USER2_UID]: "Alice" },
  }));

  // Non-admin non-creator Bob CANNOT close poll
  await assertFails(bobPoll.update({ closed: true }));

  // Creator/admin Alice CAN close poll; subsequent votes blocked
  await assertSucceeds(pollRef.update({ closed: true }));
  await assertFails(bobPoll.update({
    votesByUid: { [USER3_UID]: [0], [USER2_UID]: [0] },
    voterNames: { [USER3_UID]: "Bob", [USER2_UID]: "Alice" },
  }));
});

test("22. Phase 2 admin_logs & violations: admin-only read/review, non-admin denied", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const grpId = "grp_mod";

  await assertSucceeds(u2Db.collection("conversations").doc(grpId).set({
    type: "GROUP", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID], ownerUid: USER2_UID,
    title: "Mod", description: "", inviteCode: "MOD1",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "SYSTEM",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    createdAt: ts, updatedAt: ts,
  }));

  // Admin writes admin log
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).collection("admin_logs").doc("al_1").set({
    conversationId: grpId, actorUid: USER2_UID, actorName: "Alice", action: "PERMS_CHANGED",
    details: "Disabled member sending", adminUids: [USER2_UID], createdAt: ts,
  }));
  // Non-admin Bob cannot read or write admin logs
  await assertFails(u3Db.collection("conversations").doc(grpId).collection("admin_logs").doc("al_1").get());
  await assertFails(u3Db.collection("conversations").doc(grpId).collection("admin_logs").doc("al_2").set({
    conversationId: grpId, actorUid: USER3_UID, actorName: "Bob", action: "FAKE",
    details: "Fake", adminUids: [USER2_UID], createdAt: ts,
  }));

  // Member Bob's anti-spam violation report created; only admin reads/reviews
  await assertSucceeds(u3Db.collection("conversations").doc(grpId).collection("violations").doc("v_1").set({
    conversationId: grpId, userUid: USER3_UID, userName: "Bob", reason: "Spam burst",
    snippet: "spam spam", reviewed: false, adminUids: [USER2_UID], createdAt: ts,
  }));
  await assertFails(u3Db.collection("conversations").doc(grpId).collection("violations").doc("v_1").get());
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).collection("violations").doc("v_1").get());
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).collection("violations").doc("v_1").update({ reviewed: true }));
});

test("23. Phase 2 call_schedules: strictly conversation members can view & respond", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "evil@example.com").firestore();
  const convId = `dm_${USER2_UID}_${USER3_UID}`;

  await assertSucceeds(u2Db.collection("conversations").doc(convId).set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    createdAt: ts, updatedAt: ts,
  }));

  await assertSucceeds(u2Db.collection("conversations").doc(convId).collection("call_schedules").doc("cs_1").set({
    conversationId: convId, proposerUid: USER2_UID, proposerName: "Alice", peerUid: USER3_UID,
    scheduledAtMs: Date.now() + 3600_000, callType: "VIDEO", note: "Sync call",
    status: "PENDING", memberUids: [USER2_UID, USER3_UID], createdAt: ts, updatedAt: ts,
  }));

  // Bob confirms
  await assertSucceeds(u3Db.collection("conversations").doc(convId).collection("call_schedules").doc("cs_1").update({
    status: "CONFIRMED", updatedAt: nowMinus(100),
  }));

  // Intruder cannot read or tamper
  await assertFails(intDb.collection("conversations").doc(convId).collection("call_schedules").doc("cs_1").get());
  await assertFails(intDb.collection("conversations").doc(convId).collection("call_schedules").doc("cs_1").update({
    status: "CANCELLED", updatedAt: nowMinus(50),
  }));
});

test("24. Phase 1 unreadCounts: sender increments recipient with existsAfter, cannot touch own unread, recipient resets ONLY own to 0", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const convId = `dm_${USER2_UID}_${USER3_UID}`;
  const convRef = u2Db.collection("conversations").doc(convId);

  await assertSucceeds(convRef.set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageId: null,
    unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 0 },
    lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    createdAt: ts, updatedAt: ts,
  }));

  // Sender updating lastMessageId without creating message fails (existsAfter guard)
  await assertFails(convRef.update({
    lastMessageId: "msg_missing",
    lastMessageText: "hi",
    lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID,
    unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 1 },
    lastMessageAt: nowMinus(1000),
    updatedAt: nowMinus(1000),
  }));

  // Atomic batch: create message + increment ONLY recipient unread
  const batch = u2Db.batch();
  batch.set(convRef.collection("messages").doc("msg_u1"), {
    conversationId: convId, senderUid: USER2_UID, senderName: "Alice",
    memberUids: [USER2_UID, USER3_UID], text: "hi", type: "TEXT", status: "SENT",
    forwarded: false, edited: false, pinned: false, deletedForAll: false,
    deletedForUids: [], deliveredToUids: [], readByUids: [],
    starredBy: {}, createdAt: nowMinus(900), updatedAt: nowMinus(900),
  });
  batch.update(convRef, {
    lastMessageId: "msg_u1",
    lastMessageText: "hi",
    lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID,
    unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 1 },
    lastMessageAt: nowMinus(900),
    updatedAt: nowMinus(900),
  });
  await assertSucceeds(batch.commit());

  // Bob CANNOT reset Alice's unread count or set own unread to non-zero
  await assertFails(u3Db.collection("conversations").doc(convId).update({
    unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 5 },
    updatedAt: nowMinus(500),
  }));
  await assertFails(u2Db.collection("conversations").doc(convId).update({
    unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 0 },
    updatedAt: nowMinus(500),
  }));

  // Bob CAN reset ONLY his own unread counter to 0
  await assertSucceeds(u3Db.collection("conversations").doc(convId).update({
    [`unreadCounts.${USER3_UID}`]: 0,
    updatedAt: nowMinus(400),
  }));
});

test("25. Phase 1 friend_requests: sender cancels pending, recipient cannot accept cancelled", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const reqId = `${USER2_UID}_${USER3_UID}`;

  await assertSucceeds(u2Db.collection("friend_requests").doc(reqId).set({
    fromUid: USER2_UID, toUid: USER3_UID,
    fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "bob", toDisplayName: "Bob",
    status: "PENDING", memberUids: [USER2_UID, USER3_UID],
    createdAt: ts, updatedAt: ts,
  }));

  // Recipient cannot cancel sender's request
  await assertFails(u3Db.collection("friend_requests").doc(reqId).update({
    status: "CANCELLED", updatedAt: nowMinus(1000),
  }));

  // Sender cancels pending request
  await assertSucceeds(u2Db.collection("friend_requests").doc(reqId).update({
    status: "CANCELLED", updatedAt: nowMinus(900),
  }));

  // Recipient can no longer accept cancelled request
  await assertFails(u3Db.collection("friend_requests").doc(reqId).update({
    status: "ACCEPTED", updatedAt: nowMinus(800),
  }));
});

test("26. Phase 1 username change: allowed atomically when registrationOpen=false & contact username propagation verified", async () => {
  await seedOwnerAndUsers(true);
  const magdyDb = magdyCtx().firestore();
  await magdyDb.collection("system").doc("owner_lock").update({
    registrationOpen: false,
    updatedAt: nowMinus(2000),
  });
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();

  // Seed Bob's contact entry for Alice
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).set({
      ownerUid: USER3_UID, friendUid: USER2_UID,
      friendUsername: "alice", friendDisplayName: "Alice",
      relation: "FRIEND", createdAt: ts, updatedAt: ts,
    });
  });

  // Atomic username rename batch while registrationOpen == false
  const renameBatch = u2Db.batch();
  renameBatch.set(u2Db.collection("usernames").doc("alice_new"), {
    uid: USER2_UID, username: "alice_new", displayName: "Alice", bio: "",
    createdAt: ts, updatedAt: ts,
  });
  renameBatch.update(u2Db.collection("users").doc(USER2_UID), {
    username: "alice_new", updatedAt: ts,
  });
  renameBatch.delete(u2Db.collection("usernames").doc("alice"));
  await assertSucceeds(renameBatch.commit());

  // Alice can propagate her verified new username into Bob's contact doc (relation unchanged)
  await assertSucceeds(u2Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).update({
    friendUsername: "alice_new", friendDisplayName: "Alice", updatedAt: nowMinus(500),
  }));

  // Alice CANNOT spoof someone else's username or alter relation in Bob's contacts
  await assertFails(u2Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).update({
    friendUsername: "bob", friendDisplayName: "Alice", updatedAt: nowMinus(400),
  }));
  await assertFails(u2Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).update({
    friendUsername: "alice_new", relation: "BLOCKED", updatedAt: nowMinus(300),
  }));

  // Bob cannot hijack Alice's username
  await assertFails(u3Db.collection("usernames").doc("bob_spoof").set({
    uid: USER3_UID, username: "bob_spoof", displayName: "Bob", bio: "",
    createdAt: ts, updatedAt: ts,
  }));
});

test("27. Phase 1 starredBy: strictly per-user isolated", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const convId = `dm_${USER2_UID}_${USER3_UID}`;

  await assertSucceeds(u2Db.collection("conversations").doc(convId).set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(u2Db.collection("conversations").doc(convId).collection("messages").doc("msg_s1").set({
    conversationId: convId, senderUid: USER2_UID, senderName: "Alice",
    memberUids: [USER2_UID, USER3_UID], text: "star me", type: "TEXT", status: "SENT",
    forwarded: false, edited: false, pinned: false, deletedForAll: false,
    deletedForUids: [], deliveredToUids: [], readByUids: [],
    starredBy: {}, createdAt: ts, updatedAt: ts,
  }));

  // Alice stars for herself
  await assertSucceeds(u2Db.collection("conversations").doc(convId).collection("messages").doc("msg_s1").update({
    starredBy: { [USER2_UID]: true }, updatedAt: nowMinus(500),
  }));

  // Bob CANNOT remove or modify Alice's star
  await assertFails(u3Db.collection("conversations").doc(convId).collection("messages").doc("msg_s1").update({
    starredBy: { [USER3_UID]: true }, updatedAt: nowMinus(400),
  }));

  // Bob CAN star for himself while keeping Alice's star intact
  await assertSucceeds(u3Db.collection("conversations").doc(convId).collection("messages").doc("msg_s1").update({
    starredBy: { [USER2_UID]: true, [USER3_UID]: true }, updatedAt: nowMinus(300),
  }));
});

test("28. Friendship deletion: both parties can atomically unfriend mutually; third party & BLOCKED deletion denied; half-delete denied", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "int@example.com").firestore();

  // Seed mutual friendship + accepted request
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("friend_requests").doc(`${USER2_UID}_${USER3_UID}`).set({
      fromUid: USER2_UID, toUid: USER3_UID,
      fromUsername: "alice", fromDisplayName: "Alice",
      toUsername: "bob", toDisplayName: "Bob",
      status: "ACCEPTED", memberUids: [USER2_UID, USER3_UID],
      createdAt: ts, updatedAt: ts,
    });
    await db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID).set({
      ownerUid: USER2_UID, friendUid: USER3_UID,
      friendUsername: "bob", friendDisplayName: "Bob",
      relation: "FRIEND", createdAt: ts, updatedAt: ts,
    });
    await db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).set({
      ownerUid: USER3_UID, friendUid: USER2_UID,
      friendUsername: "alice", friendDisplayName: "Alice",
      relation: "FRIEND", createdAt: ts, updatedAt: ts,
    });
  });

  // (3) Third party CANNOT delete Alice's or Bob's friendship doc
  await assertFails(intDb.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID).delete());
  await assertFails(intDb.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).delete());

  // Cannot delete ONLY the other party's contact doc (half-delete leaves inconsistent state)
  await assertFails(u2Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).delete());

  // Cannot delete ACCEPTED request while still friends
  await assertFails(u2Db.collection("friend_requests").doc(`${USER2_UID}_${USER3_UID}`).delete());

  // (1) User 1 (Alice) atomically deletes BOTH friendship docs + ACCEPTED request
  const aliceBatch = u2Db.batch();
  aliceBatch.delete(u2Db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID));
  aliceBatch.delete(u2Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID));
  aliceBatch.delete(u2Db.collection("friend_requests").doc(`${USER2_UID}_${USER3_UID}`));
  await assertSucceeds(aliceBatch.commit());

  // Re-seed mutual friendship, then (2) User 2 (Bob) atomically unfriends BOTH sides
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("friend_requests").doc(`${USER2_UID}_${USER3_UID}`).set({
      fromUid: USER2_UID, toUid: USER3_UID,
      fromUsername: "alice", fromDisplayName: "Alice",
      toUsername: "bob", toDisplayName: "Bob",
      status: "ACCEPTED", memberUids: [USER2_UID, USER3_UID],
      createdAt: ts, updatedAt: ts,
    });
    await db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID).set({
      ownerUid: USER2_UID, friendUid: USER3_UID,
      friendUsername: "bob", friendDisplayName: "Bob",
      relation: "FRIEND", createdAt: ts, updatedAt: ts,
    });
    await db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).set({
      ownerUid: USER3_UID, friendUid: USER2_UID,
      friendUsername: "alice", friendDisplayName: "Alice",
      relation: "FRIEND", createdAt: ts, updatedAt: ts,
    });
  });

  const bobBatch = u3Db.batch();
  bobBatch.delete(u3Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID));
  bobBatch.delete(u3Db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID));
  bobBatch.delete(u3Db.collection("friend_requests").doc(`${USER2_UID}_${USER3_UID}`));
  await assertSucceeds(bobBatch.commit());

  // Peer CANNOT delete a BLOCKED entry owned by the other user
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID).set({
      ownerUid: USER2_UID, friendUid: USER3_UID,
      friendUsername: "bob", friendDisplayName: "Bob",
      relation: "FRIEND", createdAt: ts, updatedAt: ts,
    });
    await db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).set({
      ownerUid: USER3_UID, friendUid: USER2_UID,
      friendUsername: "alice", friendDisplayName: "Alice",
      relation: "BLOCKED", createdAt: ts, updatedAt: ts,
    });
  });
  const blockedAttempt = u2Db.batch();
  blockedAttempt.delete(u2Db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID));
  blockedAttempt.delete(u2Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID));
  await assertFails(blockedAttempt.commit());
});

test("29. Friend requests lifecycle: cancel, accept, reject, self-accept denial, third-party denial, duplicate/reverse/self denial, anti-reuse", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "int@example.com").firestore();
  const reqId = `${USER2_UID}_${USER3_UID}`;

  // (10) Self friend request denied
  await assertFails(u2Db.collection("friend_requests").doc(`${USER2_UID}_${USER2_UID}`).set({
    fromUid: USER2_UID, toUid: USER2_UID,
    fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "alice", toDisplayName: "Alice",
    status: "PENDING", memberUids: [USER2_UID, USER2_UID],
    createdAt: ts, updatedAt: ts,
  }));

  // Valid create by Alice -> Bob
  await assertSucceeds(u2Db.collection("friend_requests").doc(reqId).set({
    fromUid: USER2_UID, toUid: USER3_UID,
    fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "bob", toDisplayName: "Bob",
    status: "PENDING", memberUids: [USER2_UID, USER3_UID],
    createdAt: ts, updatedAt: ts,
  }));

  // (9) Duplicate reverse request Bob -> Alice denied while Alice -> Bob is PENDING
  await assertFails(u3Db.collection("friend_requests").doc(`${USER3_UID}_${USER2_UID}`).set({
    fromUid: USER3_UID, toUid: USER2_UID,
    fromUsername: "bob", fromDisplayName: "Bob",
    toUsername: "alice", toDisplayName: "Alice",
    status: "PENDING", memberUids: [USER3_UID, USER2_UID],
    createdAt: ts, updatedAt: ts,
  }));

  // (7) Sender cannot accept own request
  await assertFails(u2Db.collection("friend_requests").doc(reqId).update({
    status: "ACCEPTED", updatedAt: nowMinus(1000),
  }));

  // (8) Third party cannot modify or delete request
  await assertFails(intDb.collection("friend_requests").doc(reqId).update({
    status: "ACCEPTED", updatedAt: nowMinus(1000),
  }));
  await assertFails(intDb.collection("friend_requests").doc(reqId).delete());

  // Recipient cannot alter sender identity/username while accepting
  await assertFails(u3Db.collection("friend_requests").doc(reqId).update({
    status: "ACCEPTED", fromUsername: "spoofed", updatedAt: nowMinus(1000),
  }));

  // Recipient cannot silently delete a PENDING request (must REJECT)
  await assertFails(u3Db.collection("friend_requests").doc(reqId).delete());

  // (4) Sender cancels PENDING request
  await assertSucceeds(u2Db.collection("friend_requests").doc(reqId).update({
    status: "CANCELLED", updatedAt: nowMinus(900),
  }));

  // Safe intentional resend CANCELLED -> PENDING with verified usernames works
  await assertSucceeds(u2Db.collection("friend_requests").doc(reqId).update({
    status: "PENDING",
    fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "bob", toDisplayName: "Bob",
    updatedAt: nowMinus(850),
  }));

  // (6) Recipient rejects PENDING request
  await assertSucceeds(u3Db.collection("friend_requests").doc(reqId).update({
    status: "REJECTED", updatedAt: nowMinus(800),
  }));

  // Cannot accept a REJECTED request
  await assertFails(u3Db.collection("friend_requests").doc(reqId).update({
    status: "ACCEPTED", updatedAt: nowMinus(750),
  }));

  // Safe intentional resend REJECTED -> PENDING works
  await assertSucceeds(u2Db.collection("friend_requests").doc(reqId).update({
    status: "PENDING",
    fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "bob", toDisplayName: "Bob",
    updatedAt: nowMinus(700),
  }));

  // (5) Recipient atomically accepts PENDING request and creates both contact entries
  const acceptBatch = u3Db.batch();
  acceptBatch.update(u3Db.collection("friend_requests").doc(reqId), {
    status: "ACCEPTED", updatedAt: nowMinus(600),
  });
  acceptBatch.set(u3Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID), {
    ownerUid: USER3_UID, friendUid: USER2_UID,
    friendUsername: "alice", friendDisplayName: "Alice",
    relation: "FRIEND", createdAt: nowMinus(600), updatedAt: nowMinus(600),
  });
  acceptBatch.set(u3Db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID), {
    ownerUid: USER2_UID, friendUid: USER3_UID,
    friendUsername: "bob", friendDisplayName: "Bob",
    relation: "FRIEND", createdAt: nowMinus(600), updatedAt: nowMinus(600),
  });
  await assertSucceeds(acceptBatch.commit());

  // (11) Sender CANNOT reuse ACCEPTED request (ACCEPTED -> PENDING denied)
  await assertFails(u2Db.collection("friend_requests").doc(reqId).update({
    status: "PENDING",
    fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "bob", toDisplayName: "Bob",
    updatedAt: nowMinus(500),
  }));

  // (11) Anti-replay: even if Alice removes her contact doc later, Bob CANNOT reuse old ACCEPTED request to re-add himself!
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID).delete();
  });
  await assertFails(u3Db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID).set({
    ownerUid: USER2_UID, friendUid: USER3_UID,
    friendUsername: "bob", friendDisplayName: "Bob",
    relation: "FRIEND", createdAt: nowMinus(400), updatedAt: nowMinus(400),
  }));
});

test("30. Legacy conversations: valid older doc updates cleanly; invalid types/fields rejected; non-member & membership tamper denied", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "int@example.com").firestore();
  const legacyId = `dm_${USER2_UID}_${USER3_UID}`;

  // Seed legacy DM missing newer optional fields (description, inviteCode, archivedBy, mutedBy, pinnedBy, lastMessageId, unreadCounts, disappearingTtlSec)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("conversations").doc(legacyId).set({
      type: "DIRECT",
      memberUids: [USER2_UID, USER3_UID],
      adminUids: [USER2_UID, USER3_UID],
      ownerUid: USER2_UID,
      title: "",
      participantNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob" },
      participantUsernames: { [USER2_UID]: "alice", [USER3_UID]: "bob" },
      lastMessageText: "old message",
      lastMessageType: "TEXT",
      lastMessageSenderUid: USER2_UID,
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // (12) Updating legacy valid conversation works cleanly (pinning self, typing, sending new message with unreadCounts)
  await assertSucceeds(u3Db.collection("conversations").doc(legacyId).update({
    pinnedBy: [USER3_UID], updatedAt: nowMinus(1000),
  }));
  await assertSucceeds(u3Db.collection("conversations").doc(legacyId).update({
    typingUid: USER3_UID, typingUpdatedAt: nowMinus(950), updatedAt: nowMinus(950),
  }));

  // Cannot toggle pin/archive/mute on behalf of the other member
  await assertFails(u3Db.collection("conversations").doc(legacyId).update({
    pinnedBy: [USER2_UID, USER3_UID], updatedAt: nowMinus(920),
  }));

  // Cannot spoof typingUid as the other member
  await assertFails(u3Db.collection("conversations").doc(legacyId).update({
    typingUid: USER2_UID, typingUpdatedAt: nowMinus(910), updatedAt: nowMinus(910),
  }));

  // (13) Invalid field value/type on legacy conversation MUST fail
  await assertFails(u2Db.collection("conversations").doc(legacyId).update({
    disappearingTtlSec: 99999999, updatedAt: nowMinus(900),
  }));

  // (14) Non-member (intruder) CANNOT update conversation
  await assertFails(intDb.collection("conversations").doc(legacyId).update({
    typingUid: INTRUDER_UID, typingUpdatedAt: nowMinus(850), updatedAt: nowMinus(850),
  }));
  await assertFails(intDb.collection("conversations").doc(legacyId).update({
    memberUids: [USER2_UID, USER3_UID, INTRUDER_UID], updatedAt: nowMinus(850),
  }));

  // (15) Member CANNOT add a third user or alter membership of a DIRECT conversation
  await assertFails(u2Db.collection("conversations").doc(legacyId).update({
    memberUids: [USER2_UID, USER3_UID, INTRUDER_UID], updatedAt: nowMinus(800),
  }));
});

test("31. Group leave safety, unreadCounts exact increment & lastMessageId anti-tampering", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "int@example.com").firestore();

  // Group with Alice (owner+admin), Bob (member), Intruder (member)
  const grpId = "grp_sec_test";
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).set({
    type: "GROUP", memberUids: [USER2_UID, USER3_UID, INTRUDER_UID], adminUids: [USER2_UID],
    ownerUid: USER2_UID, title: "Safe", description: "", inviteCode: "ABC123",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "SYSTEM",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 0, [INTRUDER_UID]: 0 },
    archivedBy: [], mutedBy: [], pinnedBy: [], createdAt: ts, updatedAt: ts,
  }));

  // (15) Non-admin leaving CANNOT kick another member or promote self/others to admin
  await assertFails(u3Db.collection("conversations").doc(grpId).update({
    memberUids: [USER2_UID], adminUids: [USER2_UID], updatedAt: nowMinus(1000),
  }));
  await assertFails(u3Db.collection("conversations").doc(grpId).update({
    memberUids: [USER2_UID, INTRUDER_UID], adminUids: [USER2_UID, INTRUDER_UID], updatedAt: nowMinus(1000),
  }));
  // Valid leave (removes ONLY self) succeeds
  await assertSucceeds(u3Db.collection("conversations").doc(grpId).update({
    memberUids: [USER2_UID, INTRUDER_UID], adminUids: [USER2_UID], updatedAt: nowMinus(900),
  }));

  // DM unreadCounts exact +1 & lastMessageId anti-tampering
  const dmId = `dm_${USER2_UID}_${USER3_UID}`;
  const dmRef = u2Db.collection("conversations").doc(dmId);
  await assertSucceeds(dmRef.set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageId: null,
    unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 0 },
    lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    createdAt: ts, updatedAt: ts,
  }));

  // (16) Sender CANNOT jump recipient unread from 0 -> 5 on a new message
  const badBump = u2Db.batch();
  badBump.set(dmRef.collection("messages").doc("msg_bad_bump"), {
    conversationId: dmId, senderUid: USER2_UID, senderName: "Alice",
    memberUids: [USER2_UID, USER3_UID], text: "hi", type: "TEXT", status: "SENT",
    forwarded: false, edited: false, pinned: false, deletedForAll: false,
    deletedForUids: [], deliveredToUids: [], readByUids: [], starredBy: {},
    createdAt: nowMinus(800), updatedAt: nowMinus(800),
  });
  badBump.update(dmRef, {
    lastMessageId: "msg_bad_bump", lastMessageText: "hi", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 5 },
    lastMessageAt: nowMinus(800), updatedAt: nowMinus(800),
  });
  await assertFails(badBump.commit());

  // (17) Sender CANNOT forge lastMessageId pointing to nonexistent message
  await assertFails(dmRef.update({
    lastMessageId: "msg_fake_999", lastMessageText: "fake", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageAt: nowMinus(700), updatedAt: nowMinus(700),
  }));

  // Valid new message increments Bob's unread strictly from 0 -> 1
  const goodBatch = u2Db.batch();
  goodBatch.set(dmRef.collection("messages").doc("msg_ok_1"), {
    conversationId: dmId, senderUid: USER2_UID, senderName: "Alice",
    memberUids: [USER2_UID, USER3_UID], text: "hello", type: "TEXT", status: "SENT",
    forwarded: false, edited: false, pinned: false, deletedForAll: false,
    deletedForUids: [], deliveredToUids: [], readByUids: [], starredBy: {},
    createdAt: nowMinus(600), updatedAt: nowMinus(600),
  });
  goodBatch.update(dmRef, {
    lastMessageId: "msg_ok_1", lastMessageText: "hello", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 1 },
    lastMessageAt: nowMinus(600), updatedAt: nowMinus(600),
  });
  await assertSucceeds(goodBatch.commit());

  // (16) Sender CANNOT zero out recipient's unread via fake update using existing lastMessageId
  await assertFails(dmRef.update({
    lastMessageId: "msg_ok_1", lastMessageText: "hello", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, unreadCounts: { [USER2_UID]: 0, [USER3_UID]: 0 },
    lastMessageAt: nowMinus(500), updatedAt: nowMinus(500),
  }));
});

test("32. Concurrent accept vs cancel race produces consistent final state (no orphaned contacts or invalid status)", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const reqId = `${USER2_UID}_${USER3_UID}`;

  await assertSucceeds(u2Db.collection("friend_requests").doc(reqId).set({
    fromUid: USER2_UID, toUid: USER3_UID,
    fromUsername: "alice", fromDisplayName: "Alice",
    toUsername: "bob", toDisplayName: "Bob",
    status: "PENDING", memberUids: [USER2_UID, USER3_UID],
    createdAt: ts, updatedAt: ts,
  }));

  const cancelAttempt = u2Db.runTransaction(async (tx) => {
    const ref = u2Db.collection("friend_requests").doc(reqId);
    const snap = await tx.get(ref);
    if (snap.data().status !== "PENDING") throw new Error("NOT_PENDING");
    tx.update(ref, { status: "CANCELLED", updatedAt: nowMinus(500) });
  });

  const acceptAttempt = u3Db.runTransaction(async (tx) => {
    const ref = u3Db.collection("friend_requests").doc(reqId);
    const snap = await tx.get(ref);
    if (snap.data().status !== "PENDING") throw new Error("NOT_PENDING");
    tx.update(ref, { status: "ACCEPTED", updatedAt: nowMinus(500) });
    tx.set(u3Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID), {
      ownerUid: USER3_UID, friendUid: USER2_UID,
      friendUsername: "alice", friendDisplayName: "Alice",
      relation: "FRIEND", createdAt: nowMinus(500), updatedAt: nowMinus(500),
    });
    tx.set(u3Db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID), {
      ownerUid: USER2_UID, friendUid: USER3_UID,
      friendUsername: "bob", friendDisplayName: "Bob",
      relation: "FRIEND", createdAt: nowMinus(500), updatedAt: nowMinus(500),
    });
  });

  const results = await Promise.allSettled([cancelAttempt, acceptAttempt]);
  const fulfilled = results.filter((r) => r.status === "fulfilled").length;
  const rejected = results.filter((r) => r.status === "rejected").length;
  if (fulfilled !== 1 || rejected !== 1) {
    throw new Error(`Expected exactly 1 winner and 1 loser, got fulfilled=${fulfilled} rejected=${rejected}`);
  }

  // Verify database state is strictly consistent with whichever transaction won
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const req = (await db.collection("friend_requests").doc(reqId).get()).data();
    const cAlice = await db.collection("users").doc(USER2_UID).collection("contacts").doc(USER3_UID).get();
    const cBob = await db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).get();
    if (req.status === "ACCEPTED") {
      if (!cAlice.exists || !cBob.exists) throw new Error("ACCEPTED request missing mutual contacts");
    } else if (req.status === "CANCELLED") {
      if (cAlice.exists || cBob.exists) throw new Error("CANCELLED request must NOT leave contacts");
    } else {
      throw new Error(`Unexpected status: ${req.status}`);
    }
  });
});

test("33. OWNER lock integrity remains intact after security updates", async () => {
  await seedOwnerAndUsers(true);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const magdyDb = magdyCtx().firestore();

  // Regular user cannot modify owner_lock or verified_registry or spy on others' DM
  await assertFails(u2Db.collection("system").doc("owner_lock").update({
    ownerUid: USER2_UID, updatedAt: nowMinus(500),
  }));
  await assertFails(u2Db.collection("system").doc("verified_registry").set({
    verifiedUids: [USER2_UID], verifiedUsernames: ["alice"], updatedAt: nowMinus(500),
  }));
  // Even OWNER cannot change ownerUid or delete owner_lock
  await assertFails(magdyDb.collection("system").doc("owner_lock").update({
    ownerUid: USER2_UID, updatedAt: nowMinus(500),
  }));
  await assertFails(magdyDb.collection("system").doc("owner_lock").delete());
});

test("34. Phase 2 displayName propagation: updates users/usernames, DM, group, friend_requests, and friend contacts; blocks spoofing", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const dmId = `dm_${USER2_UID}_${USER3_UID}`;
  const grpId = "grp_phase2_sync";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("conversations").doc(dmId).set({
      type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
      ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
      participantNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob" },
      participantUsernames: { [USER2_UID]: "alice", [USER3_UID]: "bob" },
      lastMessageText: "hi", lastMessageType: "TEXT", lastMessageSenderUid: USER2_UID,
      lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [], createdAt: ts, updatedAt: ts,
    });
    await db.collection("conversations").doc(grpId).set({
      type: "GROUP", memberUids: [USER2_UID, USER3_UID], adminUids: [USER3_UID],
      ownerUid: USER3_UID, title: "Sync Group", description: "", inviteCode: "SYNC1234",
      participantNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob" },
      participantUsernames: { [USER2_UID]: "alice", [USER3_UID]: "bob" },
      lastMessageText: "welcome", lastMessageType: "SYSTEM", lastMessageSenderUid: USER3_UID,
      lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [], createdAt: ts, updatedAt: ts,
    });
    await db.collection("friend_requests").doc(`${USER2_UID}_${USER3_UID}`).set({
      fromUid: USER2_UID, toUid: USER3_UID,
      fromUsername: "alice", fromDisplayName: "Alice",
      toUsername: "bob", toDisplayName: "Bob",
      status: "ACCEPTED", memberUids: [USER2_UID, USER3_UID], createdAt: ts, updatedAt: ts,
    });
    await db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).set({
      ownerUid: USER3_UID, friendUid: USER2_UID,
      friendUsername: "alice", friendDisplayName: "Alice",
      relation: "FRIEND", createdAt: ts, updatedAt: ts,
    });
  });

  // Alice atomically updates displayName & bio on users + usernames
  const profBatch = u2Db.batch();
  profBatch.update(u2Db.collection("users").doc(USER2_UID), {
    displayName: "Alice Updated", bio: "New Bio", updatedAt: nowMinus(1000),
  });
  profBatch.update(u2Db.collection("usernames").doc("alice"), {
    displayName: "Alice Updated", bio: "New Bio", updatedAt: nowMinus(1000),
  });
  await assertSucceeds(profBatch.commit());

  // Alice propagates her new displayName to DM, GROUP (as non-admin member!), friend_request, and Bob's contact doc
  await assertSucceeds(u2Db.collection("conversations").doc(dmId).update({
    [`participantNames.${USER2_UID}`]: "Alice Updated",
    [`participantUsernames.${USER2_UID}`]: "alice",
    updatedAt: nowMinus(900),
  }));
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).update({
    [`participantNames.${USER2_UID}`]: "Alice Updated",
    [`participantUsernames.${USER2_UID}`]: "alice",
    updatedAt: nowMinus(900),
  }));
  await assertSucceeds(u2Db.collection("friend_requests").doc(`${USER2_UID}_${USER3_UID}`).update({
    fromUsername: "alice", fromDisplayName: "Alice Updated", updatedAt: nowMinus(900),
  }));
  await assertSucceeds(u2Db.collection("users").doc(USER3_UID).collection("contacts").doc(USER2_UID).update({
    friendUsername: "alice", friendDisplayName: "Alice Updated", updatedAt: nowMinus(900),
  }));

  // Bob CANNOT spoof Alice's displayName in DM
  await assertFails(u3Db.collection("conversations").doc(dmId).update({
    [`participantNames.${USER2_UID}`]: "Spoofed Alice",
    updatedAt: nowMinus(800),
  }));
});

test("35. Phase 2 group atomic security: owner kick denied, self-promotion denied, join approval atomic, non-member denied", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "int@example.com").firestore();
  const grpId = "grp_phase2_sec";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("conversations").doc(grpId).set({
      type: "GROUP", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID],
      ownerUid: USER2_UID, title: "Core Team", description: "", inviteCode: "CORE123",
      participantNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob" },
      participantUsernames: { [USER2_UID]: "alice", [USER3_UID]: "bob" },
      lastMessageText: "", lastMessageType: "SYSTEM", lastMessageSenderUid: USER2_UID,
      lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [], createdAt: ts, updatedAt: ts,
    });
    await db.collection("conversations").doc(grpId).collection("join_requests").doc(INTRUDER_UID).set({
      conversationId: grpId, requesterUid: INTRUDER_UID,
      requesterName: "Carol", requesterUsername: "carol",
      adminUids: [USER2_UID], status: "PENDING", createdAt: ts,
    });
  });

  // Non-admin Bob cannot promote himself to admin
  await assertFails(u3Db.collection("conversations").doc(grpId).update({
    adminUids: [USER2_UID, USER3_UID], updatedAt: nowMinus(900),
  }));
  // Non-member cannot read group or send message
  await assertFails(intDb.collection("conversations").doc(grpId).get());
  await assertFails(intDb.collection("conversations").doc(grpId).collection("messages").doc("msg_int").set({
    conversationId: grpId, senderUid: INTRUDER_UID, senderName: "Carol",
    memberUids: [USER2_UID, USER3_UID, INTRUDER_UID], text: "hi", type: "TEXT", status: "SENT",
    forwarded: false, edited: false, pinned: false, deletedForAll: false,
    deletedForUids: [], deliveredToUids: [], readByUids: [], createdAt: nowMinus(800), updatedAt: nowMinus(800),
  }));

  // Admin promotes Bob -> then Bob tries to kick owner Alice (must FAIL)
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).update({
    adminUids: [USER2_UID, USER3_UID], updatedAt: nowMinus(700),
  }));
  await assertFails(u3Db.collection("conversations").doc(grpId).update({
    memberUids: [USER3_UID], adminUids: [USER3_UID], updatedAt: nowMinus(600),
  }));

  // Admin atomically approves join request
  const approveBatch = u2Db.batch();
  approveBatch.update(u2Db.collection("conversations").doc(grpId), {
    memberUids: [USER2_UID, USER3_UID, INTRUDER_UID],
    [`participantNames.${INTRUDER_UID}`]: "Carol",
    [`participantUsernames.${INTRUDER_UID}`]: "carol",
    updatedAt: nowMinus(500),
  });
  approveBatch.update(u2Db.collection("conversations").doc(grpId).collection("join_requests").doc(INTRUDER_UID), {
    status: "APPROVED",
  });
  await assertSucceeds(approveBatch.commit());
});

test("36. Phase 2 message hardening: anti-spoof, no recipient edit/delete, concurrent group read receipts merge cleanly", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(2000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "int@example.com").firestore();
  const grpId = "grp_phase2_msg";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("conversations").doc(grpId).set({
      type: "GROUP", memberUids: [USER2_UID, USER3_UID, INTRUDER_UID], adminUids: [USER2_UID],
      ownerUid: USER2_UID, title: "Msg Hardening", description: "", inviteCode: "MSG123",
      participantNames: { [USER2_UID]: "Alice", [USER3_UID]: "Bob", [INTRUDER_UID]: "Carol" },
      participantUsernames: { [USER2_UID]: "alice", [USER3_UID]: "bob", [INTRUDER_UID]: "carol" },
      lastMessageText: "", lastMessageType: "SYSTEM", lastMessageSenderUid: USER2_UID,
      lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [], createdAt: ts, updatedAt: ts,
    });
  });

  // Sender spoofing & fake READ status on create MUST fail
  await assertFails(u3Db.collection("conversations").doc(grpId).collection("messages").doc("msg_spoof").set({
    conversationId: grpId, senderUid: USER2_UID, senderName: "Alice",
    memberUids: [USER2_UID, USER3_UID, INTRUDER_UID], text: "spoofed", type: "TEXT", status: "SENT",
    forwarded: false, edited: false, pinned: false, deletedForAll: false,
    deletedForUids: [], deliveredToUids: [], readByUids: [], createdAt: ts, updatedAt: ts,
  }));
  await assertFails(u2Db.collection("conversations").doc(grpId).collection("messages").doc("msg_fakeread").set({
    conversationId: grpId, senderUid: USER2_UID, senderName: "Alice",
    memberUids: [USER2_UID, USER3_UID, INTRUDER_UID], text: "fake", type: "TEXT", status: "READ",
    forwarded: false, edited: false, pinned: false, deletedForAll: false,
    deletedForUids: [], deliveredToUids: [], readByUids: [], createdAt: ts, updatedAt: ts,
  }));

  // Valid message from Alice
  const msgPath = `conversations/${grpId}/messages/msg_real`;
  await assertSucceeds(u2Db.doc(msgPath).set({
    conversationId: grpId, senderUid: USER2_UID, senderName: "Alice",
    memberUids: [USER2_UID, USER3_UID, INTRUDER_UID], text: "original", type: "TEXT", status: "SENT",
    forwarded: false, edited: false, pinned: false, deletedForAll: false,
    deletedForUids: [], deliveredToUids: [], readByUids: [], createdAt: ts, updatedAt: ts,
  }));

  // Recipient Bob cannot edit or delete-for-all or delete doc
  await assertFails(u3Db.doc(msgPath).update({ text: "hacked", edited: true, updatedAt: nowMinus(900) }));
  await assertFails(u3Db.doc(msgPath).update({ deletedForAll: true, text: "", updatedAt: nowMinus(900) }));
  await assertFails(u3Db.doc(msgPath).delete());

  // Concurrent arrayUnion read receipts from Bob & Carol preserve both UIDs
  await assertSucceeds(Promise.all([
    u3Db.doc(msgPath).update({
      deliveredToUids: arrayUnion(USER3_UID),
      readByUids: arrayUnion(USER3_UID),
      status: "READ",
      updatedAt: nowMinus(800),
    }),
    intDb.doc(msgPath).update({
      deliveredToUids: arrayUnion(INTRUDER_UID),
      readByUids: arrayUnion(INTRUDER_UID),
      status: "READ",
      updatedAt: nowMinus(800),
    }),
  ]));

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const snap = await ctx.firestore().doc(msgPath).get();
    const readBy = snap.data().readByUids || [];
    if (!readBy.includes(USER3_UID) || !readBy.includes(INTRUDER_UID)) {
      throw new Error(`Expected both readers in readByUids, got: ${JSON.stringify(readBy)}`);
    }
  });
});

test("37. Phase 2 profile integrity: user cannot self-escalate role, alter accountStatus, or recreate existing profile", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();

  await assertFails(u2Db.collection("users").doc(USER2_UID).update({ role: "OWNER", updatedAt: ts }));
  await assertFails(u2Db.collection("users").doc(USER2_UID).update({ accountStatus: "BANNED", updatedAt: ts }));
  await assertFails(u2Db.collection("users").doc(USER2_UID).set({
    uid: USER2_UID, username: "alice", displayName: "Overwrite", bio: "",
    role: "USER", accountStatus: "ACTIVE",
    privacyLastSeen: "FRIENDS", privacyPhoto: "EVERYONE", privacyStories: "FRIENDS",
    online: true, appVersionCode: 1, lastSeenAt: ts, createdAt: ts, updatedAt: ts,
  }));
});

test("38. Phase 3 stories: initial viewerUids must be empty, archived false, hidden users blocked from read & view", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const expMs = Date.now() + 24 * 60 * 60 * 1000;
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "evil@example.com").firestore();

  // Cannot create story with pre-seeded viewerUids or archived=true
  await assertFails(u2Db.collection("stories").doc("st_bad_viewers").set({
    authorUid: USER2_UID, authorUsername: "alice", authorDisplayName: "Alice",
    caption: "Spoof", mediaType: "TEXT", bgColorHex: "#0B2E26",
    allowedUids: [USER2_UID, USER3_UID], hiddenFromUids: [], viewerUids: [USER3_UID],
    archived: false, createdAt: ts, expiresAtMs: expMs,
  }));
  await assertFails(u2Db.collection("stories").doc("st_bad_arch").set({
    authorUid: USER2_UID, authorUsername: "alice", authorDisplayName: "Alice",
    caption: "Archived", mediaType: "TEXT", bgColorHex: "#0B2E26",
    allowedUids: [USER2_UID], hiddenFromUids: [], viewerUids: [],
    archived: true, createdAt: ts, expiresAtMs: expMs,
  }));

  // Valid story allowing Bob, hiding Intruder (even if Intruder somehow appears in allowedUids)
  await assertSucceeds(u2Db.collection("stories").doc("st_p3").set({
    authorUid: USER2_UID, authorUsername: "alice", authorDisplayName: "Alice",
    caption: "Phase 3 Story", mediaType: "TEXT", bgColorHex: "#0B2E26",
    allowedUids: [USER2_UID, USER3_UID, INTRUDER_UID], hiddenFromUids: [INTRUDER_UID], viewerUids: [],
    archived: false, createdAt: ts, expiresAtMs: expMs,
  }));

  // Hidden user CANNOT read or mark viewed
  await assertFails(intDb.collection("stories").doc("st_p3").get());
  await assertFails(intDb.collection("stories").doc("st_p3").update({ viewerUids: [INTRUDER_UID] }));

  // Allowed user Bob CAN read and append ONLY his own UID to viewerUids
  await assertSucceeds(u3Db.collection("stories").doc("st_p3").get());
  await assertSucceeds(u3Db.collection("stories").doc("st_p3").update({ viewerUids: [USER3_UID] }));

  // Viewer CANNOT erase previous viewer or inject fake UIDs
  await assertFails(u3Db.collection("stories").doc("st_p3").update({ viewerUids: [] }));
  await assertFails(u3Db.collection("stories").doc("st_p3").update({ viewerUids: [USER3_UID, "fake_uid"] }));

  // Unsupported mediaType VIDEO blocked on stories until Storage is provisioned
  await assertFails(u2Db.collection("stories").doc("st_video").set({
    authorUid: USER2_UID, authorUsername: "alice", authorDisplayName: "Alice",
    caption: "Video story", mediaType: "VIDEO", bgColorHex: "#0B2E26",
    allowedUids: [USER2_UID], hiddenFromUids: [], viewerUids: [],
    archived: false, createdAt: ts, expiresAtMs: expMs,
  }));

  // Only author can delete story
  await assertFails(u3Db.collection("stories").doc("st_p3").delete());
  await assertSucceeds(u2Db.collection("stories").doc("st_p3").delete());
});

test("39. Phase 3 media messages: oversized mediaInlineData (>500k) and invalid voiceDurationSec rejected", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const convId = `dm_${USER2_UID}_${USER3_UID}`;

  await assertSucceeds(u2Db.collection("conversations").doc(convId).set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    createdAt: ts, updatedAt: ts,
  }));

  // Valid compact inline image succeeds
  await assertSucceeds(u2Db.collection("conversations").doc(convId).collection("messages").doc("img_ok").set({
    conversationId: convId, senderUid: USER2_UID, senderName: "Alice", memberUids: [USER2_UID, USER3_UID],
    text: "Nice photo", type: "IMAGE", status: "SENT", forwarded: false, edited: false, pinned: false,
    deletedForAll: false, deletedForUids: [], deliveredToUids: [], readByUids: [],
    mediaInlineData: "A".repeat(1024), attachmentName: "photo.jpg", attachmentMime: "image/jpeg",
    attachmentSizeBytes: 1024, createdAt: ts, updatedAt: ts,
  }));

  // Oversized inline payload (>500,000 chars) rejected
  await assertFails(u2Db.collection("conversations").doc(convId).collection("messages").doc("img_big").set({
    conversationId: convId, senderUid: USER2_UID, senderName: "Alice", memberUids: [USER2_UID, USER3_UID],
    text: "", type: "IMAGE", status: "SENT", forwarded: false, edited: false, pinned: false,
    deletedForAll: false, deletedForUids: [], deliveredToUids: [], readByUids: [],
    mediaInlineData: "A".repeat(500001), createdAt: ts, updatedAt: ts,
  }));

  // Excessive voice duration (>600s) rejected
  await assertFails(u2Db.collection("conversations").doc(convId).collection("messages").doc("voice_bad").set({
    conversationId: convId, senderUid: USER2_UID, senderName: "Alice", memberUids: [USER2_UID, USER3_UID],
    text: "", type: "VOICE", status: "SENT", forwarded: false, edited: false, pinned: false,
    deletedForAll: false, deletedForUids: [], deliveredToUids: [], readByUids: [],
    mediaInlineData: "QQ==", voiceDurationSec: 999, createdAt: ts, updatedAt: ts,
  }));
});

test("40. Phase 4 MOTD: direct chat members and group admins can update, non-admins and spoofed authorUid rejected", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1500);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "int@example.com").firestore();

  // 1. Direct conversation: Alice sets MOTD, Bob updates MOTD, Intruder denied
  const dmId = `dm_${USER2_UID}_${USER3_UID}`;
  await assertSucceeds(u2Db.collection("conversations").doc(dmId).set({
    type: "DIRECT", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID, USER3_UID],
    ownerUid: USER2_UID, title: "", description: "", inviteCode: "",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "TEXT",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    motdText: "Welcome to our chat!", motdAuthorUid: USER2_UID, motdAuthorName: "Alice", motdUpdatedAt: ts,
    createdAt: ts, updatedAt: ts,
  }));

  // Bob can update MOTD in direct chat
  await assertSucceeds(u3Db.collection("conversations").doc(dmId).update({
    motdText: "Bob's note for today", motdAuthorUid: USER3_UID, motdAuthorName: "Bob",
    motdUpdatedAt: nowMinus(500), updatedAt: nowMinus(500),
  }));

  // Intruder cannot read or update MOTD in DM
  await assertFails(intDb.collection("conversations").doc(dmId).get());
  await assertFails(intDb.collection("conversations").doc(dmId).update({
    motdText: "Hacked", motdAuthorUid: INTRUDER_UID, motdUpdatedAt: nowMinus(400), updatedAt: nowMinus(400),
  }));

  // Alice cannot spoof authorUid as Bob
  await assertFails(u2Db.collection("conversations").doc(dmId).update({
    motdText: "Spoofed note", motdAuthorUid: USER3_UID, motdUpdatedAt: nowMinus(300), updatedAt: nowMinus(300),
  }));

  // Oversized MOTD (>240 chars) rejected
  await assertFails(u2Db.collection("conversations").doc(dmId).update({
    motdText: "A".repeat(241), motdAuthorUid: USER2_UID, motdUpdatedAt: nowMinus(200), updatedAt: nowMinus(200),
  }));

  // 2. Group conversation: only admin can set MOTD
  const grpId = "grp_motd_test";
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).set({
    type: "GROUP", memberUids: [USER2_UID, USER3_UID], adminUids: [USER2_UID],
    ownerUid: USER2_UID, title: "RYSAL Club", description: "", inviteCode: "CLUB123",
    participantNames: {}, participantUsernames: {}, lastMessageText: "", lastMessageType: "SYSTEM",
    lastMessageSenderUid: USER2_UID, lastMessageAt: ts, archivedBy: [], mutedBy: [], pinnedBy: [],
    createdAt: ts, updatedAt: ts,
  }));

  // Alice (admin) can set group MOTD
  await assertSucceeds(u2Db.collection("conversations").doc(grpId).update({
    motdText: "Meeting at 5 PM", motdAuthorUid: USER2_UID, motdAuthorName: "Alice Admin",
    motdUpdatedAt: nowMinus(500), updatedAt: nowMinus(500),
  }));

  // Bob (non-admin group member) CANNOT set group MOTD
  await assertFails(u3Db.collection("conversations").doc(grpId).update({
    motdText: "Bob's announcement", motdAuthorUid: USER3_UID,
    motdUpdatedAt: nowMinus(400), updatedAt: nowMinus(400),
  }));
});

test("41. Phase 4 Chat Prefs: users/{uid}/chat_prefs is strictly owner-only (peer, intruder, and OWNER blocked)", async () => {
  await seedOwnerAndUsers(true);
  const ts = nowMinus(1000);
  const u2Db = userCtx(USER2_UID, "alice@example.com").firestore();
  const u3Db = userCtx(USER3_UID, "bob@example.com").firestore();
  const intDb = userCtx(INTRUDER_UID, "int@example.com").firestore();
  const magdyDb = magdyCtx().firestore();
  const convId = "dm_alice_bob";

  // Alice can create her own chat_prefs
  await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("chat_prefs").doc(convId).set({
    wallpaperId: "sage_mist", bubbleId: "sage_classic",
    lastReadMessageId: "msg_123", lastReadAtMs: 1700000000000,
    updatedAt: ts,
  }));

  // Alice can read her own chat_prefs
  await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("chat_prefs").doc(convId).get());

  // Alice can update her own chat_prefs
  await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("chat_prefs").doc(convId).update({
    wallpaperId: "quiet_stone", bubbleId: "eucalyptus", updatedAt: nowMinus(500),
  }));

  // Bob (chat peer) CANNOT read, write, or delete Alice's chat_prefs
  await assertFails(u3Db.collection("users").doc(USER2_UID).collection("chat_prefs").doc(convId).get());
  await assertFails(u3Db.collection("users").doc(USER2_UID).collection("chat_prefs").doc(convId).set({
    wallpaperId: "warm_linen", bubbleId: "sage_classic",
    lastReadMessageId: "msg_x", lastReadAtMs: 0, updatedAt: nowMinus(400),
  }));
  await assertFails(u3Db.collection("users").doc(USER2_UID).collection("chat_prefs").doc(convId).delete());

  // Intruder CANNOT read or write
  await assertFails(intDb.collection("users").doc(USER2_UID).collection("chat_prefs").doc(convId).get());

  // App OWNER cannot spy on user's chat_prefs (strict privacy isolation)
  await assertFails(magdyDb.collection("users").doc(USER2_UID).collection("chat_prefs").doc(convId).get());

  // Alice can delete her own chat_prefs
  await assertSucceeds(u2Db.collection("users").doc(USER2_UID).collection("chat_prefs").doc(convId).delete());
});

