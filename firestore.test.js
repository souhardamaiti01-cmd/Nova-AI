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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function validConversation(uid, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Kolkata 3-Day Trip",
    lastMessagePreview: "Start with Victoria Memorial and Howrah Bridge.",
    pinned: false,
    modelMode: "SMART",
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validMessage(uid, conversationId, overrides = {}) {
  const past = new Date(Date.now() - 4000);
  return {
    userId: uid,
    conversationId,
    role: "USER",
    text: "Plan a 3-day trip to Kolkata",
    attachedImage: false,
    createdAt: past,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write conversations or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set(
      validConversation(ALICE_UID)
    )
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .get()
  );
});

test("Owner can list empty conversations, create, partially update, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const convCol = aliceDb.collection("users").doc(ALICE_UID).collection("conversations");

  // Empty collection list must succeed (no existing() check in allow list)
  await assertSucceeds(convCol.orderBy("updatedAt", "desc").get());

  // Valid create (no `id` key)
  await assertSucceeds(convCol.doc("conv_1").set(validConversation(ALICE_UID)));

  // Reject extra `@DocumentId` key
  await assertFails(
    convCol.doc("conv_bad_id").set({ ...validConversation(ALICE_UID), id: "conv_bad_id" })
  );

  // Reject ghost field
  await assertFails(
    convCol.doc("conv_ghost").set({ ...validConversation(ALICE_UID), isAdmin: true })
  );

  // Reject future timestamp
  await assertFails(
    convCol.doc("conv_future").set(
      validConversation(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );

  // Reject invalid modelMode
  await assertFails(
    convCol.doc("conv_mode").set(validConversation(ALICE_UID, { modelMode: "ULTRA" }))
  );

  // Valid partial update (title + pinned + updatedAt)
  await assertSucceeds(
    convCol.doc("conv_1").update({
      title: "Updated Trip Plan",
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    convCol.doc("conv_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject oversized title
  await assertFails(
    convCol.doc("conv_1").update({
      title: "a".repeat(121),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid delete
  await assertSucceeds(convCol.doc("conv_1").delete());
});

test("Cross-user access to conversations and messages is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .set(validConversation(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("conversations")
      .doc("bob_conv")
      .collection("messages")
      .doc("msg_1")
      .set(validMessage(BOB_UID, "bob_conv"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobConvRef = aliceDb.collection("users").doc(BOB_UID).collection("conversations").doc("bob_conv");
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("conversations").get());
  await assertFails(bobConvRef.get());
  await assertFails(bobConvRef.update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobConvRef.delete());
  await assertFails(bobConvRef.collection("messages").get());
  await assertFails(bobConvRef.collection("messages").doc("msg_1").get());
});

test("Messages enforce parent conversation existence, strict schema, and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");
  const msgCol = convRef.collection("messages");

  // Cannot create orphaned message without parent conversation
  await assertFails(msgCol.doc("msg_orphan").set(validMessage(ALICE_UID, "conv_1")));

  // Create parent conversation first
  await assertSucceeds(convRef.set(validConversation(ALICE_UID)));

  // Empty messages query succeeds
  await assertSucceeds(msgCol.orderBy("createdAt", "asc").get());

  // Valid USER message
  await assertSucceeds(msgCol.doc("msg_user").set(validMessage(ALICE_UID, "conv_1")));

  // Valid MODEL message with optional modelName
  await assertSucceeds(
    msgCol.doc("msg_model").set(
      validMessage(ALICE_UID, "conv_1", {
        role: "MODEL",
        text: "Day 1: Visit Victoria Memorial and Park Street.",
        modelName: "gemini-4-hydrogen",
      })
    )
  );

  // Reject wrong conversationId or userId
  await assertFails(
    msgCol.doc("msg_wrong_conv").set(validMessage(ALICE_UID, "other_conv"))
  );
  await assertFails(
    msgCol.doc("msg_wrong_user").set(validMessage(BOB_UID, "conv_1"))
  );

  // Reject empty text or invalid role
  await assertFails(msgCol.doc("msg_empty").set(validMessage(ALICE_UID, "conv_1", { text: "" })));
  await assertFails(msgCol.doc("msg_role").set(validMessage(ALICE_UID, "conv_1", { role: "SYSTEM" })));

  // Valid update for regenerating model text/modelName
  await assertSucceeds(
    msgCol.doc("msg_model").update({
      text: "Updated itinerary starting at Dakshineswar.",
      modelName: "gemini-3.5-flash-lite",
    })
  );

  // Reject mutating role or createdAt
  await assertFails(msgCol.doc("msg_model").update({ role: "USER" }));
  await assertFails(msgCol.doc("msg_model").update({ createdAt: new Date(Date.now() - 1000) }));

  // Delete message succeeds
  await assertSucceeds(msgCol.doc("msg_model").delete());
});
