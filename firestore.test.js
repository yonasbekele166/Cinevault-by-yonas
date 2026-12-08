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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated users cannot read or write watchlist or continue_watching", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("continue_watching").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchlist")
      .doc("movie_550")
      .set({
        userId: ALICE_UID,
        tmdbId: 550,
        mediaType: "movie",
        title: "Fight Club",
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Owner can create, list, update, and delete watchlist item matching Kotlin schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const docRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("watchlist")
    .doc("movie_550");

  await assertSucceeds(
    docRef.set({
      userId: ALICE_UID,
      tmdbId: 550,
      mediaType: "movie",
      title: "Fight Club",
      posterPath: "/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
      backdropPath: "/hZkgoQYus5vegHoetLkCJzb17zJ.jpg",
      voteAverage: 8.4,
      releaseYear: "1999",
      overview: "A ticking-time-bomb insomniac...",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );

  await assertSucceeds(
    docRef.update({
      voteAverage: 8.5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchlist")
      .doc("movie_551")
      .set({
        id: "movie_551",
        userId: ALICE_UID,
        tmdbId: 551,
        mediaType: "movie",
        title: "Ghost ID",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject immutable createdAt overwrite
  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(docRef.delete());
});

test("Owner can create and partially update continue_watching progress and preferred server", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const docRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("continue_watching")
    .doc("tv_1399");

  await assertSucceeds(
    docRef.set({
      userId: ALICE_UID,
      tmdbId: 1399,
      imdbId: "tt0944947",
      mediaType: "tv",
      title: "Game of Thrones",
      posterPath: "/1XS1oqL89opfnbLl8WnZY1O1uJx.jpg",
      backdropPath: "/suopoADq0k8YZr4dQXcU6pToj6s.jpg",
      seasonNumber: 1,
      episodeNumber: 2,
      episodeTitle: "The Kingsroad",
      preferredServerId: "vidlink",
      progressSeconds: 120,
      durationSeconds: 3300,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    docRef.update({
      episodeNumber: 3,
      episodeTitle: "Lord Snow",
      preferredServerId: "vidfast",
      progressSeconds: 45,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    docRef.update({
      progressSeconds: 90,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user reads and writes are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("watchlist")
      .doc("movie_550")
      .set({
        userId: BOB_UID,
        tmdbId: 550,
        mediaType: "movie",
        title: "Fight Club",
        createdAt: new Date(Date.now() - 5000),
        updatedAt: new Date(Date.now() - 5000),
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("watchlist").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("watchlist")
      .doc("movie_550")
      .delete()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("continue_watching")
      .doc("movie_550")
      .set({
        userId: ALICE_UID,
        tmdbId: 550,
        mediaType: "movie",
        title: "Spoof",
        seasonNumber: 0,
        episodeNumber: 0,
        preferredServerId: "vidlink",
        progressSeconds: 0,
        durationSeconds: 7200,
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});
