const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_obsidian_123";
const BOB_UID = "bob_obsidian_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read or write user profiles or journal entries", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("entries").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_1")
      .set({
        userId: ALICE_UID,
        title: "Unauthorized note",
        content: "Should be blocked",
        mood: "CALM",
        tags: [],
        bookmarked: false,
        entryDateKey: "2026-11-26",
        wordCount: 3,
        createdAt: past,
        updatedAt: past,
      })
  );
});

test("Owner UserProfile: Kotlin-mirrored create, update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Create without optional photoUrl (omitted via filterValues)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      dailyReminderEnabled: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update on mutable fields only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyReminderEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot read or modify Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner JournalEntry: Kotlin create, partial update, bookmark toggle, and list query succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Exact JournalRepository.createEntry payload (no @DocumentId `id`, optional promptText omitted)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_1")
      .set({
        userId: ALICE_UID,
        title: "Midnight Rain",
        content: "The city went quiet around midnight and my thoughts finally settled.",
        mood: "CALM",
        tags: ["night-walk", "clarity"],
        bookmarked: false,
        entryDateKey: "2026-11-26",
        wordCount: 11,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Create with optional promptText present
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_2")
      .set({
        userId: ALICE_UID,
        title: "Gratitude Anchor",
        content: "Warm tea, quiet room, and an unhurried evening.",
        mood: "GRATITUDE",
        tags: ["gratitude"],
        bookmarked: true,
        promptText: "Name three small, ordinary details from today.",
        entryDateKey: "2026-11-26",
        wordCount: 8,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Matches JournalRepository.observeEntries subcollection query
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("entries").get()
  );

  // Partial update mirroring JournalRepository.updateEntry
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_1")
      .update({
        title: "Midnight Rain & Clarity",
        content: "Updated reflection after a quiet walk.",
        mood: "REFLECTIVE",
        tags: ["clarity"],
        bookmarked: true,
        entryDateKey: "2026-11-26",
        wordCount: 6,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Bookmark toggle mirroring JournalRepository.toggleBookmark
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_1")
      .update({
        bookmarked: false,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Delete succeeds for owner
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_2")
      .delete()
  );
});

test("Security & validation bounds: reject cross-user access, ghost fields, @DocumentId id, and invalid types", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_valid")
      .set({
        userId: ALICE_UID,
        title: "Evening Note",
        content: "Keeping the archive tidy.",
        mood: "JOY",
        tags: ["focus"],
        bookmarked: false,
        entryDateKey: "2026-11-26",
        wordCount: 4,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("entries").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_valid")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_valid")
      .update({ bookmarked: true, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_valid")
      .delete()
  );

  // Reject @DocumentId `id` inside payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_with_id")
      .set({
        id: "entry_with_id",
        userId: ALICE_UID,
        title: "Invalid ID",
        content: "Contains forbidden id field",
        mood: "CALM",
        tags: [],
        bookmarked: false,
        entryDateKey: "2026-11-26",
        wordCount: 4,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject ghost field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_ghost")
      .set({
        userId: ALICE_UID,
        title: "Ghost",
        content: "Body",
        mood: "CALM",
        tags: [],
        bookmarked: false,
        isAdmin: true,
        entryDateKey: "2026-11-26",
        wordCount: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject invalid mood enum & future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_bad_mood")
      .set({
        userId: ALICE_UID,
        title: "Bad mood",
        content: "Body",
        mood: "UNKNOWN",
        tags: [],
        bookmarked: false,
        entryDateKey: "2026-11-26",
        wordCount: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_future_ts")
      .set({
        userId: ALICE_UID,
        title: "Future",
        content: "Body",
        mood: "CALM",
        tags: [],
        bookmarked: false,
        entryDateKey: "2026-11-26",
        wordCount: 1,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Reject immutable createdAt mutation on update
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_valid")
      .update({
        createdAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );
});
