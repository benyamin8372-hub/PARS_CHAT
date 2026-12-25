import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import request from "supertest";

process.env.NODE_ENV = "test";
process.env.PORT = "8080";
process.env.DATABASE_URL =
  process.env.DATABASE_URL ?? "postgresql://postgres:postgres@127.0.0.1:5432/pars_call_test";
process.env.DATABASE_SSL = "false";
process.env.PARS_CALL_JWT_SECRET = "test-only-secret-that-is-long-enough-for-hs256";
process.env.PARS_CALL_JWT_ISSUER = "pars-call-test";
process.env.LIVEKIT_URL = "wss://test.livekit.invalid";
process.env.LIVEKIT_API_KEY = "test-api-key";
process.env.LIVEKIT_API_SECRET = "test-livekit-secret-long-enough-for-tests";
process.env.CLOUDFLARE_ACCOUNT_ID = "test-account";
process.env.CLOUDFLARE_EMAIL_API_TOKEN = "test-email-token";
process.env.EMAIL_FROM = "notifications@example.invalid";

type CapturedEmail = {
  to: string;
  subject: string;
  text: string;
};

const sentEmails: CapturedEmail[] = [];
const originalFetch = globalThis.fetch;

globalThis.fetch = (async (_input: Parameters<typeof fetch>[0], init?: RequestInit) => {
  const payload = JSON.parse(String(init?.body ?? "{}")) as CapturedEmail;
  sentEmails.push(payload);
  return new Response(
    JSON.stringify({ success: true, result: { delivered: [payload.to] } }),
    { status: 200, headers: { "content-type": "application/json" } },
  );
}) as typeof fetch;

const { app, pool, initializeDatabase } = await import("./server.js");
const api = request(app);

function codeFromLastEmail(): string {
  const email = sentEmails.at(-1);
  assert.ok(email, "Expected an email to be sent");
  const match = email.text.match(/:\n([A-Za-z0-9_-]{32,})\n/);
  assert.ok(match, "Expected a one-time code in the transactional email");
  return match[1]!;
}

async function registerAndVerify(username: string, email: string, password: string) {
  const registration = await api.post("/api/auth/register").send({ username, email, password });
  assert.equal(registration.status, 201, registration.text);
  assert.equal(registration.body.verificationRequired, true);

  const code = codeFromLastEmail();
  const verification = await api.post("/api/auth/email/verify").send({ token: code });
  assert.equal(verification.status, 200, verification.text);

  const login = await api.post("/api/auth/login").send({ username, password });
  assert.equal(login.status, 200, login.text);
  assert.ok(login.body.accessToken);
  return login.body.accessToken as string;
}

before(async () => {
  await initializeDatabase();
  await pool.query(
    "TRUNCATE TABLE call_reports, user_blocks, call_invitations, password_reset_tokens, email_verification_tokens, users RESTART IDENTITY CASCADE",
  );
});

after(async () => {
  globalThis.fetch = originalFetch;
  await pool.end();
});

test("health endpoint verifies database readiness", async () => {
  const health = await api.get("/health");
  assert.equal(health.status, 200, health.text);
  assert.equal(health.body.ok, true);
  assert.equal(health.body.database, "ok");
});

test("registration, verification, password recovery, call permissions and safety controls work end-to-end", async () => {
  const alicePassword = "alice-secure-passphrase";
  const bobPassword = "bob-secure-passphrase";

  const aliceRegister = await api
    .post("/api/auth/register")
    .send({ username: "Alice_2026", email: "Alice@example.com", password: alicePassword });
  assert.equal(aliceRegister.status, 201, aliceRegister.text);

  const unverifiedLogin = await api
    .post("/api/auth/login")
    .send({ username: "alice_2026", password: alicePassword });
  assert.equal(unverifiedLogin.status, 403);
  assert.equal(unverifiedLogin.body.code, "EMAIL_NOT_VERIFIED");

  const aliceVerify = await api
    .post("/api/auth/email/verify")
    .send({ token: codeFromLastEmail() });
  assert.equal(aliceVerify.status, 200, aliceVerify.text);

  const duplicateUsername = await api.post("/api/auth/register").send({
    username: "ALICE_2026",
    email: "another@example.com",
    password: "another-secure-passphrase",
  });
  assert.equal(duplicateUsername.status, 409);
  assert.equal(duplicateUsername.body.code, "USERNAME_TAKEN");

  const aliceLogin = await api
    .post("/api/auth/login")
    .send({ username: "ALICE_2026", password: alicePassword });
  assert.equal(aliceLogin.status, 200, aliceLogin.text);
  const aliceToken = aliceLogin.body.accessToken as string;

  const bobToken = await registerAndVerify("Bob_2026", "bob@example.com", bobPassword);
  const carolToken = await registerAndVerify(
    "Carol_2026",
    "carol@example.com",
    "carol-secure-passphrase",
  );

  const invitation = await api
    .post("/api/calls/invitations")
    .set("Authorization", `Bearer ${aliceToken}`)
    .send({ recipientUsername: "BOB_2026" });
  assert.equal(invitation.status, 201, invitation.text);
  assert.equal(invitation.body.status, "pending");
  const invitationId = invitation.body.id as string;
  const roomName = invitation.body.roomName as string;

  const unauthorizedRoomToken = await api
    .post("/api/calls/token")
    .set("Authorization", `Bearer ${aliceToken}`)
    .send({ roomName, displayName: "Alice" });
  assert.equal(unauthorizedRoomToken.status, 403);

  const incoming = await api
    .get("/api/calls/invitations/incoming")
    .set("Authorization", `Bearer ${bobToken}`);
  assert.equal(incoming.status, 200);
  assert.equal(incoming.body.invitations.length, 1);
  assert.equal(incoming.body.invitations[0].callerUsername, "alice_2026");

  const acceptResults = await Promise.all([
    api
      .post(`/api/calls/invitations/${invitationId}/accept`)
      .set("Authorization", `Bearer ${bobToken}`)
      .send({}),
    api
      .post(`/api/calls/invitations/${invitationId}/accept`)
      .set("Authorization", `Bearer ${bobToken}`)
      .send({}),
  ]);
  assert.deepEqual(
    acceptResults.map((result) => result.status).sort((a, b) => a - b),
    [200, 404],
  );
  const accept = acceptResults.find((result) => result.status === 200);
  assert.ok(accept);
  assert.equal(accept.body.roomName, roomName);

  const heartbeat = await api
    .post(`/api/calls/invitations/${invitationId}/heartbeat`)
    .set("Authorization", `Bearer ${aliceToken}`)
    .send({});
  assert.equal(heartbeat.status, 200, heartbeat.text);
  assert.equal(heartbeat.body.active, true);

  const outsiderHeartbeat = await api
    .post(`/api/calls/invitations/${invitationId}/heartbeat`)
    .set("Authorization", `Bearer ${carolToken}`)
    .send({});
  assert.equal(outsiderHeartbeat.status, 404);

  const aliceRoomToken = await api
    .post("/api/calls/token")
    .set("Authorization", `Bearer ${aliceToken}`)
    .send({ roomName, displayName: "Alice" });
  assert.equal(aliceRoomToken.status, 201, aliceRoomToken.text);
  assert.equal(aliceRoomToken.body.serverUrl, process.env.LIVEKIT_URL);
  assert.ok(aliceRoomToken.body.token);

  const bobRoomToken = await api
    .post("/api/calls/token")
    .set("Authorization", `Bearer ${bobToken}`)
    .send({ roomName, displayName: "Bob" });
  assert.equal(bobRoomToken.status, 201, bobRoomToken.text);

  const report = await api
    .post("/api/users/report")
    .set("Authorization", `Bearer ${aliceToken}`)
    .send({
      username: "bob_2026",
      invitationId,
      reason: "spam",
      details: "Test report for the integration test.",
    });
  assert.equal(report.status, 201, report.text);

  const end = await api
    .post(`/api/calls/invitations/${invitationId}/end`)
    .set("Authorization", `Bearer ${bobToken}`)
    .send({});
  assert.equal(end.status, 200, end.text);

  const history = await api
    .get("/api/calls/history")
    .set("Authorization", `Bearer ${aliceToken}`);
  assert.equal(history.status, 200);
  assert.equal(history.body.calls[0].status, "ended");

  const block = await api
    .post("/api/users/blocks")
    .set("Authorization", `Bearer ${aliceToken}`)
    .send({ username: "bob_2026" });
  assert.equal(block.status, 200, block.text);

  const blockedInvite = await api
    .post("/api/calls/invitations")
    .set("Authorization", `Bearer ${aliceToken}`)
    .send({ recipientUsername: "bob_2026" });
  assert.equal(blockedInvite.status, 403);

  const blocks = await api
    .get("/api/users/blocks")
    .set("Authorization", `Bearer ${aliceToken}`);
  assert.equal(blocks.status, 200);
  assert.equal(blocks.body.blockedUsers[0].username, "bob_2026");

  const unblock = await api
    .delete("/api/users/blocks/bob_2026")
    .set("Authorization", `Bearer ${aliceToken}`);
  assert.equal(unblock.status, 200, unblock.text);

  const [aliceOutgoing, bobOutgoing] = await Promise.all([
    api
      .post("/api/calls/invitations")
      .set("Authorization", `Bearer ${aliceToken}`)
      .send({ recipientUsername: "bob_2026" }),
    api
      .post("/api/calls/invitations")
      .set("Authorization", `Bearer ${bobToken}`)
      .send({ recipientUsername: "alice_2026" }),
  ]);
  assert.deepEqual(
    [aliceOutgoing.status, bobOutgoing.status].sort((a, b) => a - b),
    [201, 409],
  );
  const winningInvite = aliceOutgoing.status === 201 ? aliceOutgoing : bobOutgoing;
  const winningToken = aliceOutgoing.status === 201 ? aliceToken : bobToken;
  const cancel = await api
    .post(`/api/calls/invitations/${winningInvite.body.id}/cancel`)
    .set("Authorization", `Bearer ${winningToken}`)
    .send({});
  assert.equal(cancel.status, 200, cancel.text);

  const forgot = await api
    .post("/api/auth/password/forgot")
    .send({ email: "ALICE@EXAMPLE.COM" });
  assert.equal(forgot.status, 200);
  const resetCode = codeFromLastEmail();

  const newPassword = "alice-new-secure-passphrase";
  const reset = await api
    .post("/api/auth/password/reset")
    .send({ token: resetCode, password: newPassword });
  assert.equal(reset.status, 200, reset.text);

  const oldSession = await api
    .get("/api/auth/me")
    .set("Authorization", `Bearer ${aliceToken}`);
  assert.equal(oldSession.status, 401);

  const oldPasswordLogin = await api
    .post("/api/auth/login")
    .send({ username: "alice_2026", password: alicePassword });
  assert.equal(oldPasswordLogin.status, 401);

  const newPasswordLogin = await api
    .post("/api/auth/login")
    .send({ username: "alice_2026", password: newPassword });
  assert.equal(newPasswordLogin.status, 200, newPasswordLogin.text);

  const reusedResetCode = await api
    .post("/api/auth/password/reset")
    .send({ token: resetCode, password: "alice-another-secure-passphrase" });
  assert.equal(reusedResetCode.status, 400);
});
