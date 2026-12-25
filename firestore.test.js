const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_muse_owner";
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

test("Unauthenticated users cannot read or write any MuseHub collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("muse_accounts").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("muse_accounts").doc("acc_1").set({
      displayName: "Muse Alpha",
      handle: "@muse_alpha",
      role: "Strategist",
      avatarAccent: "CYAN",
      systemPrompt: "Bantu riset.",
      accountIdentifier: "alpha@example.com",
      proxyNodeId: "",
      autoRotateVpn: true,
      status: "ONLINE",
      lastLatencyMs: 42,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can CRUD muse_accounts with valid Kotlin payload and partial updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("muse_accounts").doc("acc_alpha");

  await assertSucceeds(
    ref.set({
      displayName: "Muse Alpha",
      handle: "@muse_alpha",
      role: "Strategist",
      avatarAccent: "CYAN",
      systemPrompt: "Analisis pasar Eropa.",
      accountIdentifier: "alpha@muse.local",
      proxyNodeId: "node_sg_1",
      autoRotateVpn: true,
      status: "ONLINE",
      lastLatencyMs: 48,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List works even without resource.data filter
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("muse_accounts").get());

  // Partial update preserves createdAt and supports routingMode + easy login fields
  await assertSucceeds(
    ref.update({
      routingMode: "DIRECT",
      loginMethod: "DIRECT_MUSE",
      loginUrl: "https://workspace.example.com",
      sessionActive: true,
      lastLoginAt: updated,
      status: "ONLINE",
      lastLatencyMs: 0,
      updatedAt: updated,
    })
  );

  // Reject invalid routingMode enum
  await assertFails(ref.update({ routingMode: "INVALID_MODE", updatedAt: updated }));

  // Reject mutating createdAt
  await assertFails(ref.update({ createdAt: updated, updatedAt: updated }));

  // Reject extra ghost field (id / isAdmin)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("muse_accounts").doc("acc_ghost").set({
      id: "acc_ghost",
      displayName: "Ghost",
      handle: "@ghost",
      role: "Tester",
      avatarAccent: "CYAN",
      systemPrompt: "",
      accountIdentifier: "",
      proxyNodeId: "",
      autoRotateVpn: false,
      status: "IDLE",
      lastLatencyMs: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user access to proxy_nodes, agent_messages, channel_configs, brief_logs is denied", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("proxy_nodes").doc("node_sg_1").set({
      label: "SG Edge-01",
      countryCode: "SG",
      regionName: "Singapura",
      protocol: "SSH_SOCKS5",
      host: "sg1.example.com",
      port: 22,
      username: "muse",
      authMode: "KEY",
      enabled: true,
      autoFailover: true,
      lastStatus: "UNTESTED",
      lastLatencyMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("proxy_nodes").doc("node_sg_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("proxy_nodes").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("channel_configs").doc("telegram").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("brief_logs").get());
});

test("Owner can write proxy_nodes, agent_messages, channel_configs, and brief_logs with strict bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const future = new Date(Date.now() + 60000);

  // Invalid port rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("proxy_nodes").doc("bad_node").set({
      label: "Bad",
      countryCode: "SG",
      regionName: "Singapura",
      protocol: "SSH_SOCKS5",
      host: "bad.example.com",
      port: 99999,
      username: "",
      authMode: "KEY",
      enabled: true,
      autoFailover: false,
      lastStatus: "UNTESTED",
      lastLatencyMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("agent_messages").doc("msg_future").set({
      senderAccountId: "acc_1",
      senderName: "Muse A",
      senderRole: "Lead",
      receiverAccountId: "acc_2",
      receiverName: "Muse B",
      channelTopic: "Launch",
      content: "Test future",
      messageType: "USER_BRIEF",
      proxyLabel: "SG Edge",
      createdAt: future,
      updatedAt: future,
    })
  );

  // Valid agent_message
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("agent_messages").doc("msg_1").set({
      senderAccountId: "acc_1",
      senderName: "Muse Alpha",
      senderRole: "Strategist",
      receiverAccountId: "acc_2",
      receiverName: "Muse Beta",
      channelTopic: "Kampanye Q1",
      content: "Tolong rangkum poin utama untuk dikirim ke Telegram.",
      messageType: "USER_BRIEF",
      proxyLabel: "SG Edge-01",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid channel_config for telegram and whatsapp; invalid doc id rejected
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("channel_configs").doc("telegram").set({
      channelType: "TELEGRAM",
      enabled: true,
      botToken: "123456:ABC-DEF",
      chatId: "@muse_channel",
      whatsappPhone: "",
      webhookUrl: "",
      defaultPrefix: "[MuseHub Brief]",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("channel_configs").doc("discord").set({
      channelType: "TELEGRAM",
      enabled: false,
      botToken: "",
      chatId: "",
      whatsappPhone: "",
      webhookUrl: "",
      defaultPrefix: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid brief_log
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("brief_logs").doc("brief_1").set({
      title: "Ringkasan Kampanye Q1",
      body: "1. Fokus kanal Eropa\n2. Jalankan brief harian",
      channel: "TELEGRAM",
      target: "@muse_channel",
      sourceAccountName: "Muse Alpha -> Muse Beta",
      tone: "Eksekutif",
      deliveryStatus: "SENT",
      statusNote: "HTTP 200 OK",
      createdAt: now,
      updatedAt: now,
    })
  );
});
