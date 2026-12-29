import assert from "node:assert/strict";
import test from "node:test";
import { authorizeRequest } from "../src/auth.ts";
import { findMatchingTrack, normalizeForMatch } from "../src/importer.ts";
import { parseRangeHeader } from "../src/range.ts";
import type { Env } from "../src/types.ts";
import {
  isValidId,
  resolveAudioType,
  resolveImageType,
  sanitizeDurationMs,
  sanitizeText,
  stripFileExtension,
} from "../src/validation.ts";

test("parseRangeHeader handles standard, open-ended, suffix, and invalid ranges", () => {
  assert.equal(parseRangeHeader(null, 1000), null);
  assert.deepEqual(parseRangeHeader("bytes=0-99", 1000), {
    offset: 0,
    end: 99,
    length: 100,
  });
  assert.deepEqual(parseRangeHeader("bytes=500-", 1000), {
    offset: 500,
    end: 999,
    length: 500,
  });
  assert.deepEqual(parseRangeHeader("bytes=-128", 1000), {
    offset: 872,
    end: 999,
    length: 128,
  });
  assert.deepEqual(parseRangeHeader("bytes=900-5000", 1000), {
    offset: 900,
    end: 999,
    length: 100,
  });
  assert.equal(parseRangeHeader("bytes=1000-1200", 1000), "unsatisfiable");
  assert.equal(parseRangeHeader("bytes=500-400", 1000), "unsatisfiable");
  assert.equal(parseRangeHeader("bytes=0-10, 20-30", 1000), "unsatisfiable");
  assert.equal(parseRangeHeader("items=0-10", 1000), "unsatisfiable");
});

test("validation helpers accept supported media formats and reject unsafe input", () => {
  assert.deepEqual(resolveAudioType("song.mp3", "audio/mpeg"), {
    extension: "mp3",
    contentType: "audio/mpeg",
  });
  assert.deepEqual(resolveAudioType("track.m4a", ""), {
    extension: "m4a",
    contentType: "audio/mp4",
  });
  assert.equal(resolveAudioType("script.exe", "application/octet-stream"), null);

  assert.deepEqual(resolveImageType("cover.jpg", "image/jpeg"), {
    extension: "jpg",
    contentType: "image/jpeg",
  });
  assert.equal(resolveImageType("cover.svg", "image/svg+xml"), null);

  assert.equal(sanitizeText("  Hello  ", "Fallback", 10), "Hello");
  assert.equal(sanitizeText("   ", "Fallback", 10), "Fallback");
  assert.equal(sanitizeDurationMs("185000"), 185000);
  assert.equal(sanitizeDurationMs(-5), 0);
  assert.equal(isValidId("550e8400-e29b-41d4-a716-446655440000"), true);
  assert.equal(isValidId("../etc/passwd"), false);
  assert.equal(stripFileExtension("My Song.final.mp3"), "My Song.final");
});

test("authorizeRequest enforces API_KEY and honors ALLOW_PUBLIC_READ for reads only", async () => {
  const baseEnv = {
    API_KEY: "super-secret-key",
    ALLOW_PUBLIC_READ: "false",
    ALLOW_UNAUTHENTICATED_DEV: "false",
  } as Env;

  const noHeader = new Request("https://example.com/api/tracks");
  assert.equal((await authorizeRequest(noHeader, baseEnv, true)).status, 401);

  const badHeader = new Request("https://example.com/api/tracks", {
    headers: { Authorization: "Bearer wrong" },
  });
  assert.equal((await authorizeRequest(badHeader, baseEnv, true)).status, 403);

  const goodHeader = new Request("https://example.com/api/tracks", {
    headers: { Authorization: "Bearer super-secret-key" },
  });
  assert.equal((await authorizeRequest(goodHeader, baseEnv, true)).allowed, true);

  const publicReadEnv = { ...baseEnv, ALLOW_PUBLIC_READ: "true" };
  assert.equal((await authorizeRequest(noHeader, publicReadEnv, true)).allowed, true);
  assert.equal((await authorizeRequest(noHeader, publicReadEnv, false)).status, 401);

  const missingKeyEnv = { ...baseEnv, API_KEY: "" };
  assert.equal((await authorizeRequest(noHeader, missingKeyEnv, false)).status, 503);
});

test("findMatchingTrack matches Spotify variants, featured tags, and rejects ambiguous titles", () => {
  assert.equal(normalizeForMatch("Blinding Lights (Remastered 2020)"), "blinding lights");
  assert.equal(normalizeForMatch("Song Title [Radio Edit]"), "song title");
  assert.equal(normalizeForMatch("Café del Mar feat. Someone"), "cafe del mar");

  const catalog = [
    { id: "t1", title: "Midnight Drive", artist: "Luna Vance", duration_ms: 222000 },
    { id: "t2", title: "Echo", artist: "Artist A", duration_ms: 180000 },
    { id: "t3", title: "Echo", artist: "Artist B", duration_ms: 195000 },
  ];

  // Strips (feat. ...) and matches primary artist from multi-artist Exportify string
  assert.equal(
    findMatchingTrack(
      { title: "Midnight Drive (feat. Kairo)", artist: "Luna Vance, Kairo" },
      catalog
    )?.id,
    "t1"
  );
  // Ambiguous duplicate title without artist must not guess
  assert.equal(
    findMatchingTrack({ title: "Echo", artist: "Unknown Artist" }, catalog),
    null
  );
  // Disambiguates when artist matches
  assert.equal(
    findMatchingTrack({ title: "Echo", artist: "Artist B" }, catalog)?.id,
    "t3"
  );
});
