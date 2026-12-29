import type { Env } from "./types.ts";

export interface AuthResult {
  allowed: boolean;
  status?: number;
  error?: string;
}

function timingSafeEqualBytes(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) {
    return false;
  }
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

async function sha256(value: string): Promise<Uint8Array> {
  const data = new TextEncoder().encode(value);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return new Uint8Array(digest);
}

export async function authorizeRequest(
  request: Request,
  env: Env,
  isReadOperation: boolean
): Promise<AuthResult> {
  const configuredKey = env.API_KEY?.trim() ?? "";
  const allowPublicRead = env.ALLOW_PUBLIC_READ === "true";
  const allowUnauthDev = env.ALLOW_UNAUTHENTICATED_DEV === "true";

  if (isReadOperation && allowPublicRead) {
    return { allowed: true };
  }

  if (!configuredKey) {
    if (allowUnauthDev) {
      return { allowed: true };
    }
    return {
      allowed: false,
      status: 503,
      error: "Server API_KEY is not configured. Run: npx wrangler secret put API_KEY",
    };
  }

  const header = request.headers.get("Authorization") ?? "";
  if (!header.startsWith("Bearer ")) {
    return {
      allowed: false,
      status: 401,
      error: "Missing Bearer Authorization header",
    };
  }

  const token = header.slice("Bearer ".length).trim();
  if (!token) {
    return {
      allowed: false,
      status: 401,
      error: "Empty Bearer token",
    };
  }

  const [expectedHash, actualHash] = await Promise.all([
    sha256(configuredKey),
    sha256(token),
  ]);

  if (!timingSafeEqualBytes(expectedHash, actualHash)) {
    return {
      allowed: false,
      status: 403,
      error: "Invalid API key",
    };
  }

  return { allowed: true };
}
