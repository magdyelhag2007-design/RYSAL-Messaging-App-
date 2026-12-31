const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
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


