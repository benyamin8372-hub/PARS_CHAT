import "dotenv/config";
import {
  createHash,
  randomBytes,
  randomUUID,
  scrypt as scryptCallback,
  timingSafeEqual,
} from "node:crypto";
import cors from "cors";
import express, { type NextFunction, type Request, type Response } from "express";
import { rateLimit } from "express-rate-limit";
import helmet from "helmet";
import nodemailer from "nodemailer";
import { jwtVerify, SignJWT } from "jose";
import { Pool } from "pg";
import { AccessToken, RoomServiceClient } from "livekit-server-sdk";
import { z } from "zod";
import {
  blockUserSchema,
  forgotPasswordSchema,
  invitationIdSchema,
  invitationSchema,
  loginSchema,
  registerSchema,
  resendVerificationSchema,
  reportUserSchema,
  resetPasswordSchema,
  tokenRequestSchema,
  usernameSchema,
  verifyEmailSchema,
} from "./validation.js";

const required = (key: string): string => {
  const value = process.env[key]?.trim();
  if (!value) throw new Error(`Missing required environment variable: ${key}`);
  return value;
};

const livekitUrl = required("LIVEKIT_URL");
const livekitApiKey = required("LIVEKIT_API_KEY");
const livekitApiSecret = required("LIVEKIT_API_SECRET");
const databaseUrl = required("DATABASE_URL");
const authSecretValue = required("PARS_CALL_JWT_SECRET");
if (Buffer.byteLength(authSecretValue, "utf8") < 32) {
  throw new Error("PARS_CALL_JWT_SECRET must contain at least 32 bytes.");
}
const authJwtSecret = new TextEncoder().encode(authSecretValue);
const authIssuer = process.env.PARS_CALL_JWT_ISSUER?.trim() || "pars-call";
const cloudflareAccountId = process.env.CLOUDFLARE_ACCOUNT_ID?.trim();
const cloudflareEmailApiToken = process.env.CLOUDFLARE_EMAIL_API_TOKEN?.trim();
const emailFrom = process.env.EMAIL_FROM?.trim();
const emailFromName = process.env.EMAIL_FROM_NAME?.trim() || "Pars Call";
const port = Number(process.env.PORT ?? 8080);

if (!livekitUrl.startsWith("wss://")) {
  throw new Error("LIVEKIT_URL must use wss:// in production.");
}
if (!Number.isInteger(port) || port < 1 || port > 65535) {
  throw new Error("PORT must be a valid TCP port.");
}

export const pool = new Pool({
  connectionString: databaseUrl,
  max: 10,
  ssl: process.env.DATABASE_SSL === "true" ? { rejectUnauthorized: true } : undefined,
});
const livekitApiUrl = livekitUrl.replace(/^wss:/, "https:").replace(/^ws:/, "http:");
const roomService = new RoomServiceClient(livekitApiUrl, livekitApiKey, livekitApiSecret);

class UnauthorizedError extends Error {}
class EmailServiceUnavailable extends Error {}

type UserRow = {
  id: string;
  username: string;
  email: string;
  password_hash: string;
  email_verified_at?: string | null;
  auth_version: number;
};

type AuthenticatedUser = {
  userId: string;
  username: string;
};

type InvitationRow = {
  id: string;
  room_name: string;
  status: string;
  expires_at: string;
  created_at: string;
  caller_username?: string;
  callee_username?: string;
};

export const app = express();
app.set("trust proxy", 1);
app.disable("x-powered-by");
app.use(helmet());
app.use(express.json({ limit: "16kb" }));

const allowedOrigins = new Set(
  (process.env.CORS_ORIGINS ?? "")
    .split(",")
    .map((origin) => origin.trim())
    .filter(Boolean),
);

app.use(
  cors({
    origin: (origin, callback) => {
      if (!origin || allowedOrigins.has(origin)) return callback(null, true);
      return callback(new Error("Origin is not allowed by CORS."));
    },
  }),
);

const authRateLimit = () =>
  rateLimit({
    windowMs: 15 * 60_000,
    limit: 8,
    standardHeaders: "draft-8",
    legacyHeaders: false,
    message: { error: "Too many authentication attempts. Try again later." },
  });

const tokenRateLimit = rateLimit({
  windowMs: 60_000,
  limit: 20,
  standardHeaders: "draft-8",
  legacyHeaders: false,
  message: { error: "Too many token requests. Try again shortly." },
});

const callRateLimit = rateLimit({
  windowMs: 60_000,
  limit: 120,
  standardHeaders: "draft-8",
  legacyHeaders: false,
  message: { error: "Too many call requests. Try again shortly." },
});

function derivePasswordKey(password: string, salt: Buffer, keyLength: number): Promise<Buffer> {
  return new Promise((resolve, reject) => {
    scryptCallback(
      password,
      salt,
      keyLength,
      { N: 16_384, r: 8, p: 1, maxmem: 128 * 1024 * 1024 },
      (error, derivedKey) => {
        if (error) reject(error);
        else resolve(derivedKey);
      },
    );
  });
}

async function hashPassword(password: string): Promise<string> {
  const salt = randomBytes(16);
  const derived = await derivePasswordKey(password, salt, 64);
  return [
    "scrypt",
    "16384",
    "8",
    "1",
    salt.toString("base64url"),
    derived.toString("base64url"),
  ].join("$");
}

async function verifyPassword(password: string, encoded: string): Promise<boolean> {
  const [algorithm, n, r, p, saltValue, hashValue] = encoded.split("$");
  if (algorithm !== "scrypt" || n !== "16384" || r !== "8" || p !== "1" || !saltValue || !hashValue) {
    return false;
  }

  try {
    const salt = Buffer.from(saltValue, "base64url");
    const expected = Buffer.from(hashValue, "base64url");
    if (salt.length !== 16 || expected.length !== 64) return false;
    const actual = await derivePasswordKey(password, salt, expected.length);
    return timingSafeEqual(actual, expected);
  } catch {
    return false;
  }
}

function createOpaqueToken(): string {
  return randomBytes(32).toString("base64url");
}

function hashOpaqueToken(token: string): string {
  return createHash("sha256").update(token, "utf8").digest("hex");
}

const emailProvider = process.env.EMAIL_PROVIDER?.trim().toLowerCase() || "cloudflare";
const testVerificationUsername = process.env.PARS_CALL_TEST_USERNAME?.trim().toLowerCase();
const fixedTestVerificationCode =
  emailProvider === "console_test" &&
  process.env.PARS_CALL_TEST_VERIFICATION_CODE?.trim() === "1234" &&
  Boolean(testVerificationUsername)
    ? "1234"
    : null;
async function sendTransactionalEmail(to: string, subject: string, textBody: string, htmlBody: string): Promise<void> {
  if (emailProvider === "console_test") {
    const code = textBody.match(/(?:verification|one-time) code in the Pars Call app:\s*([A-Za-z0-9_-]{20,})/i)?.[1];
    if (!code) throw new EmailServiceUnavailable("Test email code could not be extracted.");
    console.info("[PARS_CALL_TEST_EMAIL]", JSON.stringify({ to, subject, code }));
    return;
  }
  if (emailProvider === "ethereal") {
    const testAccount = await nodemailer.createTestAccount();
    const transporter = nodemailer.createTransport({
      host: "smtp.ethereal.email",
      port: 587,
      secure: false,
      auth: { user: testAccount.user, pass: testAccount.pass },
    });
    const info = await transporter.sendMail({
      from: '"Pars Call (TEST)" <no-reply@pars-call.invalid>',
      to,
      subject,
      text: textBody,
      html: htmlBody,
    });
    const previewUrl = nodemailer.getTestMessageUrl(info);
    if (previewUrl) console.info("[email:ethereal] Test message preview:", previewUrl);
    return;
  }

  if (emailProvider !== "cloudflare") {
    throw new EmailServiceUnavailable("EMAIL_PROVIDER must be cloudflare or ethereal.");
  }

  if (!cloudflareAccountId || !cloudflareEmailApiToken || !emailFrom) {
    throw new EmailServiceUnavailable("Transactional email is not configured.");
  }

  const response = await fetch(
    `https://api.cloudflare.com/client/v4/accounts/${encodeURIComponent(cloudflareAccountId)}/email/sending/send`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${cloudflareEmailApiToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        to,
        from: { address: emailFrom, name: emailFromName },
        subject,
        text: textBody,
        html: htmlBody,
      }),
      signal: AbortSignal.timeout(12_000),
    },
  );

  const result = await response.json().catch(() => null) as
    | { success?: boolean; errors?: Array<{ message?: string }> }
    | null;

  if (!response.ok || result?.success !== true) {
    const reason = result?.errors?.[0]?.message;
    throw new EmailServiceUnavailable(
      typeof reason === "string" ? reason : "The transactional email provider rejected the message.",
    );
  }
}

async function sendVerificationEmail(email: string, token: string): Promise<void> {
  const textBody = [
    "Welcome to Pars Call.",
    "",
    "Use this verification code in the Pars Call app:",
    token,
    "",
    "This code expires in 30 minutes. If you did not create this account, ignore this message.",
  ].join("\n");
  const htmlBody = `<div style="font-family:Arial,sans-serif;line-height:1.6"><h2>Verify your Pars Call email</h2><p>Enter this code in the Pars Call app:</p><p style="font-size:22px;font-weight:bold;letter-spacing:2px">${token}</p><p>This code expires in 30 minutes. Ignore this email if you did not create this account.</p></div>`;
  await sendTransactionalEmail(email, "Verify your Pars Call email", textBody, htmlBody);
}

async function sendPasswordResetEmail(email: string, token: string): Promise<void> {
  const textBody = [
    "A password reset was requested for your Pars Call account.",
    "",
    "Enter this one-time code in the Pars Call app:",
    token,
    "",
    "This code expires in 30 minutes. If you did not request a reset, ignore this message.",
  ].join("\n");
  const htmlBody = `<div style="font-family:Arial,sans-serif;line-height:1.6"><h2>Reset your Pars Call password</h2><p>Enter this one-time code in the Pars Call app:</p><p style="font-size:22px;font-weight:bold;letter-spacing:2px">${token}</p><p>This code expires in 30 minutes. If you did not request a reset, ignore this message.</p></div>`;
  await sendTransactionalEmail(email, "Reset your Pars Call password", textBody, htmlBody);
}

async function createAccessToken(user: Pick<UserRow, "id" | "username" | "auth_version">): Promise<string> {
  return new SignJWT({ username: user.username, av: user.auth_version })
    .setProtectedHeader({ alg: "HS256" })
    .setSubject(user.id)
    .setIssuer(authIssuer)
    .setAudience("pars-call-api")
    .setIssuedAt()
    .setExpirationTime("7d")
    .sign(authJwtSecret);
}

async function authenticate(req: Request): Promise<AuthenticatedUser> {
  const authorization = req.header("authorization") ?? "";
  const match = /^Bearer\s+(.+)$/i.exec(authorization);
  if (!match?.[1]) throw new UnauthorizedError("A Pars Call access token is required.");

  const verified = await jwtVerify(match[1], authJwtSecret, {
    algorithms: ["HS256"],
    issuer: authIssuer,
    audience: "pars-call-api",
  }).catch(() => {
    throw new UnauthorizedError("The Pars Call access token is invalid or expired.");
  });

  if (
    typeof verified.payload.sub !== "string" ||
    typeof verified.payload.username !== "string" ||
    typeof verified.payload.av !== "number"
  ) {
    throw new UnauthorizedError("The Pars Call access token has invalid claims.");
  }

  const account = await pool.query<{ auth_version: number }>(
    "SELECT auth_version FROM users WHERE id = $1 LIMIT 1",
    [verified.payload.sub],
  );
  if (!account.rows[0] || account.rows[0].auth_version !== verified.payload.av) {
    throw new UnauthorizedError("The Pars Call session has been revoked. Sign in again.");
  }

  return { userId: verified.payload.sub, username: verified.payload.username };
}

function isUniqueViolation(error: unknown): boolean {
  return typeof error === "object" &&
    error !== null &&
    "code" in error &&
    error.code === "23505";
}
function sendValidationError(res: Response, message: string, issues: z.ZodIssue[]): void {
  res.status(400).json({
    error: message,
    details: issues.map((issue) => ({
      field: issue.path.join("."),
      message: issue.message,
    })),
  });
}

function requireAuth(
  handler: (req: Request, res: Response, user: AuthenticatedUser, next: NextFunction) => Promise<void>,
) {
  return async (req: Request, res: Response, next: NextFunction) => {
    try {
      const session = await authenticate(req);
      await handler(req, res, session, next);
    } catch (error) {
      if (error instanceof UnauthorizedError) {
        res.status(401).json({ error: "Pars Call authentication failed." });
        return;
      }
      next(error);
    }
  };
}

async function expireStaleCalls(): Promise<void> {
  const stale = await pool.query<{ room_name: string }>(
    `UPDATE call_invitations
     SET status = 'ended', updated_at = NOW()
     WHERE status = 'accepted'
       AND last_activity_at < NOW() - INTERVAL '3 minutes'
     RETURNING room_name`,
  );
  await Promise.all(
    stale.rows.map(({ room_name }) =>
      roomService.deleteRoom(room_name).catch((error: unknown) => {
        console.warn("Could not remove a stale Pars Call media room:", error);
      }),
    ),
  );
}

app.get("/health", async (_req, res) => {
  try {
    await pool.query("SELECT 1");
    res.status(200).json({ ok: true, service: "pars-call-api", database: "ok" });
  } catch {
    res.status(503).json({ ok: false, service: "pars-call-api", database: "unavailable" });
  }
});

app.post(
  "/api/auth/register",
  authRateLimit(),
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = registerSchema.safeParse(req.body);
      if (!parsed.success) {
        sendValidationError(
          res,
          "Username must be 4–20 characters using English letters, numbers or underscores; enter a valid email and a password of at least 10 characters.",
          parsed.error.issues,
        );
        return;
      }

      const { username, email, password } = parsed.data;
      const passwordHash = await hashPassword(password);
      const inserted = await pool.query<UserRow>(
        `INSERT INTO users (id, username, email, password_hash)
         VALUES ($1, $2, $3, $4)
         ON CONFLICT DO NOTHING
         RETURNING id, username, email, password_hash, auth_version`,
        [randomUUID(), username, email, passwordHash],
      );

      const user = inserted.rows[0];
      if (!user) {
        const [usernameExists, emailExists] = await Promise.all([
          pool.query<{ exists: boolean }>("SELECT EXISTS(SELECT 1 FROM users WHERE username = $1) AS exists", [username]),
          pool.query<{ exists: boolean }>("SELECT EXISTS(SELECT 1 FROM users WHERE email = $1) AS exists", [email]),
        ]);
        if (usernameExists.rows[0]?.exists) {
          res.status(409).json({ code: "USERNAME_TAKEN", error: "This username is already taken." });
          return;
        }
        if (emailExists.rows[0]?.exists) {
          res.status(409).json({ code: "EMAIL_TAKEN", error: "An account with this email already exists." });
          return;
        }
        res.status(409).json({ error: "The account could not be created." });
        return;
      }

      const useFixedTestCode = Boolean(fixedTestVerificationCode && user.username.toLowerCase() === testVerificationUsername);
      const verificationToken = useFixedTestCode ? fixedTestVerificationCode! : createOpaqueToken();
      await pool.query(
        `INSERT INTO email_verification_tokens (user_id, token_hash, expires_at)
         VALUES ($1, $2, NOW() + INTERVAL '30 minutes')`,
        [user.id, hashOpaqueToken(verificationToken)],
      );

      try {
        if (!useFixedTestCode) await sendVerificationEmail(user.email, verificationToken);
      } catch (error) {
        console.warn("Pars Call verification email could not be delivered.");
        res.status(503).json({
          code: "EMAIL_DELIVERY_UNAVAILABLE",
          error: "Your account was created, but the verification email could not be sent yet. Please try resending after email service is configured.",
        });
        return;
      }

      res.status(201).json({
        verificationRequired: true,
        message: "Check your email for the verification code.",
        user: { id: user.id, username: user.username, email: user.email },
      });
    } catch (error) {
      next(error);
    }
  },
);

app.post(
  "/api/auth/email/verify",
  authRateLimit(),
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = verifyEmailSchema.safeParse(req.body);
      if (!parsed.success) {
        sendValidationError(res, "Enter the verification code from your email.", parsed.error.issues);
        return;
      }

      const tokenHash = hashOpaqueToken(parsed.data.token);
      const client = await pool.connect();
      try {
        await client.query("BEGIN");
        const match = await client.query<{ user_id: string }>(
          `SELECT t.user_id FROM email_verification_tokens t
           JOIN users u ON u.id = t.user_id
           WHERE t.token_hash = $1 AND t.expires_at > NOW()
             AND ($2::text IS NULL OR lower(u.username) = $2)
           FOR UPDATE OF t`,
          [tokenHash, parsed.data.token === "1234" ? testVerificationUsername ?? null : null],
        );
        const token = match.rows[0];
        if (!token) {
          await client.query("ROLLBACK");
          res.status(400).json({ code: "INVALID_OR_EXPIRED_CODE", error: "The verification code is invalid or expired." });
          return;
        }

        await client.query(
          "UPDATE users SET email_verified_at = NOW() WHERE id = $1",
          [token.user_id],
        );
        await client.query("DELETE FROM email_verification_tokens WHERE user_id = $1", [token.user_id]);
        await client.query("COMMIT");
        res.status(200).json({ verified: true, message: "Email verified. You can now sign in." });
      } catch (error) {
        await client.query("ROLLBACK").catch(() => undefined);
        throw error;
      } finally {
        client.release();
      }
    } catch (error) {
      next(error);
    }
  },
);

app.post(
  "/api/auth/email/resend-verification",
  authRateLimit(),
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = resendVerificationSchema.safeParse(req.body);
      if (!parsed.success) {
        sendValidationError(res, "Enter your username and password.", parsed.error.issues);
        return;
      }

      const found = await pool.query<UserRow>(
        "SELECT id, username, email, password_hash, email_verified_at, auth_version FROM users WHERE username = $1 LIMIT 1",
        [parsed.data.username],
      );
      const user = found.rows[0];
      const passwordMatches = user ? await verifyPassword(parsed.data.password, user.password_hash) : false;
      if (!user || !passwordMatches) {
        res.status(401).json({ error: "Username or password is incorrect." });
        return;
      }
      if (user.email_verified_at) {
        res.status(409).json({ error: "This email address is already verified. Sign in instead." });
        return;
      }

      const useFixedTestCode = Boolean(fixedTestVerificationCode && user.username.toLowerCase() === testVerificationUsername);
      const verificationToken = useFixedTestCode ? fixedTestVerificationCode! : createOpaqueToken();
      await pool.query("DELETE FROM email_verification_tokens WHERE user_id = $1", [user.id]);
      await pool.query(
        `INSERT INTO email_verification_tokens (user_id, token_hash, expires_at)
         VALUES ($1, $2, NOW() + INTERVAL '30 minutes')`,
        [user.id, hashOpaqueToken(verificationToken)],
      );
      if (!useFixedTestCode) await sendVerificationEmail(user.email, verificationToken);
      res.status(200).json({ message: "A new verification code has been sent." });
    } catch (error) {
      if (error instanceof EmailServiceUnavailable) {
        res.status(503).json({ error: "Email delivery is not configured yet." });
        return;
      }
      next(error);
    }
  },
);

app.post(
  "/api/auth/password/forgot",
  authRateLimit(),
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = forgotPasswordSchema.safeParse(req.body);
      if (!parsed.success) {
        sendValidationError(res, "Enter a valid email address.", parsed.error.issues);
        return;
      }

      const found = await pool.query<UserRow>(
        "SELECT id, username, email, password_hash FROM users WHERE email = $1 AND email_verified_at IS NOT NULL LIMIT 1",
        [parsed.data.email],
      );
      const user = found.rows[0];
      if (user) {
        const resetToken = createOpaqueToken();
        await pool.query("DELETE FROM password_reset_tokens WHERE user_id = $1", [user.id]);
        await pool.query(
          `INSERT INTO password_reset_tokens (user_id, token_hash, expires_at)
           VALUES ($1, $2, NOW() + INTERVAL '30 minutes')`,
          [user.id, hashOpaqueToken(resetToken)],
        );
        try {
          await sendPasswordResetEmail(user.email, resetToken);
        } catch {
          // Keep the response identical for known and unknown addresses.
          console.warn("Pars Call password reset email could not be delivered.");
        }
      }

      res.status(200).json({
        message: "If a verified account exists for that email, a password reset code has been sent.",
      });
    } catch (error) {
      next(error);
    }
  },
);

app.post(
  "/api/auth/password/reset",
  authRateLimit(),
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = resetPasswordSchema.safeParse(req.body);
      if (!parsed.success) {
        sendValidationError(res, "Enter a valid reset code and a password of at least 10 characters.", parsed.error.issues);
        return;
      }

      const newHash = await hashPassword(parsed.data.password);
      const client = await pool.connect();
      try {
        await client.query("BEGIN");
        const match = await client.query<{ user_id: string }>(
          `SELECT user_id FROM password_reset_tokens
           WHERE token_hash = $1 AND expires_at > NOW()
           FOR UPDATE`,
          [hashOpaqueToken(parsed.data.token)],
        );
        const token = match.rows[0];
        if (!token) {
          await client.query("ROLLBACK");
          res.status(400).json({ code: "INVALID_OR_EXPIRED_CODE", error: "The reset code is invalid or expired." });
          return;
        }

        await client.query("UPDATE users SET password_hash = $1, auth_version = auth_version + 1 WHERE id = $2", [newHash, token.user_id]);
        await client.query("DELETE FROM password_reset_tokens WHERE user_id = $1", [token.user_id]);
        await client.query("COMMIT");
        res.status(200).json({ message: "Password updated. Sign in with your new password." });
      } catch (error) {
        await client.query("ROLLBACK").catch(() => undefined);
        throw error;
      } finally {
        client.release();
      }
    } catch (error) {
      next(error);
    }
  },
);

app.post(
  "/api/auth/login",
  authRateLimit(),
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = loginSchema.safeParse(req.body);
      if (!parsed.success) {
        sendValidationError(res, "Enter a valid username and password.", parsed.error.issues);
        return;
      }

      const { username, password } = parsed.data;
      const result = await pool.query<UserRow>(
        "SELECT id, username, email, password_hash, email_verified_at, auth_version FROM users WHERE username = $1 LIMIT 1",
        [username],
      );
      const user = result.rows[0];
      const passwordMatches = user ? await verifyPassword(password, user.password_hash) : false;
      if (!user || !passwordMatches) {
        res.status(401).json({ code: "INVALID_CREDENTIALS", error: "Username or password is incorrect." });
        return;
      }
      if (!user.email_verified_at) {
        res.status(403).json({
          code: "EMAIL_NOT_VERIFIED",
          error: "Verify your email before signing in. You can request a new code from the verification screen.",
        });
        return;
      }

      const accessToken = await createAccessToken(user);
      res.status(200).json({
        accessToken,
        tokenType: "Bearer",
        expiresInSeconds: 604800,
        user: { id: user.id, username: user.username, email: user.email },
      });
    } catch (error) {
      next(error);
    }
  },
);

app.get(
  "/api/auth/me",
  requireAuth(async (_req, res, session) => {
    const result = await pool.query<{ id: string; username: string; email: string; email_verified_at: string | null }>(
      "SELECT id, username, email, email_verified_at FROM users WHERE id = $1 LIMIT 1",
      [session.userId],
    );
    const user = result.rows[0];
    if (!user) {
      res.status(401).json({ error: "Account is no longer available." });
      return;
    }
    res.status(200).json({ user });
  }),
);

app.post(
  "/api/calls/invitations",
  callRateLimit,
  requireAuth(async (req, res, session) => {
    const parsed = invitationSchema.safeParse(req.body);
    if (!parsed.success) {
      sendValidationError(res, "Enter a valid Pars Call username.", parsed.error.issues);
      return;
    }

    const recipientUsername = parsed.data.recipientUsername;
    if (recipientUsername === session.username) {
      res.status(400).json({ error: "You cannot call your own account." });
      return;
    }

    const recipientResult = await pool.query<{ id: string; username: string }>(
      "SELECT id, username FROM users WHERE username = $1 AND email_verified_at IS NOT NULL LIMIT 1",
      [recipientUsername],
    );
    const recipient = recipientResult.rows[0];
    if (!recipient) {
      res.status(404).json({ error: "No verified Pars Call account was found for this username." });
      return;
    }

    await pool.query(
      "UPDATE call_invitations SET status = 'expired' WHERE status = 'pending' AND expires_at <= NOW()",
    );
    const invitationId = randomUUID();
    const roomName = "call_" + randomUUID().replaceAll("-", "");
    let invite: InvitationRow | undefined;
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      await client.query(
        "SELECT id FROM users WHERE id = ANY($1::uuid[]) ORDER BY id FOR UPDATE",
        [[session.userId, recipient.id]],
      );
      const blocked = await client.query<{ blocked: boolean }>(
        `SELECT EXISTS(
          SELECT 1 FROM user_blocks
          WHERE (blocker_id = $1 AND blocked_id = $2)
             OR (blocker_id = $2 AND blocked_id = $1)
        ) AS blocked`,
        [session.userId, recipient.id],
      );
      if (blocked.rows[0]?.blocked) {
        await client.query("ROLLBACK");
        res.status(403).json({ error: "This call cannot be started because one of the accounts has blocked the other." });
        return;
      }
      const existing = await client.query<{ id: string }>(
        `SELECT id FROM call_invitations
         WHERE status = 'pending'
           AND ((caller_id = $1 AND callee_id = $2) OR (caller_id = $2 AND callee_id = $1))
         LIMIT 1`,
        [session.userId, recipient.id],
      );
      if (existing.rows[0]) {
        await client.query("ROLLBACK");
        res.status(409).json({ error: "There is already a pending call invitation between these users." });
        return;
      }
      const activeCall = await client.query<{ id: string }>(
        `SELECT id FROM call_invitations
         WHERE status = 'accepted'
           AND (caller_id IN ($1, $2) OR callee_id IN ($1, $2))
         LIMIT 1`,
        [session.userId, recipient.id],
      );
      if (activeCall.rows[0]) {
        await client.query("ROLLBACK");
        res.status(409).json({ error: "One of these users is already in a call." });
        return;
      }
      const created = await client.query<InvitationRow>(
        `INSERT INTO call_invitations (id, caller_id, callee_id, room_name, status, expires_at)
         VALUES ($1, $2, $3, $4, 'pending', NOW() + INTERVAL '90 seconds')
         RETURNING id, room_name, status, expires_at, created_at`,
        [invitationId, session.userId, recipient.id, roomName],
      );
      invite = created.rows[0];
      await client.query("COMMIT");
    } catch (error) {
      await client.query("ROLLBACK").catch(() => undefined);
      throw error;
    } finally {
      client.release();
    }
    if (!invite) {
      res.status(500).json({ error: "The call invitation could not be created." });
      return;
    }
    res.status(201).json({
      id: invite.id,
      roomName: invite.room_name,
      recipientUsername: recipient.username,
      status: invite.status,
      expiresAt: invite.expires_at,
    });
  }),
);

app.get(
  "/api/calls/invitations/incoming",
  callRateLimit,
  requireAuth(async (_req, res, session) => {
    await pool.query(
      "UPDATE call_invitations SET status = 'expired' WHERE status = 'pending' AND expires_at <= NOW()",
    );
    const result = await pool.query<InvitationRow>(
      `SELECT ci.id, ci.room_name, ci.status, ci.expires_at, ci.created_at,
              u.username AS caller_username
       FROM call_invitations ci
       JOIN users u ON u.id = ci.caller_id
       WHERE ci.callee_id = $1 AND ci.status = 'pending' AND ci.expires_at > NOW()
       ORDER BY ci.created_at DESC
       LIMIT 20`,
      [session.userId],
    );
    res.status(200).json({
      invitations: result.rows.map((invite) => ({
        id: invite.id,
        roomName: invite.room_name,
        callerUsername: invite.caller_username,
        status: invite.status,
        expiresAt: invite.expires_at,
        createdAt: invite.created_at,
      })),
    });
  }),
);

app.get(
  "/api/calls/invitations/outgoing",
  callRateLimit,
  requireAuth(async (_req, res, session) => {
    await pool.query(
      "UPDATE call_invitations SET status = 'expired' WHERE status = 'pending' AND expires_at <= NOW()",
    );
    const result = await pool.query<InvitationRow>(
      `SELECT ci.id, ci.room_name, ci.status, ci.expires_at, ci.created_at,
              u.username AS callee_username
       FROM call_invitations ci
       JOIN users u ON u.id = ci.callee_id
       WHERE ci.caller_id = $1 AND ci.created_at > NOW() - INTERVAL '1 day'
       ORDER BY ci.created_at DESC
       LIMIT 20`,
      [session.userId],
    );
    res.status(200).json({
      invitations: result.rows.map((invite) => ({
        id: invite.id,
        roomName: invite.room_name,
        recipientUsername: invite.callee_username,
        status: invite.status,
        expiresAt: invite.expires_at,
        createdAt: invite.created_at,
      })),
    });
  }),
);

app.get(
  "/api/users/blocks",
  callRateLimit,
  requireAuth(async (_req, res, session) => {
    const result = await pool.query<{ username: string; created_at: string }>(
      `SELECT u.username, b.created_at
       FROM user_blocks b
       JOIN users u ON u.id = b.blocked_id
       WHERE b.blocker_id = $1
       ORDER BY b.created_at DESC`,
      [session.userId],
    );
    res.status(200).json({ blockedUsers: result.rows });
  }),
);

app.post(
  "/api/users/blocks",
  callRateLimit,
  requireAuth(async (req, res, session) => {
    const parsed = blockUserSchema.safeParse(req.body);
    if (!parsed.success) {
      sendValidationError(res, "Enter a valid username to block.", parsed.error.issues);
      return;
    }
    if (parsed.data.username === session.username) {
      res.status(400).json({ error: "You cannot block your own account." });
      return;
    }
    const target = await pool.query<{ id: string; username: string }>(
      "SELECT id, username FROM users WHERE username = $1 LIMIT 1",
      [parsed.data.username],
    );
    const user = target.rows[0];
    if (!user) {
      res.status(404).json({ error: "Pars Call account not found." });
      return;
    }
    const client = await pool.connect();
    let activeRooms: string[] = [];
    try {
      await client.query("BEGIN");
      await client.query(
        "SELECT id FROM users WHERE id = ANY($1::uuid[]) ORDER BY id FOR UPDATE",
        [[session.userId, user.id]],
      );
      await client.query(
        "INSERT INTO user_blocks (blocker_id, blocked_id) VALUES ($1, $2) ON CONFLICT DO NOTHING",
        [session.userId, user.id],
      );
      await client.query(
        `UPDATE call_invitations
         SET status = CASE WHEN caller_id = $1 THEN 'cancelled' ELSE 'declined' END, updated_at = NOW()
         WHERE status = 'pending'
           AND ((caller_id = $1 AND callee_id = $2) OR (caller_id = $2 AND callee_id = $1))`,
        [session.userId, user.id],
      );
      const activeCalls = await client.query<{ room_name: string }>(
        `SELECT room_name FROM call_invitations
         WHERE status = 'accepted'
           AND ((caller_id = $1 AND callee_id = $2) OR (caller_id = $2 AND callee_id = $1))`,
        [session.userId, user.id],
      );
      activeRooms = activeCalls.rows.map((call) => call.room_name);
      await client.query(
        `UPDATE call_invitations SET status = 'ended', updated_at = NOW()
         WHERE status = 'accepted'
           AND ((caller_id = $1 AND callee_id = $2) OR (caller_id = $2 AND callee_id = $1))`,
        [session.userId, user.id],
      );
      await client.query("COMMIT");
    } catch (error) {
      await client.query("ROLLBACK").catch(() => undefined);
      throw error;
    } finally {
      client.release();
    }
    await Promise.all(activeRooms.map((roomName) => roomService.deleteRoom(roomName).catch(() => undefined)));
    res.status(200).json({ blocked: true, username: user.username });
  }),
);

app.delete(
  "/api/users/blocks/:username",
  callRateLimit,
  requireAuth(async (req, res, session) => {
    const parsed = usernameSchema.safeParse(req.params.username);
    if (!parsed.success) {
      res.status(400).json({ error: "Invalid username." });
      return;
    }
    const target = await pool.query<{ id: string }>(
      "SELECT id FROM users WHERE username = $1 LIMIT 1",
      [parsed.data],
    );
    const user = target.rows[0];
    if (!user) {
      res.status(404).json({ error: "Pars Call account not found." });
      return;
    }
    await pool.query(
      "DELETE FROM user_blocks WHERE blocker_id = $1 AND blocked_id = $2",
      [session.userId, user.id],
    );
    res.status(200).json({ blocked: false });
  }),
);

app.post(
  "/api/users/report",
  callRateLimit,
  requireAuth(async (req, res, session) => {
    const parsed = reportUserSchema.safeParse(req.body);
    if (!parsed.success) {
      sendValidationError(res, "Enter a valid report and a brief explanation.", parsed.error.issues);
      return;
    }
    const targetResult = await pool.query<{ id: string; username: string }>(
      "SELECT id, username FROM users WHERE username = $1 LIMIT 1",
      [parsed.data.username],
    );
    const target = targetResult.rows[0];
    if (!target || target.id === session.userId) {
      res.status(404).json({ error: "The reported account could not be found." });
      return;
    }
    if (parsed.data.invitationId) {
      const call = await pool.query<{ caller_id: string; callee_id: string }>(
        "SELECT caller_id, callee_id FROM call_invitations WHERE id = $1 LIMIT 1",
        [parsed.data.invitationId],
      );
      const record = call.rows[0];
      if (!record || ![record.caller_id, record.callee_id].includes(session.userId) || ![record.caller_id, record.callee_id].includes(target.id)) {
        res.status(403).json({ error: "The selected call is not associated with these accounts." });
        return;
      }
    }
    await pool.query(
      `INSERT INTO call_reports (id, reporter_id, reported_user_id, invitation_id, reason, details)
       VALUES ($1, $2, $3, $4, $5, $6)`,
      [randomUUID(), session.userId, target.id, parsed.data.invitationId ?? null, parsed.data.reason, parsed.data.details],
    );
    res.status(201).json({ reported: true });
  }),
);

app.get(
  "/api/calls/history",
  callRateLimit,
  requireAuth(async (_req, res, session) => {
    const result = await pool.query<{ id: string; status: string; created_at: string; updated_at: string; username: string }>(
      `SELECT ci.id, ci.status, ci.created_at, ci.updated_at,
              CASE WHEN ci.caller_id = $1 THEN callee.username ELSE caller.username END AS username
       FROM call_invitations ci
       JOIN users caller ON caller.id = ci.caller_id
       JOIN users callee ON callee.id = ci.callee_id
       WHERE (ci.caller_id = $1 OR ci.callee_id = $1)
         AND ci.created_at > NOW() - INTERVAL '30 days'
       ORDER BY ci.created_at DESC
       LIMIT 50`,
      [session.userId],
    );
    res.status(200).json({ calls: result.rows });
  }),
);
app.post(
  "/api/calls/invitations/:id/accept",
  callRateLimit,
  requireAuth(async (req, res, session) => {
    const id = invitationIdSchema.safeParse(req.params.id);
    if (!id.success) {
      res.status(400).json({ error: "Invalid invitation ID." });
      return;
    }
    const client = await pool.connect();
    let invite: InvitationRow | undefined;
    try {
      await client.query("BEGIN");
      const candidate = await client.query<{ caller_id: string; callee_id: string }>(
        `SELECT caller_id, callee_id FROM call_invitations
         WHERE id = $1 AND callee_id = $2 AND status = 'pending' AND expires_at > NOW()`,
        [id.data, session.userId],
      );
      const call = candidate.rows[0];
      if (!call) {
        await client.query("ROLLBACK");
        res.status(404).json({ error: "Invitation not found, expired or no longer available." });
        return;
      }
      await client.query(
        "SELECT id FROM users WHERE id = ANY($1::uuid[]) ORDER BY id FOR UPDATE",
        [[call.caller_id, call.callee_id]],
      );
      const lockedInvitation = await client.query<{ id: string }>(
        `SELECT id FROM call_invitations
         WHERE id = $1 AND callee_id = $2 AND status = 'pending' AND expires_at > NOW()
         FOR UPDATE`,
        [id.data, session.userId],
      );
      if (!lockedInvitation.rows[0]) {
        await client.query("ROLLBACK");
        res.status(404).json({ error: "Invitation not found, expired or no longer available." });
        return;
      }
      const blocked = await client.query<{ blocked: boolean }>(
        `SELECT EXISTS(
          SELECT 1 FROM user_blocks
          WHERE (blocker_id = $1 AND blocked_id = $2)
             OR (blocker_id = $2 AND blocked_id = $1)
        ) AS blocked`,
        [call.caller_id, call.callee_id],
      );
      const activeCall = await client.query<{ id: string }>(
        `SELECT id FROM call_invitations
         WHERE status = 'accepted'
           AND (caller_id IN ($1, $2) OR callee_id IN ($1, $2))
         LIMIT 1`,
        [call.caller_id, call.callee_id],
      );
      if (blocked.rows[0]?.blocked || activeCall.rows[0]) {
        await client.query(
          "UPDATE call_invitations SET status = 'declined', updated_at = NOW() WHERE id = $1 AND status = 'pending'",
          [id.data],
        );
        await client.query("COMMIT");
        res.status(409).json({ error: "This call is no longer available." });
        return;
      }
      const result = await client.query<InvitationRow>(
        `UPDATE call_invitations
         SET status = 'accepted', accepted_at = NOW(), last_activity_at = NOW(), updated_at = NOW()
         WHERE id = $1 AND callee_id = $2 AND status = 'pending' AND expires_at > NOW()
         RETURNING id, room_name, status, expires_at, created_at`,
        [id.data, session.userId],
      );
      invite = result.rows[0];
      if (!invite) {
        await client.query("ROLLBACK");
        res.status(404).json({ error: "Invitation not found, expired or no longer available." });
        return;
      }
      await client.query("COMMIT");
    } catch (error) {
      await client.query("ROLLBACK").catch(() => undefined);
      throw error;
    } finally {
      client.release();
    }
    if (!invite) {
      res.status(404).json({ error: "Invitation not found, expired or no longer available." });
      return;
    }
    res.status(200).json({ id: invite.id, roomName: invite.room_name, status: invite.status });
  }),
);

app.post(
  "/api/calls/invitations/:id/decline",
  callRateLimit,
  requireAuth(async (req, res, session) => {
    const id = invitationIdSchema.safeParse(req.params.id);
    if (!id.success) {
      res.status(400).json({ error: "Invalid invitation ID." });
      return;
    }
    const result = await pool.query<{ id: string }>(
      `UPDATE call_invitations SET status = 'declined', updated_at = NOW()
       WHERE id = $1 AND callee_id = $2 AND status = 'pending' AND expires_at > NOW()
       RETURNING id`,
      [id.data, session.userId],
    );
    if (!result.rows[0]) {
      res.status(404).json({ error: "Invitation not found, expired or no longer available." });
      return;
    }
    res.status(200).json({ status: "declined" });
  }),
);

app.post(
  "/api/calls/invitations/:id/cancel",
  callRateLimit,
  requireAuth(async (req, res, session) => {
    const id = invitationIdSchema.safeParse(req.params.id);
    if (!id.success) {
      res.status(400).json({ error: "Invalid invitation ID." });
      return;
    }
    const result = await pool.query<{ id: string }>(
      `UPDATE call_invitations SET status = 'cancelled', updated_at = NOW()
       WHERE id = $1 AND caller_id = $2 AND status = 'pending'
       RETURNING id`,
      [id.data, session.userId],
    );
    if (!result.rows[0]) {
      res.status(404).json({ error: "Outgoing invitation not found or no longer pending." });
      return;
    }
    res.status(200).json({ status: "cancelled" });
  }),
);

app.post(
  "/api/calls/invitations/:id/end",
  callRateLimit,
  requireAuth(async (req, res, session) => {
    const id = invitationIdSchema.safeParse(req.params.id);
    if (!id.success) {
      res.status(400).json({ error: "Invalid invitation ID." });
      return;
    }
    const result = await pool.query<{ id: string; room_name: string }>(
      `UPDATE call_invitations SET status = 'ended', updated_at = NOW()
       WHERE id = $1 AND status = 'accepted' AND (caller_id = $2 OR callee_id = $2)
       RETURNING id, room_name`,
      [id.data, session.userId],
    );
    const call = result.rows[0];
    if (!call) {
      res.status(404).json({ error: "Active call invitation not found." });
      return;
    }
    await roomService.deleteRoom(call.room_name).catch(() => undefined);
    res.status(200).json({ status: "ended" });
  }),
);

app.post(
  "/api/calls/invitations/:id/heartbeat",
  callRateLimit,
  requireAuth(async (req, res, session) => {
    const id = invitationIdSchema.safeParse(req.params.id);
    if (!id.success) {
      res.status(400).json({ error: "Invalid invitation ID." });
      return;
    }
    const result = await pool.query<{ id: string }>(
      `UPDATE call_invitations
       SET last_activity_at = NOW(), updated_at = NOW()
       WHERE id = $1 AND status = 'accepted'
         AND (caller_id = $2 OR callee_id = $2)
       RETURNING id`,
      [id.data, session.userId],
    );
    if (!result.rows[0]) {
      res.status(404).json({ error: "Active call invitation not found." });
      return;
    }
    res.status(200).json({ active: true });
  }),
);

app.post(
  "/api/calls/token",
  tokenRateLimit,
  requireAuth(async (req, res, session) => {
    const parsed = tokenRequestSchema.safeParse(req.body);
    if (!parsed.success) {
      sendValidationError(res, "Invalid roomName or displayName.", parsed.error.issues);
      return;
    }

    const { roomName, displayName } = parsed.data;
    const membership = await pool.query<{ id: string }>(
      `UPDATE call_invitations
       SET last_activity_at = NOW(), updated_at = NOW()
       WHERE room_name = $1 AND status = 'accepted'
         AND (caller_id = $2 OR callee_id = $2)
       RETURNING id`,
      [roomName, session.userId],
    );
    if (!membership.rows[0]) {
      res.status(403).json({ error: "You are not an accepted participant in this call." });
      return;
    }

    const participantIdentity = `${session.userId.slice(0, 48)}-${randomUUID()}`;
    const accessToken = new AccessToken(livekitApiKey, livekitApiSecret, {
      identity: participantIdentity,
      name: displayName || session.username,
      ttl: "10m",
    });
    accessToken.addGrant({
      roomJoin: true,
      room: roomName,
      canPublish: true,
      canSubscribe: true,
      canPublishData: true,
    });

    const token = await accessToken.toJwt();
    res.status(201).json({
      serverUrl: livekitUrl,
      roomName,
      token,
      expiresInSeconds: 600,
    });
  }),
);

app.use((error: unknown, _req: Request, res: Response, _next: NextFunction) => {
  if (error instanceof EmailServiceUnavailable) {
    res.status(503).json({ error: "Email delivery is temporarily unavailable." });
    return;
  }
  console.error("Pars Call API error:", error);
  res.status(500).json({ error: "Internal server error." });
});

export async function initializeDatabase(): Promise<void> {
  await pool.query(`
    CREATE TABLE IF NOT EXISTS users (
      id UUID PRIMARY KEY,
      username VARCHAR(20) NOT NULL UNIQUE,
      email VARCHAR(254) NOT NULL UNIQUE,
      password_hash TEXT NOT NULL,
      email_verified_at TIMESTAMPTZ,
      auth_version INTEGER NOT NULL DEFAULT 0,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      CONSTRAINT users_username_format CHECK (username ~ '^[a-z0-9_]{4,20}$')
    )
  `);
  await pool.query("ALTER TABLE users ADD COLUMN IF NOT EXISTS email_verified_at TIMESTAMPTZ");
  await pool.query("ALTER TABLE users ADD COLUMN IF NOT EXISTS auth_version INTEGER NOT NULL DEFAULT 0");

  await pool.query(`
    CREATE TABLE IF NOT EXISTS email_verification_tokens (
      id BIGSERIAL PRIMARY KEY,
      user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      token_hash CHAR(64) NOT NULL UNIQUE,
      expires_at TIMESTAMPTZ NOT NULL,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    )
  `);
  await pool.query(`
    CREATE TABLE IF NOT EXISTS password_reset_tokens (
      id BIGSERIAL PRIMARY KEY,
      user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      token_hash CHAR(64) NOT NULL UNIQUE,
      expires_at TIMESTAMPTZ NOT NULL,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    )
  `);
  await pool.query(`
    CREATE TABLE IF NOT EXISTS call_invitations (
      id UUID PRIMARY KEY,
      caller_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      callee_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      room_name VARCHAR(48) NOT NULL UNIQUE,
      status VARCHAR(16) NOT NULL DEFAULT 'pending'
        CHECK (status IN ('pending', 'accepted', 'declined', 'cancelled', 'expired', 'ended')),
      expires_at TIMESTAMPTZ NOT NULL,
      accepted_at TIMESTAMPTZ,
      last_activity_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      CHECK (caller_id <> callee_id)
    )
  `);
  await pool.query("ALTER TABLE call_invitations ADD COLUMN IF NOT EXISTS last_activity_at TIMESTAMPTZ NOT NULL DEFAULT NOW()");
  await pool.query("CREATE INDEX IF NOT EXISTS call_invitations_callee_status_idx ON call_invitations (callee_id, status, created_at DESC)");
  await pool.query("CREATE INDEX IF NOT EXISTS call_invitations_active_lease_idx ON call_invitations (last_activity_at) WHERE status = 'accepted'");
  await pool.query("CREATE INDEX IF NOT EXISTS call_invitations_caller_created_idx ON call_invitations (caller_id, created_at DESC)");
  await pool.query(`
    CREATE UNIQUE INDEX IF NOT EXISTS call_invitations_pending_pair_uniq
    ON call_invitations (caller_id, callee_id)
    WHERE status = 'pending'
  `);
  await pool.query(`
    CREATE TABLE IF NOT EXISTS user_blocks (
      blocker_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      blocked_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      PRIMARY KEY (blocker_id, blocked_id),
      CHECK (blocker_id <> blocked_id)
    )
  `);
  await pool.query(`
    CREATE TABLE IF NOT EXISTS call_reports (
      id UUID PRIMARY KEY,
      reporter_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      reported_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      invitation_id UUID REFERENCES call_invitations(id) ON DELETE SET NULL,
      reason VARCHAR(32) NOT NULL CHECK (reason IN ('harassment', 'spam', 'inappropriate_content', 'other')),
      details VARCHAR(500) NOT NULL,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      CHECK (reporter_id <> reported_user_id)
    )
  `);
  await pool.query("CREATE INDEX IF NOT EXISTS call_reports_created_idx ON call_reports (created_at DESC)");

}

async function start(): Promise<void> {
  await initializeDatabase();
  await expireStaleCalls();

  const httpServer = app.listen(port, "0.0.0.0", () => {
    console.log(`Pars Call API listening on :${port}`);
  });

  const cleanupTimer = setInterval(() => {
    void expireStaleCalls().catch((error: unknown) => {
      console.error("Pars Call stale-call cleanup failed:", error);
    });
  }, 60_000);
  cleanupTimer.unref();

  const shutdown = (signal: string) => {
    console.info(`Pars Call API received ${signal}; shutting down gracefully.`);
    clearInterval(cleanupTimer);
    httpServer.close(() => {
      void pool.end().catch((error: unknown) => {
        console.error("Pars Call database pool shutdown failed:", error);
        process.exitCode = 1;
      });
    });
  };
  process.once("SIGTERM", () => shutdown("SIGTERM"));
  process.once("SIGINT", () => shutdown("SIGINT"));
}

if (process.env.NODE_ENV !== "test") {
  start().catch((error: unknown) => {
    console.error("Pars Call API failed to start:", error);
    process.exitCode = 1;
  });
}
