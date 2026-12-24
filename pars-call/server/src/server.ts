import "dotenv/config";
import { randomUUID } from "node:crypto";
import cors from "cors";
import express, { type NextFunction, type Request, type Response } from "express";
import { rateLimit } from "express-rate-limit";
import helmet from "helmet";
import { jwtVerify } from "jose";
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
const sessionJwtSecret = new TextEncoder().encode(required("PARS_CHAT_JWT_SECRET"));
const sessionIssuer = process.env.PARS_CHAT_JWT_ISSUER?.trim();
const port = Number(process.env.PORT ?? 8080);

if (!livekitUrl.startsWith("wss://")) {
  throw new Error("LIVEKIT_URL must use wss:// in production.");
}
if (!Number.isInteger(port) || port < 1 || port > 65535) {
  throw new Error("PORT must be a valid TCP port.");
}

class UnauthorizedError extends Error {}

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

const tokenRateLimit = rateLimit({
  windowMs: 60_000,
  limit: 20,
  standardHeaders: "draft-8",
  legacyHeaders: false,
  message: { error: "Too many token requests. Try again shortly." },
});

const tokenRequestSchema = z.object({
  roomName: z.string().trim().min(3).max(48).regex(/^[A-Za-z0-9_-]+$/),
  displayName: z.string().trim().min(2).max(40),
});

type VerifiedSession = {
  userId: string;
  sessionName?: string;
};

async function verifyParsChatSession(req: Request): Promise<VerifiedSession> {
  const authorization = req.header("authorization") ?? "";
  const match = /^Bearer\s+(.+)$/i.exec(authorization);
  if (!match?.[1]) {
    throw new UnauthorizedError("A valid PARS CHAT session is required.");
  }

  const verificationOptions: { algorithms: string[]; issuer?: string } = {
    algorithms: ["HS256"],
  };
  if (sessionIssuer) verificationOptions.issuer = sessionIssuer;

  const verified = await jwtVerify(
    match[1],
    sessionJwtSecret,
    verificationOptions,
  ).catch(() => {
    throw new UnauthorizedError("PARS CHAT session is invalid or expired.");
  });

  if (typeof verified.payload.sub !== "string" || verified.payload.sub.length < 1) {
    throw new UnauthorizedError("The PARS CHAT session has no valid subject.");
  }

  return {
    userId: verified.payload.sub,
    sessionName:
      typeof verified.payload.name === "string" ? verified.payload.name : undefined,
  };
}

app.get("/health", (_req, res) => {
  res.status(200).json({ ok: true, service: "pars-call-token-api" });
});

app.post(
  "/api/calls/token",
  tokenRateLimit,
  async (req: Request, res: Response, next: NextFunction) => {
    try {
      const session = await verifyParsChatSession(req);
      const parsed = tokenRequestSchema.safeParse(req.body);
      if (!parsed.success) {
        res.status(400).json({
          error: "Invalid roomName or displayName.",
          details: parsed.error.issues.map((issue) => ({
            field: issue.path.join("."),
            message: issue.message,
          })),
        });
        return;
      }

      const { roomName, displayName } = parsed.data;
      // A fresh identity per device/session avoids a second device displacing
      // an existing participant with the same account identity.
      const participantIdentity = `${session.userId.slice(0, 48)}-${randomUUID()}`;
      const participantName = displayName || session.sessionName || "PARS CHAT user";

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
        res.status(401).json({ error: "PARS CHAT authentication failed." });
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

app.listen(port, "0.0.0.0", () => {
  console.log(`Pars Call token API listening on :${port}`);
});
