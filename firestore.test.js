const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied all access", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("chats").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("memories").doc("m1").set({
      userId: ALICE_UID,
      category: "profile",
      key: "Marque",
      value: "HIGH SOCIETY",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("UserProfile: owner create/update works; cross-user and role spoofing denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      persona: "executif",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Moreau",
      persona: "concis",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject cross-user read/write
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ displayName: "Hack" }));

  // Reject future timestamp & ghost field (e.g. role spoofing)
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      role: "OWNER",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Chats & Messages: Kotlin payloads, updates, queries and isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const chatRef = alice.collection("users").doc(ALICE_UID).collection("chats").doc("chat_1");
  await assertSucceeds(
    chatRef.set({
      userId: ALICE_UID,
      title: "Bienvenue HIGH SOCIETY",
      pinned: true,
      preview: "Salut",
      messageCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update: rename, pin, message count
  await assertSucceeds(chatRef.update({ title: "Stratégie Q1", updatedAt: new Date(Date.now() - 2000) }));
  await assertSucceeds(chatRef.update({ pinned: false, updatedAt: new Date(Date.now() - 1500) }));
  await assertSucceeds(
    chatRef.update({
      preview: "Nouveau message",
      messageCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId `id` key on create
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("chats").doc("chat_2").set({
      id: "chat_2",
      userId: ALICE_UID,
      title: "Bad",
      pinned: false,
      preview: "",
      messageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin repository
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("chats").orderBy("updatedAt", "desc").get()
  );

  // Cross-user list/read blocked
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("chats").get());

  // Message create with optional attachment omitted
  const msgRef = chatRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "user",
      text: "Salut Celena",
      createdAt: created,
    })
  );

  // Message create with optional attachment fields
  await assertSucceeds(
    chatRef.collection("messages").doc("msg_2").set({
      userId: ALICE_UID,
      role: "user",
      text: "Analyse ce fichier",
      attachmentName: "rapport.pdf",
      attachmentType: "application/pdf",
      attachmentSize: 2048,
      attachmentIsImage: false,
      attachmentUri: "content://doc/1",
      createdAt: created,
    })
  );

  await assertSucceeds(chatRef.collection("messages").orderBy("createdAt", "asc").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("chats").doc("chat_1").collection("messages").get());
});

test("Memories, Autopilot terminal state lock, and Library", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 8000);

  // Memory CRUD
  const memRef = alice.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1");
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      category: "project",
      key: "Lancement",
      value: "Celena Android",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    memRef.update({
      category: "project",
      key: "Lancement",
      value: "Celena Android v1",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("memories").doc("mem_bad").set({
      userId: ALICE_UID,
      category: "invalid_cat",
      key: "X",
      value: "Y",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Autopilot terminal state locking
  const stepRef = alice.collection("users").doc(ALICE_UID).collection("autopilotSteps").doc("step_1");
  await assertSucceeds(
    stepRef.set({
      userId: ALICE_UID,
      goal: "Lancer une marque",
      title: "Valider le pitch",
      detail: "Préparer un deck exécutif",
      status: "pending_approval",
      requiresApproval: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    stepRef.update({
      status: "done",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Once done, cannot mutate back
  await assertFails(
    stepRef.update({
      status: "pending_approval",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Library item immutable after create
  const libRef = alice.collection("users").doc(ALICE_UID).collection("libraryItems").doc("lib_1");
  await assertSucceeds(
    libRef.set({
      userId: ALICE_UID,
      name: "moodboard.jpg",
      mimeType: "image/jpeg",
      sizeBytes: 42000,
      imageAttachment: true,
      localUri: "content://media/1",
      chatId: "chat_1",
      createdAt: created,
    })
  );
  await assertFails(libRef.update({ name: "tampered.jpg" }));
  await assertSucceeds(libRef.delete());
});
