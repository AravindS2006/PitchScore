const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const HOST_UID = "host_alice";
const PLAYER_UID = "player_bob";
const OUTSIDER_UID = "outsider_eve";
const ROOM_CODE = "AB12CD";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validRoomPayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    hostUid: HOST_UID,
    hostName: "Alice",
    openScoring: false,
    active: true,
    controllerUids: [HOST_UID],
    memberUids: [HOST_UID],
    matchTitle: "Turf Match 1",
    deliveries: [
      { e: "FOUR", r: 4, s: "Virat", ns: "Rohit", b: "Bumrah", out: "" },
    ],
    targetRuns: 80,
    totalOversLimit: 10,
    wideAddsExtra: true,
    noBallAddsExtra: true,
    trackPlayers: true,
    battingTeam: "A",
    teamAName: "Team A",
    teamBName: "Team B",
    teamAMaxPlayers: 7,
    teamBMaxPlayers: 7,
    strikerName: "Virat",
    nonStrikerName: "Rohit",
    bowlerName: "Bumrah",
    players: [
      { name: "Virat", team: "A" },
      { name: "Bumrah", team: "B" },
    ],
    updatedByUid: HOST_UID,
    updatedByName: "Alice",
    version: 1,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated users cannot read, list, or create rooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("rooms").doc(ROOM_CODE).get());
  await assertFails(unauthDb.collection("rooms").get());
  await assertFails(unauthDb.collection("rooms").doc(ROOM_CODE).set(validRoomPayload()));
});

test("Host can create, update, list own rooms, and reject invalid payloads", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();

  // Valid create
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_CODE).set(validRoomPayload()));

  // Filtered list matches rules
  await assertSucceeds(
    hostDb.collection("rooms").where("memberUids", "array-contains", HOST_UID).get()
  );

  // Unfiltered list must fail
  await assertFails(hostDb.collection("rooms").get());

  // Valid host update (score + openScoring toggle)
  await assertSucceeds(
    hostDb.collection("rooms").doc(ROOM_CODE).update({
      deliveries: [
        { e: "FOUR", r: 4, s: "Virat", ns: "Rohit", b: "Bumrah", out: "" },
        { e: "SIX", r: 6, s: "Virat", ns: "Rohit", b: "Bumrah", out: "" },
      ],
      openScoring: true,
      version: 2,
      updatedByUid: HOST_UID,
      updatedByName: "Alice",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid 2nd-innings unified VS update
  await assertSucceeds(
    hostDb.collection("rooms").doc(ROOM_CODE).update({
      inningsNumber: 2,
      battingTeam: "B",
      targetRuns: 11,
      deliveries: [
        { e: "RUN_2", r: 2, s: "Bumrah", ns: "Gill", b: "Virat", out: "" },
      ],
      firstInnings: {
        teamId: "A",
        teamName: "Team A",
        bowlingTeamName: "Team B",
        deliveries: [
          { e: "FOUR", r: 4, s: "Virat", ns: "Rohit", b: "Bumrah", out: "" },
          { e: "SIX", r: 6, s: "Virat", ns: "Rohit", b: "Bumrah", out: "" },
        ],
      },
      version: 3,
      updatedByUid: HOST_UID,
      updatedByName: "Alice",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Invalid inningsNumber rejected
  await assertFails(
    hostDb.collection("rooms").doc(ROOM_CODE).update({
      inningsNumber: 3,
      version: 4,
      updatedByUid: HOST_UID,
      updatedByName: "Alice",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Malformed firstInnings rejected (extra ghost key)
  await assertFails(
    hostDb.collection("rooms").doc(ROOM_CODE).update({
      firstInnings: {
        teamId: "A",
        teamName: "Team A",
        bowlingTeamName: "Team B",
        deliveries: [],
        hacked: true,
      },
      version: 4,
      updatedByUid: HOST_UID,
      updatedByName: "Alice",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Ghost field injection fails
  await assertFails(
    hostDb.collection("rooms").doc("ZX99YY").set(validRoomPayload({ ghostField: true }))
  );

  // Invalid room code rejected
  await assertFails(
    hostDb.collection("rooms").doc("bad_code_!@#").set(validRoomPayload())
  );

  // Future timestamp rejected
  await assertFails(
    hostDb.collection("rooms").doc("FT11AA").set(
      validRoomPayload({ createdAt: new Date(Date.now() + 120000), updatedAt: new Date(Date.now() + 120000) })
    )
  );
});

test("Viewer can get room by code, join/leave memberUids, cannot score unless permitted", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const bobDb = testEnv.authenticatedContext(PLAYER_UID).firestore();
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_CODE).set(validRoomPayload()));

  // Get by exact room code succeeds
  await assertSucceeds(bobDb.collection("rooms").doc(ROOM_CODE).get());

  // Bob joins memberUids only
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [HOST_UID, PLAYER_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob creates member doc with canScore: false
  const now = new Date(Date.now() - 500);
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("members").doc(PLAYER_UID).set({
      displayName: "Bob",
      hostUid: HOST_UID,
      canScore: false,
      joinedAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot self-promote to canScore: true
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("members").doc(PLAYER_UID).update({
      canScore: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Bob cannot score when openScoring=false and not in controllerUids
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      deliveries: [],
      version: 2,
      updatedByUid: PLAYER_UID,
      updatedByName: "Bob",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Host grants Bob scoring permission
  await assertSucceeds(
    hostDb.collection("rooms").doc(ROOM_CODE).update({
      controllerUids: [HOST_UID, PLAYER_UID],
      updatedByUid: HOST_UID,
      updatedByName: "Alice",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(
    hostDb.collection("rooms").doc(ROOM_CODE).collection("members").doc(PLAYER_UID).update({
      canScore: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Now Bob can update match state
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      deliveries: [
        { e: "FOUR", r: 4, s: "Virat", ns: "Rohit", b: "Bumrah", out: "" },
        { e: "RUN_1", r: 1, s: "Virat", ns: "Rohit", b: "Bumrah", out: "" },
      ],
      version: 3,
      updatedByUid: PLAYER_UID,
      updatedByName: "Bob",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Bob STILL cannot hijack host-only fields (openScoring / controllerUids / active)
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      openScoring: true,
      updatedByUid: PLAYER_UID,
      updatedByName: "Bob",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Host can list members; outsider cannot
  const eveDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertSucceeds(
    hostDb.collection("rooms").doc(ROOM_CODE).collection("members").where("hostUid", "==", HOST_UID).get()
  );
  await assertFails(
    eveDb.collection("rooms").doc(ROOM_CODE).collection("members").where("hostUid", "==", HOST_UID).get()
  );

  // Bob leaves memberUids
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [HOST_UID],
      updatedAt: new Date(Date.now() - 50),
    })
  );
});

test("Open scoring allows any signed-in player to score while host remains protected", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const bobDb = testEnv.authenticatedContext(PLAYER_UID).firestore();
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_CODE).set(validRoomPayload({ openScoring: true })));

  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      deliveries: [{ e: "SIX", r: 6, s: "Virat", ns: "Rohit", b: "Bumrah", out: "" }],
      version: 2,
      updatedByUid: PLAYER_UID,
      updatedByName: "Bob",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Even with openScoring, non-host cannot delete room
  await assertFails(bobDb.collection("rooms").doc(ROOM_CODE).delete());
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_CODE).delete());
});
