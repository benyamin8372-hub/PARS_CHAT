import "dotenv/config";
import { randomUUID, randomBytes, scrypt as scryptCallback, timingSafeEqual } from "node:crypto";
import cors from "cors";
import express, { type NextFunction, type Request, type Response } from "express";
import { rateLimit } from "express-rate-limit";
import helmet from "helmet";
import { jwtVerify, SignJWT } from "jose";
import { Pool } from "pg";
import { AccessToken } from "livekit-server-sdk";
import { z } from "zod";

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
const port = Number(process.env.PORT ?? 8080);

if (!livekitUrl.startsWith("wss://")) {
  throw new Error("LIVEKIT_URL must use wss:// in production.");
}
if (!Number.isInteger(port) || port < 1 || port > 65535) {
  throw new Error("PORT must be a valid TCP port.");
}

const pool = new Pool({
  connectionString: databaseUrl,
  max: 10,
  ssl: process.env.DATABASE_SSL === "true" ? { rejectUnauthorized: true } : undefined,
});

class UnauthorizedError extends Error {}

type UserRow = {
  id: string;
  username: string;
  email: string;
  password_hash: string;
};

type AuthenticatedUser = {
  userId: string;
  username: string;
};

const app = express();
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

const authRateLimit = rateLimit({
  windowMs: 15 * 60_000,
  limit: 8,
  skipSuccessfulRequests: true,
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

const usernameSchema = z
  .string()
  .trim()
  .min(4)
  .max(20)
  .regex(/^[A-Za-z0-9_]+$/)
  .transform((value) => value.toLowerCase());

const registerSchema = z.object({
  username: usernameSchema,
  email: z.string().trim().email().max(254).transform((value) => value.toLowerCase()),
  password: z.string().min(10).max(128),
});

const loginSchema = z.object({
  username: usernameSchema,
  password: z.string().min(1).max(128),
});

const tokenRequestSchema = z.object({
  roomName: z.string().trim().min(3).max(48).regex(/^[A-Za-z0-9_-]+$/),
  displayName: z.string().trim().min(2).max(40),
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

async function createAccessToken(user: Pick<UserRow, "id" | "username">): Promise<string> {
  return new SignJWT({ username: user.username })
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
    typeof verified.payload.username !== "string"
  ) {
    throw new UnauthorizedError("The Pars Call access token has invalid claims.");
  }

  return { userId: verified.payload.sub, username: verified.payload.username };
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

app.get("/health", (_req, res) => {
  res.status(200).json({ ok: true, service: "pars-call-api" });
});

app.post(
  "/api/auth/register",
  authRateLimit,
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
      const userId = randomUUID();
      const inserted = await pool.query<UserRow>(
        `INSERT INTO users (id, username, email, password_hash)
         VALUES ($1, $2, $3, $4)
         ON CONFLICT DO NOTHING
         RETURNING id, username, email, password_hash`,
        [userId, username, email, passwordHash],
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

      const accessToken = await createAccessToken(user);
      res.status(201).json({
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

app.post(
  "/api/auth/login",
  authRateLimit,
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = loginSchema.safeParse(req.body);
      if (!parsed.success) {
        sendValidationError(res, "Enter a valid username and password.", parsed.error.issues);
        return;
      }

      const { username, password } = parsed.data;
      const result = await pool.query<UserRow>(
        "SELECT id, username, email, password_hash FROM users WHERE username = $1 LIMIT 1",
        [username],
      );
      const user = result.rows[0];
      const passwordMatches = user ? await verifyPassword(password, user.password_hash) : false;

      // A single error avoids disclosing whether a username is registered.
      if (!user || !passwordMatches) {
        res.status(401).json({ code: "INVALID_CREDENTIALS", error: "Username or password is incorrect." });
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
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const session = await authenticate(req);
      const result = await pool.query<{ id: string; username: string; email: string }>(
        "SELECT id, username, email FROM users WHERE id = $1 LIMIT 1",
        [session.userId],
      );
      const user = result.rows[0];
      if (!user) {
        res.status(401).json({ error: "Account is no longer available." });
        return;
      }
      res.status(200).json({ user });
    } catch (error) {
      if (error instanceof UnauthorizedError) {
        res.status(401).json({ error: "Authentication failed." });
        return;
      }
      next(error);
    }
  },
);

app.post(
  "/api/calls/token",
  tokenRateLimit,
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const session = await authenticate(req);
      const parsed = tokenRequestSchema.safeParse(req.body);
      if (!parsed.success) {
        sendValidationError(res, "Invalid roomName or displayName.", parsed.error.issues);
        return;
      }

      const { roomName, displayName } = parsed.data;
      // A fresh identity per device/session avoids a second device displacing
      // an existing participant with the same account identity.
      const participantIdentity = `${session.userId.slice(0, 48)}-${randomUUID()}`;
      const participantName = displayName || session.username;

      const accessToken = new AccessToken(livekitApiKey, livekitApiSecret, {
        identity: participantIdentity,
        name: participantName,
        ttl: "15m",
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
        expiresInSeconds: 900,
      });
    } catch (error) {
      if (error instanceof UnauthorizedError) {
        res.status(401).json({ error: "Pars Call authentication failed." });
        return;
      }
      next(error);
    }
  },
);

app.use((error: unknown, _req: Request, res: Response, _next: NextFunction) => {
  console.error("Pars Call API error:", error);
  res.status(500).json({ error: "Internal server error." });
});

async function initializeDatabase(): Promise<void> {
  await pool.query(`
    CREATE TABLE IF NOT EXISTS users (
      id UUID PRIMARY KEY,
      username VARCHAR(20) NOT NULL UNIQUE,
      email VARCHAR(254) NOT NULL UNIQUE,
      password_hash TEXT NOT NULL,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      CONSTRAINT users_username_format CHECK (username ~ '^[a-z0-9_]{4,20}$')
    )
  `);
}

async function start(): Promise<void> {
  await initializeDatabase();
  app.listen(port, "0.0.0.0", () => {
    console.log(`Pars Call API listening on :${port}`);
  });
}

start().catch((error: unknown) => {
  console.error("Pars Call API failed to start:", error);
  process.exitCode = 1;
});
