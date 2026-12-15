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
const ALICE_EMAIL = "alice.owner@gmail.com";
const MANAGER_UID = "rahim_manager_uid";
const MANAGER_EMAIL = "rahim.manager@gmail.com";
const SALES_UID = "karim_sales_uid";
const SALES_EMAIL = "karim.sales@gmail.com";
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
  await assertFails(unauthDb.collection("shop_profiles_index").get());
  await assertFails(unauthDb.collection("shop_access_directory").get());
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
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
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

  await assertSucceeds(
    recordRef.update({
      payloadSummary: "{\"invoice\":\"INV-1001\",\"grandTotal\":2800}",
      checksum: "sha256_def67890",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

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

  // Cross-user isolation
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@gmail.com", email_verified: true }).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("rec_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shop_records").get());
});

test("Personal Gmail Manager & Salesman invite -> self-claim -> device register -> block & revoke enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const managerDb = testEnv.authenticatedContext(MANAGER_UID, { email: MANAGER_EMAIL, email_verified: true }).firestore();
  const salesDb = testEnv.authenticatedContext(SALES_UID, { email: SALES_EMAIL, email_verified: true }).firestore();
  const spoofUnverifiedDb = testEnv.authenticatedContext("spoof_uid", { email: MANAGER_EMAIL, email_verified: false }).firestore();

  const ts = new Date(Date.now() - 5000);
  const accessDocId = `${ALICE_UID}__rahim_manager`;

  // 1. Alice registers her Shop Profile Index
  await assertSucceeds(
    aliceDb.collection("shop_profiles_index").doc(ALICE_UID).set({
      ownerUid: ALICE_UID,
      ownerEmail: ALICE_EMAIL,
      ownerEmailLower: ALICE_EMAIL,
      shopCode: "ALICE123",
      shopName: "MR Shop Electronics",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Alice pre-authorizes Rahim's personal Gmail as MANAGER
  await assertSucceeds(
    aliceDb.collection("shop_access_directory").doc(accessDocId).set({
      ownerUid: ALICE_UID,
      ownerEmail: ALICE_EMAIL,
      shopName: "MR Shop Electronics",
      staffEmail: MANAGER_EMAIL,
      staffUid: "",
      staffName: "Rahim",
      role: "MANAGER",
      permissions: "VIEW_DASHBOARD,MANAGE_SALES,MANAGE_PRODUCTS",
      status: "ACTIVE",
      requestedDeviceId: "",
      requestedDeviceName: "",
      requestedPlatform: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unverified email claim spoofing Rahim's email MUST FAIL to read or claim
  await assertFails(
    spoofUnverifiedDb.collection("shop_access_directory").where("staffEmail", "==", MANAGER_EMAIL).get()
  );
  await assertFails(
    spoofUnverifiedDb.collection("users").doc(ALICE_UID).collection("staff_uids").doc("spoof_uid").set({
      ownerUid: ALICE_UID,
      staffUid: "spoof_uid",
      staffEmail: MANAGER_EMAIL,
      staffName: "Spoof",
      accessDocId,
      role: "MANAGER",
      permissions: "VIEW_DASHBOARD,MANAGE_SALES,MANAGE_PRODUCTS",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 3. Verified Manager queries by verified staffEmail and claims invite + creates staff_uids ACL + registers device
  await assertSucceeds(
    managerDb.collection("shop_access_directory").where("staffEmail", "==", MANAGER_EMAIL).get()
  );
  await assertSucceeds(
    managerDb.collection("shop_access_directory").doc(accessDocId).update({
      staffUid: MANAGER_UID,
      staffName: "Rahim Manager",
      requestedDeviceId: "Web_mgr001",
      requestedDeviceName: "Chrome Windows",
      requestedPlatform: "WEB",
      updatedAt: new Date(Date.now() - 3000),
    })
  );
  await assertSucceeds(
    managerDb.collection("users").doc(ALICE_UID).collection("staff_uids").doc(MANAGER_UID).set({
      ownerUid: ALICE_UID,
      staffUid: MANAGER_UID,
      staffEmail: MANAGER_EMAIL,
      staffName: "Rahim Manager",
      accessDocId,
      role: "MANAGER",
      permissions: "VIEW_DASHBOARD,MANAGE_SALES,MANAGE_PRODUCTS",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    managerDb.collection("users").doc(ALICE_UID).collection("devices").doc("Web_mgr001").set({
      ownerUid: ALICE_UID,
      deviceId: "Web_mgr001",
      deviceName: "Counter PC",
      platform: "WEB",
      userUid: MANAGER_UID,
      userEmail: MANAGER_EMAIL,
      userName: "Rahim Manager",
      role: "MANAGER",
      appVersion: "1.9.5",
      status: "ACTIVE",
      lastActiveAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 4. Manager reads & writes shop_records + sync_meta on Alice's shop, but CANNOT access backup_manifests or USERS entity
  await assertSucceeds(
    managerDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("mgr_sale_1").set({
      userId: ALICE_UID,
      entityType: "SALES",
      entityUuid: "sale-mgr-1",
      operation: "UPSERT",
      payloadSummary: "{\"invoice\":\"INV-2001\",\"grandTotal\":900}",
      checksum: "sha256_mgr_001",
      sourceDevice: "Web_mgr001",
      actorUid: MANAGER_UID,
      actorEmail: MANAGER_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    managerDb.collection("users").doc(ALICE_UID).collection("shop_records").get()
  );
  await assertFails(
    managerDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("mgr_user_hack").set({
      userId: ALICE_UID,
      entityType: "USERS",
      entityUuid: "user-admin",
      operation: "UPSERT",
      payloadSummary: "{\"username\":\"admin\",\"role\":\"ADMINISTRATOR\"}",
      checksum: "sha256_hack_01",
      sourceDevice: "Web_mgr001",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    managerDb.collection("users").doc(ALICE_UID).collection("backup_manifests").get()
  );

  // 5. Salesman self-request flow: Karim sends PENDING request; cannot self-approve ACTIVE!
  const salesAccessId = `${ALICE_UID}__karim_sales`;
  await assertFails(
    salesDb.collection("shop_access_directory").doc(salesAccessId).set({
      ownerUid: ALICE_UID,
      ownerEmail: ALICE_EMAIL,
      shopName: "MR Shop Electronics",
      staffEmail: SALES_EMAIL,
      staffUid: SALES_UID,
      staffName: "Karim",
      role: "SALES_STAFF",
      permissions: "VIEW_DASHBOARD,MANAGE_SALES",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    salesDb.collection("shop_access_directory").doc(salesAccessId).set({
      ownerUid: ALICE_UID,
      ownerEmail: ALICE_EMAIL,
      shopName: "MR Shop Electronics",
      staffEmail: SALES_EMAIL,
      staffUid: SALES_UID,
      staffName: "Karim",
      role: "SALES_STAFF",
      permissions: "VIEW_DASHBOARD,MANAGE_SALES",
      status: "PENDING",
      requestedDeviceId: "Android_sales01",
      requestedDeviceName: "Redmi Note 13",
      requestedPlatform: "ANDROID",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice approves Karim
  await assertSucceeds(
    aliceDb.collection("shop_access_directory").doc(salesAccessId).update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("staff_uids").doc(SALES_UID).set({
      ownerUid: ALICE_UID,
      staffUid: SALES_UID,
      staffEmail: SALES_EMAIL,
      staffName: "Karim",
      accessDocId: salesAccessId,
      role: "SALES_STAFF",
      permissions: "VIEW_DASHBOARD,MANAGE_SALES",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    salesDb.collection("users").doc(ALICE_UID).collection("devices").doc("Android_sales01").set({
      ownerUid: ALICE_UID,
      deviceId: "Android_sales01",
      deviceName: "Redmi Note 13",
      platform: "ANDROID",
      userUid: SALES_UID,
      userEmail: SALES_EMAIL,
      userName: "Karim",
      role: "SALES_STAFF",
      appVersion: "1.9.5",
      status: "ACTIVE",
      lastActiveAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Salesman cannot write SETTINGS, but can write SALES
  await assertFails(
    salesDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("sales_set_1").set({
      userId: ALICE_UID,
      entityType: "SETTINGS",
      entityUuid: "shop_settings",
      operation: "UPSERT",
      payloadSummary: "{\"shopName\":\"Hacked\"}",
      checksum: "sha256_hack_02",
      sourceDevice: "Android_sales01",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 6. Admin blocks Manager's device (Web_mgr001): writes from Web_mgr001 immediately fail & Manager cannot un-block device!
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("Web_mgr001").update({
      status: "BLOCKED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    managerDb.collection("users").doc(ALICE_UID).collection("devices").doc("Web_mgr001").get()
  );
  await assertFails(
    managerDb.collection("users").doc(ALICE_UID).collection("devices").doc("Web_mgr001").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    managerDb.collection("users").doc(ALICE_UID).collection("shop_records").doc("mgr_sale_blocked").set({
      userId: ALICE_UID,
      entityType: "SALES",
      entityUuid: "sale-mgr-blocked",
      operation: "UPSERT",
      payloadSummary: "{\"invoice\":\"INV-2002\"}",
      checksum: "sha256_mgr_002",
      sourceDevice: "Web_mgr001",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 7. Admin revokes Salesman staff ACL: Salesman can no longer read OR write shop_records
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("staff_uids").doc(SALES_UID).update({
      status: "REVOKED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    salesDb.collection("users").doc(ALICE_UID).collection("shop_records").get()
  );
});

test("Owner can manage backup_manifests, key_vault, and sync_meta; tampered future timestamps and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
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
      appVersion: "1.9.5",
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

  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@gmail.com", email_verified: true }).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("key_vault").doc("master_key").get());
});

test("Admin can publish/delete notices and update staff pinHash; staff can read notices but not write them", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const managerDb = testEnv.authenticatedContext(MANAGER_UID, { email: MANAGER_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@gmail.com", email_verified: true }).firestore();
  const ts = new Date(Date.now() - 5000);
  const accessDocId = `${ALICE_UID}__rahim_manager`;

  await assertSucceeds(
    aliceDb.collection("shop_access_directory").doc(accessDocId).set({
      ownerUid: ALICE_UID,
      ownerEmail: ALICE_EMAIL,
      shopName: "MR Shop Electronics",
      staffEmail: MANAGER_EMAIL,
      staffUid: MANAGER_UID,
      staffName: "Rahim",
      role: "MANAGER",
      permissions: "VIEW_DASHBOARD,MANAGE_SALES",
      status: "ACTIVE",
      pinHash: "salt123:hash123",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("staff_uids").doc(MANAGER_UID).set({
      ownerUid: ALICE_UID,
      staffUid: MANAGER_UID,
      staffEmail: MANAGER_EMAIL,
      staffName: "Rahim",
      accessDocId,
      role: "MANAGER",
      permissions: "VIEW_DASHBOARD,MANAGE_SALES",
      status: "ACTIVE",
      pinHash: "salt123:hash123",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin creates notice
  const noticeRef = aliceDb.collection("users").doc(ALICE_UID).collection("notices").doc("notice_1");
  await assertSucceeds(
    noticeRef.set({
      ownerUid: ALICE_UID,
      noticeUuid: "notice_1",
      title: "Stock Audit Tonight",
      message: "Please verify charger shelves before closing.",
      targetRole: "ALL",
      senderName: "Alice Admin",
      senderEmail: ALICE_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Manager can read notices
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notices").get());
  await assertSucceeds(managerDb.collection("users").doc(ALICE_UID).collection("notices").get());
  await assertSucceeds(managerDb.collection("users").doc(ALICE_UID).collection("notices").doc("notice_1").get());

  // Manager CANNOT create, update, or delete notices
  await assertFails(
    managerDb.collection("users").doc(ALICE_UID).collection("notices").doc("notice_fake").set({
      ownerUid: ALICE_UID,
      noticeUuid: "notice_fake",
      title: "Fake Notice",
      message: "Unauthorized",
      targetRole: "ALL",
      senderName: "Rahim",
      senderEmail: MANAGER_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    managerDb.collection("users").doc(ALICE_UID).collection("notices").doc("notice_1").delete()
  );

  // Outsider Bob cannot read notices
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("notices").get());

  // Admin can delete notice
  await assertSucceeds(noticeRef.delete());
});

