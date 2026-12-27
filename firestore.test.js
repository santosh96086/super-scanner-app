const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_uid_1";
const OWNER_EMAIL = "santosh96086@gmail.com";
const ADMIN_UID = "admin_uid_2";
const ADMIN_EMAIL = "helper_admin@gmail.com";
const ADMIN_EMAIL_KEY = "helper_admin_at_gmail_dot_com";
const ALICE_UID = "alice_uid_3";
const ALICE_EMAIL = "alice@gmail.com";
const BOB_UID = "bob_uid_4";
const BOB_EMAIL = "bob@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function baseProfile(uid, email, role, ts) {
  return {
    userId: uid,
    email,
    displayName: "Test User",
    role,
    blocked: false,
    storageUsedBytes: 0,
    storageQuotaBytes: 524288000,
    scanCount: 0,
    docCount: 0,
    language: "en",
    themeMode: "system",
    defaultSaveLocation: "local",
    scannerQuality: "hd",
    pdfCompression: "medium",
    canScan: true,
    canEditOffice: true,
    canExportPdf: true,
    canUseDrive: true,
    lastLoginAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);
  await assertFails(db.collection("users").get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(baseProfile(ALICE_UID, ALICE_EMAIL, "CLIENT", ts)));
  await assertFails(db.collection("activity_logs").get());
  await assertFails(db.collection("app_config").doc("global").get());
});

test("Owner Super Admin initializes strictly via verified email token", async () => {
  const ts = new Date(Date.now() - 2000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set(baseProfile(OWNER_UID, OWNER_EMAIL, "OWNER_ADMIN", ts))
  );

  // Spoofed unverified email CANNOT claim OWNER_ADMIN
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: OWNER_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofDb.collection("users").doc("spoof_uid").set(baseProfile("spoof_uid", OWNER_EMAIL, "OWNER_ADMIN", ts))
  );

  // Normal client CANNOT self-assign OWNER_ADMIN or SUPER_ADMIN
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: ALICE_EMAIL,
    email_verified: true,
  }).firestore();
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(baseProfile(ALICE_UID, ALICE_EMAIL, "OWNER_ADMIN", ts))
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(baseProfile(ALICE_UID, ALICE_EMAIL, "SUPER_ADMIN", ts))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(baseProfile(ALICE_UID, ALICE_EMAIL, "CLIENT", ts))
  );
});

test("Owner can grant Additional Super Admin; Additional Admin cannot touch Owner or promote others", async () => {
  const ts = new Date(Date.now() - 5000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(ownerDb.collection("users").doc(OWNER_UID).set(baseProfile(OWNER_UID, OWNER_EMAIL, "OWNER_ADMIN", ts)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(baseProfile(ALICE_UID, ALICE_EMAIL, "CLIENT", ts)));

  // Owner creates grant for ADMIN_EMAIL
  await assertSucceeds(
    ownerDb.collection("admin_grants").doc(ADMIN_EMAIL_KEY).set({
      email: ADMIN_EMAIL,
      grantedByUid: OWNER_UID,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Granted user signs up as SUPER_ADMIN
  await assertSucceeds(adminDb.collection("users").doc(ADMIN_UID).set(baseProfile(ADMIN_UID, ADMIN_EMAIL, "SUPER_ADMIN", ts)));

  // Additional Super Admin can block a CLIENT
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      blocked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Additional Super Admin CANNOT downgrade/block/delete Owner
  await assertFails(
    adminDb.collection("users").doc(OWNER_UID).update({
      blocked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(adminDb.collection("users").doc(OWNER_UID).delete());
  await assertFails(ownerDb.collection("users").doc(OWNER_UID).delete());

  // Additional Super Admin CANNOT promote Alice to SUPER_ADMIN or add admin_grants
  await assertFails(
    adminDb.collection("users").doc(ALICE_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    adminDb.collection("admin_grants").doc("alice_at_gmail_dot_com").set({
      email: ALICE_EMAIL,
      grantedByUid: ADMIN_UID,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Client isolation: private docs, profile self-updates, shadow updates & queries", async () => {
  const ts = new Date(Date.now() - 5000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(baseProfile(ALICE_UID, ALICE_EMAIL, "CLIENT", ts)));
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).set(baseProfile(BOB_UID, BOB_EMAIL, "CLIENT", ts)));
  await assertSucceeds(ownerDb.collection("users").doc(OWNER_UID).set(baseProfile(OWNER_UID, OWNER_EMAIL, "OWNER_ADMIN", ts)));

  // Client cannot list all users
  await assertFails(aliceDb.collection("users").get());
  // Owner can list all users
  await assertSucceeds(ownerDb.collection("users").get());

  // Client cannot mutate role/blocked or add ghost field or future timestamp
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ role: "SUPER_ADMIN", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ ghostField: true, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ language: "hi", updatedAt: new Date(Date.now() + 60000) }));
  // Valid preference update succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({ language: "hi", themeMode: "dark", updatedAt: new Date(Date.now() - 1000) }));

  // Private document metadata under /users/{uid}/documents
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1").set({
      userId: ALICE_UID,
      title: "Invoice.pdf",
      category: "PDF",
      extension: "pdf",
      sizeBytes: 24576,
      pageCount: 2,
      folderName: "Root",
      starred: false,
      storageLocation: "local",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Reject @DocumentId `id` field inside map
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_2").set({
      id: "doc_2",
      userId: ALICE_UID,
      title: "Bad.pdf",
      category: "PDF",
      extension: "pdf",
      sizeBytes: 100,
      pageCount: 1,
      folderName: "Root",
      starred: false,
      storageLocation: "local",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Neither Bob nor Owner can read Alice's private documents
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("documents").get());
  await assertFails(ownerDb.collection("users").doc(ALICE_UID).collection("documents").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("documents").get());
});

test("Activity logs, login history, app_config, and plans permissions", async () => {
  const ts = new Date(Date.now() - 3000);
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(ownerDb.collection("users").doc(OWNER_UID).set(baseProfile(OWNER_UID, OWNER_EMAIL, "OWNER_ADMIN", ts)));

  // Activity log create allowed for own UID; read/list only for Super Admin; update/delete always denied
  await assertSucceeds(aliceDb.collection("activity_logs").doc("log_1").set({
    userId: ALICE_UID,
    userEmail: ALICE_EMAIL,
    action: "SCAN_SAVED",
    details: "Saved Invoice.pdf",
    createdAt: ts,
  }));
  await assertFails(aliceDb.collection("activity_logs").get());
  await assertSucceeds(ownerDb.collection("activity_logs").get());
  await assertFails(ownerDb.collection("activity_logs").doc("log_1").delete());

  // Login history query aligned with userId filter
  await assertSucceeds(aliceDb.collection("login_history").doc("lh_1").set({
    userId: ALICE_UID,
    userEmail: ALICE_EMAIL,
    eventType: "LOGIN",
    deviceLabel: "Android",
    createdAt: ts,
  }));
  await assertSucceeds(aliceDb.collection("login_history").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("login_history").get());
  await assertSucceeds(ownerDb.collection("login_history").get());

  // Global app_config writable only by Super Admin
  await assertFails(aliceDb.collection("app_config").doc("global").set({
    defaultQuotaMb: 1000, driveEnabled: true, subscriptionsEnabled: false,
    maintenanceMode: false, announcement: "", updatedByUid: ALICE_UID, updatedAt: ts,
  }));
  await assertSucceeds(ownerDb.collection("app_config").doc("global").set({
    defaultQuotaMb: 1000, driveEnabled: true, subscriptionsEnabled: true,
    maintenanceMode: false, announcement: "Welcome to Super Scanner", updatedByUid: OWNER_UID, updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection("app_config").doc("global").get());

  // Plans writable by Super Admin, active plans listable by signed-in users
  await assertSucceeds(ownerDb.collection("plans").doc("pro_plan").set({
    name: "Pro", storageQuotaMb: 10240, priceInr: 199,
    features: "HD Scans, OCR, Drive Sync", active: true, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection("plans").where("active", "==", true).get());
  await assertFails(aliceDb.collection("plans").doc("pro_plan").delete());
});
