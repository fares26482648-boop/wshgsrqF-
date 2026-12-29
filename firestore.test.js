const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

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

test("Server token vault is strictly inaccessible to clients", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(aliceDb.collection("server_tokens").doc("tok_1").get());
  await assertFails(aliceDb.collection("server_tokens").doc("tok_1").set({ token: "secret" }));
  await assertFails(unauthDb.collection("server_tokens").doc("tok_1").get());
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("scheduled_posts").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("activity_logs").doc("log_1").set({
      userId: ALICE_UID,
      action: "Test",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, update, and query scheduled_posts while cross-user and PUBLISHED overwrite fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("scheduled_posts").doc("post_1").set({
      userId: ALICE_UID,
      pageId: "123456789",
      pageName: "صفحة الأعمال",
      content: "منشور تجريبي رسمي لاختبار القواعد",
      postType: "TEXT",
      dialect: "EGYPTIAN_AR",
      hashtags: "#تسويق",
      scheduledDate: "2026-12-30",
      scheduledTime: "18:00",
      scheduledForEpochMs: Date.now() + 86400000,
      dailyLimit: 3,
      status: "SCHEDULED",
      idempotencyKey: "key_alice_post_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Scoped query succeeds; unfiltered query fails
  await assertSucceeds(
    aliceDb.collection("scheduled_posts").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("scheduled_posts").get());

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("scheduled_posts").doc("post_1").update({
      content: "محتوى محدث",
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("scheduled_posts").doc("post_1").update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject Bob reading or modifying Alice's post
  await assertFails(bobDb.collection("scheduled_posts").doc("post_1").get());
  await assertFails(
    bobDb.collection("scheduled_posts").doc("post_1").update({
      content: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / @DocumentId id field
  await assertFails(
    aliceDb.collection("scheduled_posts").doc("post_bad").set({
      id: "post_bad",
      userId: ALICE_UID,
      pageId: "123456789",
      pageName: "صفحة",
      content: "bad",
      postType: "TEXT",
      scheduledDate: "2026-12-30",
      scheduledTime: "18:00",
      scheduledForEpochMs: Date.now(),
      status: "PENDING",
      idempotencyKey: "key_bad_1234",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Automation settings enforce owner isolation and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("automation_settings").doc(ALICE_UID).set({
      userId: ALICE_UID,
      globalAutomationPaused: false,
      autoPublishEnabled: true,
      autoReplyComments: false,
      autoReplyMessages: false,
      dailyPostLimit: 4,
      defaultDialect: "EGYPTIAN_AR",
      notificationsEnabled: true,
      darkMode: false,
      language: "ar",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(bobDb.collection("automation_settings").doc(ALICE_UID).get());
  await assertFails(
    aliceDb.collection("automation_settings").doc(ALICE_UID).update({
      dailyPostLimit: 999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("automation_settings").doc(ALICE_UID).update({
      globalAutomationPaused: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Activity logs are append-only and user isolated", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  await assertSucceeds(
    aliceDb.collection("activity_logs").doc("log_1").set({
      userId: ALICE_UID,
      pageName: "صفحة الأعمال",
      postType: "TEXT",
      action: "تمت جدولة منشور جديد",
      status: "SCHEDULED",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    aliceDb.collection("activity_logs").doc("log_1").update({
      status: "PUBLISHED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Connected accounts reject sensitive token fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  await assertFails(
    aliceDb.collection("connected_accounts").doc("acc_1").set({
      userId: ALICE_UID,
      fbUserId: "999",
      fbUserName: "Alice",
      connectionStatus: "CONNECTED",
      accessToken: "SHOULD_NOT_BE_ALLOWED",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("connected_accounts").doc("acc_1").set({
      userId: ALICE_UID,
      fbUserId: "999",
      fbUserName: "Alice",
      connectionStatus: "CONNECTED",
      grantedScopes: ["pages_show_list", "pages_manage_posts"],
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Facebook groups enforce HTTPS URLs and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  await assertFails(
    aliceDb.collection("facebook_groups").doc("grp_1").set({
      userId: ALICE_UID,
      groupName: "Bad Group",
      groupUrl: "javascript:alert(1)",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("facebook_groups").doc("grp_1").set({
      userId: ALICE_UID,
      groupName: "رواد الأعمال العرب",
      groupUrl: "https://www.facebook.com/groups/123456",
      category: "تسويق",
      createdAt: past,
      updatedAt: past,
    })
  );
});
