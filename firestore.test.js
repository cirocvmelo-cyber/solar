const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CIRO_UID = "ciro_uid_001";
const JOAO_UID = "joao_uid_002";
const INTRUDER_UID = "intruder_999";
const JOAO_EMAIL = "joao@example.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function sampleUnit() {
  return {
    unitKey: "CHA_GRANDE",
    displayName: "Chã Grande — Sítio",
    ucFormatted: "695.351.014-30",
    ucMicrogen: "000069535101430",
    clientCode: "7069654244",
    address: "Sítio Tipim, 230, Rural/Santa Luzia, Chã Grande/PE, 55636-000",
    tariffClass: "B2 Rural - Agropecuária Rural",
    supplyType: "Conv. Monômia - Trifásico (mínimo 100 kWh)",
    currentMeter: "5260388411",
    quotaPercent: 10,
    avgReadingDay: 9,
    financialRole: "Abater 50%/50% nas cotas mensais"
  };
}

function sampleWorkspace(ownerUid, memberUids, allowedEmails, ts) {
  return {
    ownerUid,
    memberUids,
    allowedEmails,
    partnerCiroName: "Ciro",
    partnerJoaoName: "João",
    investedAmountBrl: 0,
    amortizationScope: "BV_ONLY",
    siteMaintenanceQuotaBrl: 0,
    units: [sampleUnit()],
    createdAt: ts,
    updatedAt: ts
  };
}

function sampleCycle(ownerUid, memberUids, allowedEmails, ts) {
  return {
    ownerUid,
    memberUids,
    allowedEmails,
    referenceMonth: "12/2026",
    sortKey: "2026-12",
    status: "FECHADO",
    transferPaid: false,
    totalInjectedKwh: 1333.0,
    bills: {
      CHA_GRANDE: {
        compensatedKwh: 475.05,
        tusdGdiiValueBrl: 100.11,
        provisioned: false
      }
    },
    auditNote: "Diferença de R$ 2,13 entre Ap-702 e Ap-42 devido ao reajuste de 11/11/2026.",
    createdAt: ts,
    updatedAt: ts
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write workspaces or cycles", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(db.collection("workspaces").doc("solar_ciro").get());
  await assertFails(db.collection("workspaces").doc("solar_ciro").set(sampleWorkspace(CIRO_UID, [CIRO_UID], [], ts)));
  await assertFails(db.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2026-12").get());
});

test("Owner creates workspace, seeds 12/2026 cycle, queries aligned with rules, and updates partially", async () => {
  const ciroDb = testEnv.authenticatedContext(CIRO_UID, { email: "ciro@example.com", email_verified: true }).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    ciroDb.collection("workspaces").doc("solar_ciro").set(sampleWorkspace(CIRO_UID, [CIRO_UID], [JOAO_EMAIL], ts))
  );

  await assertSucceeds(
    ciroDb.collection("workspaces").where("memberUids", "array-contains", CIRO_UID).get()
  );

  // Unfiltered list must fail
  await assertFails(ciroDb.collection("workspaces").get());

  // Seed cycle without @DocumentId id
  await assertSucceeds(
    ciroDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2026-12")
      .set(sampleCycle(CIRO_UID, [CIRO_UID], [JOAO_EMAIL], ts))
  );

  // Aligned list query succeeds
  await assertSucceeds(
    ciroDb.collection("workspaces").doc("solar_ciro").collection("cycles")
      .where("memberUids", "array-contains", CIRO_UID).get()
  );

  // Partial update on payment status succeeds
  await assertSucceeds(
    ciroDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2026-12").update({
      transferPaid: true,
      updatedAt: new Date(Date.now() - 1000)
    })
  );

  // Immutable field tamper fails
  await assertFails(
    ciroDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2026-12").update({
      ownerUid: INTRUDER_UID,
      updatedAt: new Date(Date.now() - 500)
    })
  );

  // Shadow extra field fails on create
  await assertFails(
    ciroDb.collection("workspaces").doc("solar_shadow").set({
      ...sampleWorkspace(CIRO_UID, [CIRO_UID], [], ts),
      id: "solar_shadow"
    })
  );

  // Future timestamp fails
  await assertFails(
    ciroDb.collection("workspaces").doc("solar_future").set(
      sampleWorkspace(CIRO_UID, [CIRO_UID], [], new Date(Date.now() + 60000))
    )
  );
});

test("Invited verified partner joins workspace and reads/updates cycles; unverified email and intruder are blocked", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("workspaces").doc("solar_ciro").set(sampleWorkspace(CIRO_UID, [CIRO_UID], [JOAO_EMAIL], ts));
    await db.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2026-12")
      .set(sampleCycle(CIRO_UID, [CIRO_UID], [JOAO_EMAIL], ts));
  });

  // Unverified email spoofing attempt fails
  const spoofDb = testEnv.authenticatedContext(INTRUDER_UID, { email: JOAO_EMAIL, email_verified: false }).firestore();
  await assertFails(spoofDb.collection("workspaces").doc("solar_ciro").get());

  // Intruder fails
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID, { email: "evil@example.com", email_verified: true }).firestore();
  await assertFails(intruderDb.collection("workspaces").doc("solar_ciro").get());
  await assertFails(intruderDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2026-12").get());

  // Verified João finds workspace via allowedEmails and joins
  const joaoDb = testEnv.authenticatedContext(JOAO_UID, { email: JOAO_EMAIL, email_verified: true }).firestore();
  await assertSucceeds(
    joaoDb.collection("workspaces").where("allowedEmails", "array-contains", JOAO_EMAIL).get()
  );
  await assertSucceeds(
    joaoDb.collection("workspaces").doc("solar_ciro").update({
      memberUids: [CIRO_UID, JOAO_UID],
      updatedAt: new Date(Date.now() - 1000)
    })
  );
  await assertSucceeds(
    joaoDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2026-12").get()
  );
  // João can check existence of a new cycle before creating it
  await assertSucceeds(
    joaoDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2027-01").get()
  );
  // Intruder cannot probe non-existent cycle or inject a cycle under Ciro's workspace
  await assertFails(
    intruderDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2027-01").get()
  );
  await assertFails(
    intruderDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2027-01")
      .set(sampleCycle(INTRUDER_UID, [INTRUDER_UID], [], ts))
  );
  // João cannot delete workspace (only owner)
  await assertFails(joaoDb.collection("workspaces").doc("solar_ciro").delete());
});

test("Owner checks non-existent cycle before creating it (SolarRepository.saveCycle flow)", async () => {
  const ciroDb = testEnv.authenticatedContext(CIRO_UID, { email: "ciro@example.com", email_verified: true }).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    ciroDb.collection("workspaces").doc("solar_ciro").set(sampleWorkspace(CIRO_UID, [CIRO_UID], [], ts))
  );

  // Mirrors SolarRepository.saveCycle: get() on non-existent doc first, then set()
  const missingSnap = await assertSucceeds(
    ciroDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2027-01").get()
  );
  if (missingSnap.exists) {
    throw new Error("Expected 2027-01 cycle to not exist yet");
  }

  await assertSucceeds(
    ciroDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2027-01").set({
      ...sampleCycle(CIRO_UID, [CIRO_UID], [], ts),
      referenceMonth: "01/2027",
      sortKey: "2027-01",
      status: "PARCIAL",
      totalInjectedKwh: 0
    })
  );

  // Subsequent save mirrors get() on existing doc -> update()
  const existingSnap = await assertSucceeds(
    ciroDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2027-01").get()
  );
  if (!existingSnap.exists) {
    throw new Error("Expected 2027-01 cycle to exist after set");
  }
  await assertSucceeds(
    ciroDb.collection("workspaces").doc("solar_ciro").collection("cycles").doc("2027-01").update({
      status: "FECHADO",
      totalInjectedKwh: 1200,
      updatedAt: new Date(Date.now() - 1000)
    })
  );
});
