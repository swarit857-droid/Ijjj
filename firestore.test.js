const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_chromalab_1";
const BOB_UID = "bob_chromalab_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validEditPayload(userId, createdAt, updatedAt, overrides = {}) {
  return {
    userId,
    sourceType: "sample",
    sourceKey: "coastal",
    title: "Big Sur Coast",
    presetId: "warm_film",
    presetIntensity: 0.85,
    editCount: 3,
    adjustments: {
      exposure: 12.5,
      contrast: 15.0,
      brightness: 0.0,
      saturation: 8.0,
      warmth: 18.0,
      tint: -2.0,
      fade: 10.0,
      vignette: 20.0,
      grain: 5.0,
      sharpen: 12.0,
    },
    cropRect: {
      left: 0.0,
      top: 0.05,
      right: 1.0,
      bottom: 0.95,
    },
    rotationDegrees: 0,
    straightenDegrees: 1.5,
    flipHorizontal: false,
    flipVertical: false,
    textOverlays: [
      {
        id: 101,
        text: "Golden Hour",
        x: 0.5,
        y: 0.8,
        scale: 1.0,
        colorArgb: 0xffffffff,
        style: "EDITORIAL",
      },
    ],
    strokes: [],
    createdAt,
    updatedAt,
    ...overrides,
  };
}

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

test("Unauthenticated user cannot read or write any recentEdits", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("recentEdits").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("recentEdits")
      .doc("sample_coastal")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("recentEdits")
      .doc("sample_coastal")
      .set(validEditPayload(ALICE_UID, now, now))
  );
});

test("Authenticated owner can create, read, list, update, and delete recentEdit", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("recentEdits");
  const docRef = col.doc("sample_coastal");

  // Create (exact Kotlin payload without @DocumentId `id`)
  await assertSucceeds(
    docRef.set(validEditPayload(ALICE_UID, created, created))
  );

  // Get & ordered list query mirroring Kotlin repository
  await assertSucceeds(docRef.get());
  await assertSucceeds(col.orderBy("updatedAt", "desc").limit(20).get());

  // Partial update preserving createdAt and userId
  await assertSucceeds(
    docRef.update({
      presetId: "golden_hour",
      presetIntensity: 0.65,
      editCount: 4,
      updatedAt: updated,
    })
  );

  // Delete
  await assertSucceeds(docRef.delete());
});

test("Cross-user isolation blocks Bob from accessing Alice's edits", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("recentEdits")
      .doc("sample_coastal")
      .set(validEditPayload(ALICE_UID, created, created));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("recentEdits");
  const aliceDoc = aliceCol.doc("sample_coastal");

  await assertFails(aliceCol.get());
  await assertFails(aliceDoc.get());
  await assertFails(
    aliceDoc.update({ title: "Hijacked", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(aliceDoc.delete());
  await assertFails(
    aliceCol
      .doc("sample_portrait")
      .set(validEditPayload(BOB_UID, created, created))
  );
});

test("Rejects identity spoofing, extra @DocumentId 'id' key, and ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("recentEdits");

  // Spoofed userId
  await assertFails(
    col.doc("spoofed").set(validEditPayload(BOB_UID, now, now))
  );

  // Forbidden @DocumentId 'id' field in payload
  await assertFails(
    col
      .doc("with_id")
      .set(validEditPayload(ALICE_UID, now, now, { id: "with_id" }))
  );

  // Ghost field injection
  await assertFails(
    col
      .doc("ghost")
      .set(validEditPayload(ALICE_UID, now, now, { isAdmin: true }))
  );
});

test("Rejects invalid timestamps, immutable createdAt change, and out-of-range values", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const future = new Date(Date.now() + 60000);
  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("recentEdits");

  // Future timestamp rejected
  await assertFails(
    col.doc("future_ts").set(validEditPayload(ALICE_UID, future, future))
  );

  // Invalid sourceType
  await assertFails(
    col
      .doc("bad_source")
      .set(validEditPayload(ALICE_UID, created, created, { sourceType: "web" }))
  );

  // Out-of-range exposure (> 100)
  const badAdj = { ...validEditPayload(ALICE_UID, created, created).adjustments, exposure: 150.0 };
  await assertFails(
    col
      .doc("bad_adj")
      .set(validEditPayload(ALICE_UID, created, created, { adjustments: badAdj }))
  );

  // Invalid rotationDegrees
  await assertFails(
    col
      .doc("bad_rot")
      .set(validEditPayload(ALICE_UID, created, created, { rotationDegrees: 45 }))
  );

  // Immutable createdAt mutation rejected
  await assertSucceeds(
    col.doc("sample_neon").set(validEditPayload(ALICE_UID, created, created))
  );
  await assertFails(
    col.doc("sample_neon").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Rejects invalid document IDs and oversized title/lists", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("recentEdits");

  await assertFails(
    col.doc("bad id!").set(validEditPayload(ALICE_UID, now, now))
  );
  await assertFails(
    col
      .doc("long_title")
      .set(validEditPayload(ALICE_UID, now, now, { title: "A".repeat(121) }))
  );

  const tooManyOverlays = Array.from({ length: 21 }, (_, i) => ({
    id: i,
    text: "x",
    x: 0.5,
    y: 0.5,
    scale: 1.0,
    colorArgb: 0xffffffff,
    style: "MINIMAL",
  }));
  await assertFails(
    col
      .doc("too_many_text")
      .set(
        validEditPayload(ALICE_UID, now, now, { textOverlays: tooManyOverlays })
      )
  );
});
