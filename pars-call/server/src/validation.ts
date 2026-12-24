import { z } from "zod";

export const usernameSchema = z
  .string()
  .trim()
  .min(4)
  .max(20)
  .regex(/^[A-Za-z0-9_]+$/)
  .transform((value) => value.toLowerCase());

export const emailSchema = z
  .string()
  .trim()
  .email()
  .max(254)
  .transform((value) => value.toLowerCase());

export const registerSchema = z.object({
  username: usernameSchema,
  email: emailSchema,
  password: z.string().min(10).max(128),
});

export const loginSchema = z.object({
  username: usernameSchema,
  password: z.string().min(1).max(128),
});

export const resendVerificationSchema = loginSchema;
export const verifyEmailSchema = z.object({ token: z.string().trim().min(20).max(200) });
export const forgotPasswordSchema = z.object({ email: emailSchema });
export const resetPasswordSchema = z.object({
  token: z.string().trim().min(20).max(200),
  password: z.string().min(10).max(128),
});

export const invitationSchema = z.object({ recipientUsername: usernameSchema });
export const blockUserSchema = z.object({ username: usernameSchema });
export const reportUserSchema = z.object({
  username: usernameSchema,
  invitationId: z.string().uuid().optional(),
  reason: z.enum(["harassment", "spam", "inappropriate_content", "other"]),
  details: z.string().trim().min(5).max(500),
});
export const invitationIdSchema = z.string().uuid();

export const tokenRequestSchema = z.object({
  roomName: z.string().trim().min(3).max(48).regex(/^[A-Za-z0-9_-]+$/),
  displayName: z.string().trim().min(2).max(40),
});
