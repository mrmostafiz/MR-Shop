const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_shop_owner";
const BOB_UID = "bob_other_user";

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

test("Unauthenticated users cannot read or write any MR Shop collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("shop_records").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("backup_manifests").doc("bk_1").set({
      userId: ALICE_UID,
      driveFileId: "drive_1",
      fileName: "mr_shop.zip.enc",
      tier: "DAILY",
      format: "ZIP",
      periodKey: "2026-11-19",
      fileSizeBytes: 1024,
      sha256Checksum: "abcdef1234567890abcdef",
      keyFingerprint: "fp_12345678",
      status: "COMPLETED",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, update, and query shop_records without passwordHash; ghost fields and passwordHash rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const recordRef = aliceDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("rec_1");

  await assertSucceeds(
    recordRef.set({
      userId: ALICE_UID,
      entityType: "SALES",
      entityUuid: "sale-uuid-1",
      operation: "UPSERT",
      payloadSummary: "{\"invoice\":\"INV-1001\",\"grandTotal\":2700}",
      checksum: "sha256_abc12345",
      sourceDevice: "Pixel-7",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    recordRef.update({
      payloadSummary: "{\"invoice\":\"INV-1001\",\"grandTotal\":2800}",
      checksum: "sha256_def67890",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List query succeeds on owner path
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shop_records").get()
  );

  // Password hash leak attempt must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("rec_leak").set({
      userId: ALICE_UID,
      entityType: "USERS",
      entityUuid: "user-1",
      operation: "UPSERT",
      payloadSummary: "{\"username\":\"admin\",\"passwordHash\":\"secret\"}",
      checksum: "sha256_abc12345",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Ghost field / @DocumentId 'id' rejection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("rec_ghost").set({
      id: "rec_ghost",
      userId: ALICE_UID,
      entityType: "PRODUCTS",
      entityUuid: "prod-1",
      operation: "UPSERT",
      payloadSummary: "{\"name\":\"Charger\"}",
      checksum: "sha256_abc12345",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Tally Khata person & entry records succeed for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("tally_person_1").set({
      userId: ALICE_UID,
      entityType: "TALLY_PERSONS",
      entityUuid: "tally-person-1",
      operation: "UPSERT",
      payloadSummary: "{\"name\":\"Karim\",\"phone\":\"01700000000\",\"netBalance\":500}",
      checksum: "sha256_tallyp01",
      sourceDevice: "Android_Counter",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("tally_entry_1").set({
      userId: ALICE_UID,
      entityType: "TALLY_ENTRIES",
      entityUuid: "tally-entry-1",
      operation: "UPSERT",
      payloadSummary: "{\"personUuid\":\"tally-person-1\",\"entryType\":\"GIVEN\",\"amount\":500,\"purpose\":\"Mobile charger baki\"}",
      checksum: "sha256_tallye01",
      sourceDevice: "Desktop_PC",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user isolation: Bob cannot read or modify Alice's records
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("rec_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("tally_entry_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shop_records").get());
});

test("Owner can manage backup_manifests, key_vault, and sync_meta; tampered future timestamps and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const manifestRef = aliceDb.collection("users").doc(ALICE_UID).collection("backup_manifests").doc("man_1");
  await assertSucceeds(
    manifestRef.set({
      userId: ALICE_UID,
      driveFileId: "drive_file_123",
      fileName: "mr_shop_backup_daily_2026-11-19.zip.enc",
      tier: "DAILY",
      format: "ZIP",
      periodKey: "2026-11-19",
      fileSizeBytes: 54321,
      sha256Checksum: "1234567890abcdef1234567890abcdef",
      keyFingerprint: "kp_12345678",
      status: "COMPLETED",
      protectedBackup: false,
      recordCount: 42,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    manifestRef.update({
      protectedBackup: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("key_vault").doc("master_key").set({
      userId: ALICE_UID,
      keyFingerprint: "kp_12345678",
      wrappedKeyCiphertext: "base64ciphertextvalue1234567890",
      iv: "base64iv123456",
      salt: "base64salt123456",
      iterations: 65536,
      deviceLabel: "Shop Counter Phone",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sync_meta").doc("device_primary").set({
      userId: ALICE_UID,
      deviceName: "Counter Device",
      pendingCount: 0,
      failedCount: 0,
      lastSyncStatus: "SYNCED",
      appVersion: "1.0",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Tampered future timestamp must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("sync_meta").doc("device_bad").set({
      userId: ALICE_UID,
      deviceName: "Tampered",
      pendingCount: 0,
      failedCount: 0,
      lastSyncStatus: "SYNCED",
      createdAt: new Date(Date.now() + 120000),
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Cross-user key_vault access must fail
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("key_vault").doc("master_key").get());
});
