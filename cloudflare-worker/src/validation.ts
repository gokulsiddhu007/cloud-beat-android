const AUDIO_EXTENSIONS: Record<string, string> = {
  "audio/mpeg": "mp3",
  "audio/mp3": "mp3",
  "audio/mp4": "m4a",
  "audio/x-m4a": "m4a",
  "audio/m4a": "m4a",
  "audio/aac": "aac",
  "audio/flac": "flac",
  "audio/x-flac": "flac",
  "audio/ogg": "ogg",
  "audio/opus": "opus",
  "audio/wav": "wav",
  "audio/x-wav": "wav",
  "audio/webm": "webm",
};

const ALLOWED_AUDIO_EXT_SET = new Set([
  "mp3",
  "m4a",
  "aac",
  "flac",
  "ogg",
  "opus",
  "wav",
  "webm",
]);

const IMAGE_EXTENSIONS: Record<string, string> = {
  "image/jpeg": "jpg",
  "image/jpg": "jpg",
  "image/png": "png",
  "image/webp": "webp",
};

const ALLOWED_IMAGE_EXT_SET = new Set(["jpg", "jpeg", "png", "webp"]);

export function sanitizeText(value: unknown, fallback: string, maxLen: number): string {
  if (typeof value !== "string") {
    return fallback;
  }
  const cleaned = value.trim().slice(0, maxLen);
  return cleaned.length > 0 ? cleaned : fallback;
}

export function sanitizeDurationMs(value: unknown): number {
  const num =
    typeof value === "number"
      ? value
      : typeof value === "string"
        ? Number.parseInt(value, 10)
        : 0;
  if (!Number.isFinite(num) || num < 0) {
    return 0;
  }
  // Cap at 24 hours per track to prevent garbage values
  return Math.min(Math.trunc(num), 24 * 60 * 60 * 1000);
}

export function resolveAudioType(
  fileName: string,
  mimeType: string
): { extension: string; contentType: string } | null {
  const normalizedMime = mimeType.toLowerCase().split(";")[0].trim();
  const mappedExt = AUDIO_EXTENSIONS[normalizedMime];
  if (mappedExt) {
    return {
      extension: mappedExt,
      contentType: normalizedMime === "audio/mp3" ? "audio/mpeg" : normalizedMime,
    };
  }
  const nameExt = fileName.includes(".")
    ? fileName.split(".").pop()?.toLowerCase() ?? ""
    : "";
  if (ALLOWED_AUDIO_EXT_SET.has(nameExt)) {
    const inferredMime: Record<string, string> = {
      mp3: "audio/mpeg",
      m4a: "audio/mp4",
      aac: "audio/aac",
      flac: "audio/flac",
      ogg: "audio/ogg",
      opus: "audio/opus",
      wav: "audio/wav",
      webm: "audio/webm",
    };
    return {
      extension: nameExt,
      contentType: inferredMime[nameExt] ?? "application/octet-stream",
    };
  }
  return null;
}

export function resolveImageType(
  fileName: string,
  mimeType: string
): { extension: string; contentType: string } | null {
  const normalizedMime = mimeType.toLowerCase().split(";")[0].trim();
  const mappedExt = IMAGE_EXTENSIONS[normalizedMime];
  if (mappedExt) {
    return {
      extension: mappedExt,
      contentType: normalizedMime === "image/jpg" ? "image/jpeg" : normalizedMime,
    };
  }
  const nameExt = fileName.includes(".")
    ? fileName.split(".").pop()?.toLowerCase() ?? ""
    : "";
  if (ALLOWED_IMAGE_EXT_SET.has(nameExt)) {
    const ext = nameExt === "jpeg" ? "jpg" : nameExt;
    return {
      extension: ext,
      contentType: ext === "jpg" ? "image/jpeg" : `image/${ext}`,
    };
  }
  return null;
}

export function isValidId(id: string): boolean {
  return /^[a-zA-Z0-9_-]{6,64}$/.test(id);
}

export function stripFileExtension(fileName: string): string {
  const base = fileName.split("/").pop()?.split("\\").pop() ?? fileName;
  const idx = base.lastIndexOf(".");
  return idx > 0 ? base.slice(0, idx) : base;
}
