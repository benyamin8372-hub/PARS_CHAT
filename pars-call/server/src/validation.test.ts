import assert from "node:assert/strict";
import test from "node:test";
import {
  blockUserSchema,
  emailSchema,
  invitationSchema,
  loginSchema,
  registerSchema,
  reportUserSchema,
  resetPasswordSchema,
  usernameSchema,
  verifyEmailSchema,
} from "./validation.js";

test("usernames are trimmed and normalized case-insensitively", () => {
  assert.equal(usernameSchema.parse("  BenYamin_837  "), "benyamin_837");
  assert.equal(usernameSchema.parse("BENYAMIN"), usernameSchema.parse("benyamin"));
});

test("username accepts only 4–20 ASCII letters, numbers and underscores", () => {
  for (const invalid of ["abc", "a".repeat(21), "name-1", "نام_کاربر", "two words", ""]) {
    assert.equal(usernameSchema.safeParse(invalid).success, false, invalid);
  }
  assert.equal(usernameSchema.safeParse("user_2026").success, true);
});

test("email is normalized and validated", () => {
  assert.equal(emailSchema.parse("  USER@Example.COM "), "user@example.com");
  assert.equal(emailSchema.safeParse("not-an-email").success, false);
});

test("registration and login enforce password and identity requirements", () => {
  assert.equal(
    registerSchema.safeParse({
      username: "Benyamin",
      email: "b@example.com",
      password: "a-secure-passphrase",
    }).success,
    true,
  );
  assert.equal(
    registerSchema.safeParse({
      username: "Benyamin",
      email: "b@example.com",
      password: "short",
    }).success,
    false,
  );
  assert.equal(
    loginSchema.safeParse({ username: "Benyamin", password: "x" }).success,
    true,
  );
});

test("email and reset codes must be bounded and reset passwords must be strong", () => {
  assert.equal(verifyEmailSchema.safeParse({ token: "A".repeat(40) }).success, true);
  assert.equal(verifyEmailSchema.safeParse({ token: "short" }).success, false);
  assert.equal(
    resetPasswordSchema.safeParse({
      token: "A".repeat(40),
      password: "a-new-secure-passphrase",
    }).success,
    true,
  );
  assert.equal(
    resetPasswordSchema.safeParse({ token: "A".repeat(40), password: "weak" }).success,
    false,
  );
});

test("call invitation requires a syntactically valid unique username", () => {
  assert.equal(invitationSchema.parse({ recipientUsername: "Benyamin" }).recipientUsername, "benyamin");
  assert.equal(invitationSchema.safeParse({ recipientUsername: "ab" }).success, false);
});

test("block and abuse-report requests validate their target and reason", () => {
  assert.equal(blockUserSchema.safeParse({ username: "Benyamin_1" }).success, true);
  assert.equal(
    reportUserSchema.safeParse({
      username: "Benyamin_1",
      reason: "harassment",
      details: "Repeated unwanted contact during a call.",
    }).success,
    true,
  );
  assert.equal(
    reportUserSchema.safeParse({
      username: "Benyamin_1",
      reason: "unknown",
      details: "This reason is not supported.",
    }).success,
    false,
  );
});
