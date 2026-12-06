const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DONOR_UID = "donor_alice";
const VOLUNTEER_UID = "volunteer_bob";
const STRANGER_UID = "stranger_eve";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validDonationPayload(overrides = {}) {
  const now = Date.now();
  return {
    donorId: DONOR_UID,
    donorName: "Alice Community Kitchen",
    title: "Fresh Vegetable Biryani & Raita",
    description: "Packed in 12 insulated meal boxes, ready for pickup.",
    foodType: "VEG",
    servingsCount: 12,
    expiresAt: new Date(now + 3600 * 1000 * 4),
    pickupAddress: "420 Market St, San Francisco",
    pickupLatitude: 37.7749,
    pickupLongitude: -122.4194,
    status: "AVAILABLE",
    createdAt: new Date(now - 1000),
    updatedAt: new Date(now - 1000),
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

test("Unauthenticated user cannot read or write donations or profiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("donations").where("status", "==", "AVAILABLE").get());
  await assertFails(unauthDb.collection("donations").doc("don_1").set(validDonationPayload()));
  await assertFails(unauthDb.collection("users").doc(DONOR_UID).get());
});

test("Authenticated donor can create valid donation and list AVAILABLE donations", async () => {
  const donorDb = testEnv.authenticatedContext(DONOR_UID).firestore();
  await assertSucceeds(
    donorDb.collection("donations").doc("don_1").set(validDonationPayload())
  );

  // Scoped queries matching Kotlin repository
  await assertSucceeds(
    donorDb.collection("donations").where("status", "==", "AVAILABLE").get()
  );
  await assertSucceeds(
    donorDb.collection("donations").where("donorId", "==", DONOR_UID).get()
  );

  // Unfiltered list must be denied
  await assertFails(donorDb.collection("donations").get());

  // Reject ghost `id` field or forged donorId
  await assertFails(
    donorDb.collection("donations").doc("don_2").set(validDonationPayload({ id: "don_2" }))
  );
  await assertFails(
    donorDb.collection("donations").doc("don_3").set(validDonationPayload({ donorId: STRANGER_UID }))
  );
});

test("Volunteer can atomically claim AVAILABLE donation, verify OTP pickup, and mark delivered", async () => {
  const donorDb = testEnv.authenticatedContext(DONOR_UID).firestore();
  const volunteerDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  await assertSucceeds(
    donorDb.collection("donations").doc("don_flow").set(validDonationPayload())
  );

  // Volunteer claims donation with 4-digit OTP
  await assertSucceeds(
    volunteerDb.collection("donations").doc("don_flow").update({
      status: "CLAIMED",
      claimedBy: VOLUNTEER_UID,
      pickupOtp: "4829",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Stranger cannot claim already CLAIMED donation or read it
  await assertFails(strangerDb.collection("donations").doc("don_flow").get());
  await assertFails(
    strangerDb.collection("donations").doc("don_flow").update({
      status: "CLAIMED",
      claimedBy: STRANGER_UID,
      pickupOtp: "1111",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Stranger cannot verify pickup
  await assertFails(
    strangerDb.collection("donations").doc("don_flow").update({
      status: "PICKED_UP",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Volunteer verifies pickup (CLAIMED -> PICKED_UP)
  await assertSucceeds(
    volunteerDb.collection("donations").doc("don_flow").update({
      status: "PICKED_UP",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Volunteer marks delivered (PICKED_UP -> DELIVERED)
  await assertSucceeds(
    volunteerDb.collection("donations").doc("don_flow").update({
      status: "DELIVERED",
      deliveredAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Terminal state lock: DELIVERED cannot be mutated
  await assertFails(
    donorDb.collection("donations").doc("don_flow").update({
      status: "AVAILABLE",
      updatedAt: new Date(Date.now() - 50),
    })
  );
  await assertFails(donorDb.collection("donations").doc("don_flow").delete());
});

test("User profile isolation prevents cross-user read and write", async () => {
  const aliceDb = testEnv.authenticatedContext(DONOR_UID).firestore();
  const bobDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(DONOR_UID).set({
      userId: DONOR_UID,
      displayName: "Alice",
      preferredRadiusKm: 10,
      preferredRole: "BOTH",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(bobDb.collection("users").doc(DONOR_UID).get());
  await assertFails(
    bobDb.collection("users").doc(DONOR_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
