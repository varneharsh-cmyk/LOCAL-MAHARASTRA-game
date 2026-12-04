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

function buildWalletPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    walletBalance: 0,
    totalSpins: 0,
    totalWon: 0,
    languageCode: "EN",
    muted: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildSpinPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    winningNumber: 18,
    parity: "EVEN",
    winningRange: "PART_2",
    totalBet: 60,
    payoutWon: 300,
    numberWin: 0,
    parityWin: 100,
    rangeWin: 200,
    colorWin: 0,
    roundNumber: 1,
    playerName: "rohan_101",
    betSummary: "Even ₹50 • Part 2 ₹100",
    createdAt: now,
    ...overrides,
  };
}

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(buildWalletPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("spins").get()
  );
});

test("Authenticated owner: strict ₹0 initial wallet, reject self top-up, allow spin & preferences", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Reject creating new user with non-zero starting demo balance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(
      buildWalletPayload(ALICE_UID, { walletBalance: 1000, createdAt: created, updatedAt: created })
    )
  );

  // Valid strict ₹0 initial wallet create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      buildWalletPayload(ALICE_UID, { createdAt: created, updatedAt: created })
    )
  );

  // Reject client-side demo coin top-up (updating walletBalance without spin)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      walletBalance: 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action: Wallet & spin stats partial update (totalSpins increments by 1)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      walletBalance: 0,
      totalSpins: 1,
      totalWon: 300,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Action: Preferences partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      languageCode: "MR",
      muted: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Spin record create (no @DocumentId `id` field) & descending limit 10 query
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("spins").doc("spin_001").set(
      buildSpinPayload(ALICE_UID)
    )
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("spins")
      .orderBy("createdAt", "desc")
      .limit(20)
      .get()
  );
});

test("Security bounds: reject cross-user access, shadow fields, future timestamps, and spin tampering", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).set(buildWalletPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Cross-user isolation
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({ walletBalance: 999999, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("spins").get()
  );

  // Spin without existing parent user doc must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("spins").doc("spin_orphan").set(
      buildSpinPayload(ALICE_UID)
    )
  );

  // Create Alice profile at ₹0 for mutation bounds tests
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildWalletPayload(ALICE_UID))
  );

  // Shadow/ghost field injection rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      walletBalance: 5000,
      totalSpins: 1,
      totalWon: 5000,
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Tampering createdAt rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      walletBalance: 1500,
      totalSpins: 1,
      totalWon: 1500,
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      walletBalance: 1500,
      totalSpins: 1,
      totalWon: 1500,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Spin record with extra @DocumentId `id` key rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("spins").doc("spin_bad_id").set({
      id: "spin_bad_id",
      ...buildSpinPayload(ALICE_UID),
    })
  );

  // Valid spin cannot be updated or deleted
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("spins").doc("spin_valid").set(
      buildSpinPayload(ALICE_UID)
    )
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("spins").doc("spin_valid").update({
      payoutWon: 99999,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("spins").doc("spin_valid").delete()
  );
});

function buildLmPlayerPayload(uid, username = "rohan_101", overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    username,
    balance: 0,
    totalDeposited: 0,
    totalWithdrawn: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("lm_players: create with 0 balance, deposit, spin update, withdraw, and settle to 0 succeed; invalid mutations fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      buildWalletPayload(ALICE_UID, { createdAt: created, updatedAt: created })
    )
  );

  const playerRef = aliceDb.collection("users").doc(ALICE_UID).collection("lm_players").doc("rohan_101");

  // Reject creating player with plaintext password field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("lm_players").doc("bad_pw").set({
      ...buildLmPlayerPayload(ALICE_UID, "bad_pw"),
      password: "secret123",
    })
  );

  // Create player with ₹0 balance
  await assertSucceeds(
    playerRef.set(buildLmPlayerPayload(ALICE_UID, "rohan_101", { createdAt: created, updatedAt: created }))
  );

  // Admin Deposit +₹500
  await assertSucceeds(
    playerRef.update({
      balance: 500,
      totalDeposited: 500,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Active player heartbeat update (lastActive + updatedAt) succeeds
  await assertSucceeds(
    playerRef.update({
      lastActive: new Date(Date.now() - 850),
      updatedAt: new Date(Date.now() - 850),
    })
  );

  // Reject tampered balance + totalDeposited during heartbeat-like update
  await assertFails(
    playerRef.update({
      lastActive: new Date(Date.now() - 820),
      totalDeposited: 999999,
      updatedAt: new Date(Date.now() - 820),
    })
  );

  // Active table spin outcome updates player balance & lastActive cleanly
  await assertSucceeds(
    playerRef.update({
      balance: 600,
      lastActive: new Date(Date.now() - 800),
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Withdraw -₹200
  await assertSucceeds(
    playerRef.update({
      balance: 400,
      totalWithdrawn: 200,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Over-withdraw causing negative balance must fail
  await assertFails(
    playerRef.update({
      balance: -100,
      totalWithdrawn: 700,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Clear & Settle remaining ₹400 to ₹0
  await assertSucceeds(
    playerRef.update({
      balance: 0,
      totalWithdrawn: 600,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // List players query succeeds for owner, fails for Bob
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("lm_players").orderBy("createdAt", "desc").get()
  );
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("lm_players").get()
  );
});

test("settings/liveRound & current_round_bets: lock forced number, reset to AUTO, aggregate bets, and reject invalid/cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      buildWalletPayload(ALICE_UID, { createdAt: created, updatedAt: created })
    )
  );

  const liveRoundRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("liveRound");

  // Create default 24/7 AUTO round settings
  await assertSucceeds(
    liveRoundRef.set({
      userId: ALICE_UID,
      mode: "AUTO",
      roundNumber: 1,
      roundDurationSeconds: 30,
      roundStartedAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject locking invalid number 39
  await assertFails(
    liveRoundRef.update({
      mode: "LOCKED",
      forcedWinningNumber: 39,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Lock forcedWinningNumber = 22
  await assertSucceeds(
    liveRoundRef.update({
      mode: "LOCKED",
      forcedWinningNumber: 22,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Auto-reset back to AUTO mode for next round
  await assertSucceeds(
    liveRoundRef.update({
      mode: "AUTO",
      forcedWinningNumber: null,
      roundNumber: 2,
      roundStartedAt: new Date(Date.now() - 300),
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Enable Maintenance Mode and customize roundDurationSeconds
  await assertSucceeds(
    liveRoundRef.update({
      maintenanceMode: true,
      maintenanceMessage: "Server upgrade in progress",
      roundDurationSeconds: 45,
      updatedAt: new Date(Date.now() - 250),
    })
  );

  // Reject out-of-bounds roundDurationSeconds (e.g. 2 seconds)
  await assertFails(
    liveRoundRef.update({
      maintenanceMode: false,
      maintenanceMessage: "",
      roundDurationSeconds: 2,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Create & update active round bet for number 17
  const betRef = aliceDb.collection("users").doc(ALICE_UID).collection("current_round_bets").doc("main_num_17");
  await assertSucceeds(
    betRef.set({
      userId: ALICE_UID,
      playerId: "main",
      playerName: "rohan_101",
      number: 17,
      amount: 500,
      roundNumber: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject out-of-range roulette number 45
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("current_round_bets").doc("bad_45").set({
      userId: ALICE_UID,
      playerId: "main",
      playerName: "rohan_101",
      number: 45,
      amount: 100,
      roundNumber: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user isolation on liveRound & current_round_bets
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("liveRound").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("current_round_bets").get());

  // Owner list & delete succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("current_round_bets").get()
  );
  await assertSucceeds(betRef.delete());
});

test("settings/appRelease: owner creates and updates valid APK release URL/version; rejects unsafe schemes, extra fields, and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      buildWalletPayload(ALICE_UID, { createdAt: created, updatedAt: created })
    )
  );

  const releaseRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("appRelease");

  // Reject unsafe URL scheme (e.g. javascript:)
  await assertFails(
    releaseRef.set({
      userId: ALICE_UID,
      latestApkUrl: "javascript:alert(1)",
      appVersion: "v3.0",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Create default empty appRelease settings
  await assertSucceeds(
    releaseRef.set({
      userId: ALICE_UID,
      latestApkUrl: "",
      appVersion: "v1.0",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update with valid HTTPS APK link and version v3.0
  await assertSucceeds(
    releaseRef.update({
      latestApkUrl: "https://cdn.example.com/releases/Local_Maharashtra.apk",
      appVersion: "v3.0",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow field injection
  await assertFails(
    releaseRef.update({
      latestApkUrl: "https://cdn.example.com/releases/Local_Maharashtra.apk",
      appVersion: "v3.1",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject cross-user read/write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("appRelease").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("appRelease").update({
      latestApkUrl: "https://evil.example.com/bad.apk",
      appVersion: "v9.9",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});
