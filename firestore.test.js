const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated users cannot read or write profiles or scans", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("scans").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      defaultCropMode: "AUTO",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").set({
      userId: ALICE_UID,
      title: "Secret Scan",
      kind: "DOCUMENT",
      pageCount: 1,
      qrType: "TEXT",
      appliedFilter: "MAGIC_SCAN",
      cropMode: "AUTO",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, read, and partially update their UserProfile with AUTO/MANUAL cropMode", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sharma",
      email: "alice@example.com",
      defaultCropMode: "AUTO",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update switching to MANUAL crop mode
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultCropMode: "MANUAL",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid crop mode
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultCropMode: "INVALID_MODE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, list, update, and delete CloudScanRecords matching Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Mirror Kotlin CloudScanRepository create payload (NO @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_101").set({
      userId: ALICE_UID,
      localScanId: 101,
      title: "Passport Scan",
      kind: "DOCUMENT",
      pageCount: 2,
      extractedText: "Sample OCR text",
      qrRawValue: "",
      qrFormat: "",
      qrType: "TEXT",
      appliedFilter: "MAGIC_SCAN",
      cropMode: "MANUAL",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List subcollection query matching Kotlin repository
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").get()
  );

  // Partial update mirroring Kotlin rename / pin
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_101").update({
      title: "Passport PDF",
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject explicit `@DocumentId` id field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_102").set({
      id: "scan_102",
      userId: ALICE_UID,
      title: "Bad ID Field",
      kind: "DOCUMENT",
      pageCount: 1,
      qrType: "TEXT",
      appliedFilter: "ORIGINAL",
      cropMode: "AUTO",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_103").set({
      userId: ALICE_UID,
      title: "Future Scan",
      kind: "DOCUMENT",
      pageCount: 1,
      qrType: "TEXT",
      appliedFilter: "ORIGINAL",
      cropMode: "AUTO",
      pinned: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_101").delete()
  );
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's data", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      defaultCropMode: "AUTO",
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("users").doc(ALICE_UID).collection("scans").doc("alice_scan").set({
      userId: ALICE_UID,
      title: "Alice Private Doc",
      kind: "DOCUMENT",
      pageCount: 3,
      qrType: "TEXT",
      appliedFilter: "MAGIC_SCAN",
      cropMode: "AUTO",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").doc("alice_scan").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("scans").doc("alice_scan").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").doc("alice_scan").delete());
});
