import { authorizeRequest } from "./auth.ts";
import { findMatchingTrack } from "./importer.ts";
import { parseRangeHeader } from "./range.ts";
import type {
  Env,
  MissingTrackDto,
  MissingTrackRow,
  PlaylistDto,
  PlaylistRow,
  TrackDto,
  TrackRow,
} from "./types.ts";
import {
  isValidId,
  resolveAudioType,
  resolveImageType,
  sanitizeDurationMs,
  sanitizeText,
  stripFileExtension,
} from "./validation.ts";

const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, HEAD, POST, PATCH, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Authorization, Content-Type, Range",
  "Access-Control-Expose-Headers": "Accept-Ranges, Content-Length, Content-Range, ETag",
};

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...CORS_HEADERS,
    },
  });
}

function errorJson(message: string, status: number): Response {
  return json({ ok: false, error: message }, status);
}

function toTrackDto(row: TrackRow, origin: string): TrackDto {
  return {
    id: row.id,
    title: row.title,
    artist: row.artist,
    album: row.album,
    genre: row.genre,
    durationMs: row.duration_ms,
    mimeType: row.mime_type,
    fileSizeBytes: row.file_size_bytes,
    streamUrl: `${origin}/api/tracks/${row.id}/stream`,
    coverUrl: row.cover_key ? `${origin}/api/tracks/${row.id}/cover` : null,
    lyrics: row.lyrics ?? "",
    isLiked: row.is_liked === 1,
    playCount: row.play_count ?? 0,
    lastPlayedAt: row.last_played_at,
    createdAt: row.created_at,
  };
}

async function listTracks(
  request: Request,
  env: Env,
  origin: string
): Promise<Response> {
  const url = new URL(request.url);
  const q = (url.searchParams.get("q") ?? "").trim().toLowerCase();
  const genre = (url.searchParams.get("genre") ?? "").trim();
  const limitRaw = Number.parseInt(url.searchParams.get("limit") ?? "200", 10);
  const offsetRaw = Number.parseInt(url.searchParams.get("offset") ?? "0", 10);
  const limit = Number.isFinite(limitRaw) ? Math.min(Math.max(limitRaw, 1), 500) : 200;
  const offset = Number.isFinite(offsetRaw) ? Math.max(offsetRaw, 0) : 0;

  const conditions: string[] = [];
  const params: (string | number)[] = [];

  if (q) {
    const pattern = `%${q}%`;
    conditions.push(
      "(LOWER(title) LIKE ? OR LOWER(artist) LIKE ? OR LOWER(album) LIKE ? OR LOWER(genre) LIKE ?)"
    );
    params.push(pattern, pattern, pattern, pattern);
  }

  if (genre && genre.toLowerCase() !== "all") {
    conditions.push("LOWER(genre) = LOWER(?)");
    params.push(genre);
  }

  const whereClause = conditions.length > 0 ? `WHERE ${conditions.join(" AND ")}` : "";
  const sql = `SELECT * FROM tracks ${whereClause} ORDER BY created_at DESC LIMIT ? OFFSET ?`;
  params.push(limit, offset);

  const result = await env.DB.prepare(sql)
    .bind(...params)
    .all<TrackRow>();

  const tracks = (result.results ?? []).map((row) => toTrackDto(row, origin));
  return json({ ok: true, tracks });
}

async function getTrack(
  id: string,
  env: Env,
  origin: string
): Promise<Response> {
  if (!isValidId(id)) {
    return errorJson("Invalid track ID", 400);
  }
  const row = await env.DB.prepare("SELECT * FROM tracks WHERE id = ?")
    .bind(id)
    .first<TrackRow>();
  if (!row) {
    return errorJson("Track not found", 404);
  }
  return json({ ok: true, track: toTrackDto(row, origin) });
}

interface UploadedFile {
  name: string;
  type: string;
  size: number;
  arrayBuffer(): Promise<ArrayBuffer>;
}

function isUploadedFile(value: unknown): value is UploadedFile {
  return (
    typeof value === "object" &&
    value !== null &&
    "arrayBuffer" in value &&
    typeof (value as UploadedFile).arrayBuffer === "function" &&
    "size" in value &&
    typeof (value as UploadedFile).size === "number"
  );
}

async function uploadTrack(
  request: Request,
  env: Env,
  origin: string
): Promise<Response> {
  const contentType = request.headers.get("Content-Type") ?? "";
  if (!contentType.toLowerCase().includes("multipart/form-data")) {
    return errorJson("Expected multipart/form-data upload", 400);
  }

  const maxUploadMbRaw = Number.parseInt(env.MAX_UPLOAD_MB ?? "95", 10);
  const maxUploadMb = Number.isFinite(maxUploadMbRaw)
    ? Math.min(Math.max(maxUploadMbRaw, 1), 100)
    : 95;
  const maxAudioBytes = maxUploadMb * 1024 * 1024;
  const maxCoverBytes = 10 * 1024 * 1024;

  const formData = await request.formData();
  const audioEntry: unknown = formData.get("audio");
  if (!isUploadedFile(audioEntry)) {
    return errorJson("Missing 'audio' file field", 400);
  }

  if (audioEntry.size <= 0) {
    return errorJson("Uploaded audio file is empty", 400);
  }
  if (audioEntry.size > maxAudioBytes) {
    return errorJson(`Audio file exceeds ${maxUploadMb} MB limit`, 413);
  }

  const audioType = resolveAudioType(audioEntry.name, audioEntry.type);
  if (!audioType) {
    return errorJson(
      "Unsupported audio format. Use MP3, M4A, AAC, FLAC, OGG, OPUS, WAV, or WebM.",
      415
    );
  }

  const id = crypto.randomUUID();
  const audioKey = `tracks/${id}.${audioType.extension}`;
  let coverKey: string | null = null;
  let coverContentType: string | null = null;
  let coverFile: UploadedFile | null = null;

  const coverEntry: unknown = formData.get("cover");
  if (isUploadedFile(coverEntry) && coverEntry.size > 0) {
    if (coverEntry.size > maxCoverBytes) {
      return errorJson("Cover image exceeds 10 MB limit", 413);
    }
    const imageType = resolveImageType(coverEntry.name, coverEntry.type);
    if (!imageType) {
      return errorJson("Unsupported cover image format. Use JPG, PNG, or WebP.", 415);
    }
    coverKey = `covers/${id}.${imageType.extension}`;
    coverContentType = imageType.contentType;
    coverFile = coverEntry;
  }

  const defaultTitle = stripFileExtension(audioEntry.name) || "Untitled Track";
  const title = sanitizeText(formData.get("title"), defaultTitle, 160);
  const artist = sanitizeText(formData.get("artist"), "Unknown Artist", 120);
  const album = sanitizeText(formData.get("album"), "Single", 120);
  const genre = sanitizeText(formData.get("genre"), "Other", 60);
  const durationMs = sanitizeDurationMs(formData.get("durationMs"));
  const lyrics = sanitizeText(formData.get("lyrics"), "", 50_000);
  const createdAt = new Date().toISOString();

  await env.AUDIO_BUCKET.put(audioKey, await audioEntry.arrayBuffer(), {
    httpMetadata: {
      contentType: audioType.contentType,
      cacheControl: "public, max-age=31536000, immutable",
    },
    customMetadata: {
      trackId: id,
      title,
      artist,
    },
  });

  try {
    if (coverKey && coverFile && coverContentType) {
      await env.AUDIO_BUCKET.put(coverKey, await coverFile.arrayBuffer(), {
        httpMetadata: {
          contentType: coverContentType,
          cacheControl: "public, max-age=31536000, immutable",
        },
        customMetadata: { trackId: id },
      });
    }

    await env.DB.prepare(
      `INSERT INTO tracks (
        id, title, artist, album, genre, duration_ms, audio_key, cover_key,
        mime_type, file_size_bytes, lyrics, is_liked, play_count, last_played_at, created_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, NULL, ?)`
    )
      .bind(
        id,
        title,
        artist,
        album,
        genre,
        durationMs,
        audioKey,
        coverKey,
        audioType.contentType,
        audioEntry.size,
        lyrics,
        createdAt
      )
      .run();
  } catch (err) {
    // Roll back R2 uploads if D1 write fails so no orphan blobs remain
    await env.AUDIO_BUCKET.delete(audioKey).catch(() => {});
    if (coverKey) {
      await env.AUDIO_BUCKET.delete(coverKey).catch(() => {});
    }
    throw err;
  }

  const row: TrackRow = {
    id,
    title,
    artist,
    album,
    genre,
    duration_ms: durationMs,
    audio_key: audioKey,
    cover_key: coverKey,
    mime_type: audioType.contentType,
    file_size_bytes: audioEntry.size,
    lyrics,
    is_liked: 0,
    play_count: 0,
    last_played_at: null,
    created_at: createdAt,
  };

  // Best-effort: fill any waiting imported playlist entries matching this upload
  await reconcileMissingTracksForUpload(row, env).catch(() => {});

  return json({ ok: true, track: toTrackDto(row, origin) }, 201);
}

async function updateTrack(
  id: string,
  request: Request,
  env: Env,
  origin: string
): Promise<Response> {
  if (!isValidId(id)) {
    return errorJson("Invalid track ID", 400);
  }
  const existing = await env.DB.prepare("SELECT * FROM tracks WHERE id = ?")
    .bind(id)
    .first<TrackRow>();
  if (!existing) {
    return errorJson("Track not found", 404);
  }

  let body: Record<string, unknown>;
  try {
    body = (await request.json()) as Record<string, unknown>;
  } catch {
    return errorJson("Invalid JSON body", 400);
  }

  const title =
    body.title !== undefined
      ? sanitizeText(body.title, existing.title, 160)
      : existing.title;
  const artist =
    body.artist !== undefined
      ? sanitizeText(body.artist, existing.artist, 120)
      : existing.artist;
  const album =
    body.album !== undefined
      ? sanitizeText(body.album, existing.album, 120)
      : existing.album;
  const genre =
    body.genre !== undefined
      ? sanitizeText(body.genre, existing.genre, 60)
      : existing.genre;
  const lyrics =
    typeof body.lyrics === "string"
      ? body.lyrics.slice(0, 50_000)
      : existing.lyrics;
  const isLiked =
    typeof body.isLiked === "boolean"
      ? body.isLiked
        ? 1
        : 0
      : existing.is_liked;

  await env.DB.prepare(
    `UPDATE tracks
     SET title = ?, artist = ?, album = ?, genre = ?, lyrics = ?, is_liked = ?
     WHERE id = ?`
  )
    .bind(title, artist, album, genre, lyrics, isLiked, id)
    .run();

  const updated: TrackRow = {
    ...existing,
    title,
    artist,
    album,
    genre,
    lyrics,
    is_liked: isLiked,
  };
  return json({ ok: true, track: toTrackDto(updated, origin) });
}

async function deleteTrack(id: string, env: Env): Promise<Response> {
  if (!isValidId(id)) {
    return errorJson("Invalid track ID", 400);
  }
  const existing = await env.DB.prepare("SELECT * FROM tracks WHERE id = ?")
    .bind(id)
    .first<TrackRow>();
  if (!existing) {
    return errorJson("Track not found", 404);
  }

  await env.DB.prepare("DELETE FROM playlist_tracks WHERE track_id = ?").bind(id).run();
  await env.DB.prepare("DELETE FROM tracks WHERE id = ?").bind(id).run();
  await env.AUDIO_BUCKET.delete(existing.audio_key);
  if (existing.cover_key) {
    await env.AUDIO_BUCKET.delete(existing.cover_key);
  }
  return json({ ok: true, deletedId: id });
}

async function recordPlay(id: string, env: Env): Promise<Response> {
  if (!isValidId(id)) {
    return errorJson("Invalid track ID", 400);
  }
  const now = new Date().toISOString();
  const res = await env.DB.prepare(
    "UPDATE tracks SET play_count = play_count + 1, last_played_at = ? WHERE id = ?"
  )
    .bind(now, id)
    .run();
  if ((res.meta?.changes ?? 0) === 0) {
    return errorJson("Track not found", 404);
  }
  return json({ ok: true, playedAt: now });
}

async function streamTrack(
  id: string,
  request: Request,
  env: Env
): Promise<Response> {
  if (!isValidId(id)) {
    return errorJson("Invalid track ID", 400);
  }
  const row = await env.DB.prepare(
    "SELECT audio_key, mime_type, file_size_bytes FROM tracks WHERE id = ?"
  )
    .bind(id)
    .first<Pick<TrackRow, "audio_key" | "mime_type" | "file_size_bytes">>();

  if (!row) {
    return errorJson("Track not found", 404);
  }

  const head = await env.AUDIO_BUCKET.head(row.audio_key);
  if (!head) {
    return errorJson("Audio file missing in R2 storage", 404);
  }

  const totalSize = head.size;
  const contentType = head.httpMetadata?.contentType ?? row.mime_type ?? "audio/mpeg";
  const rangeHeader = request.headers.get("Range");
  const parsedRange = parseRangeHeader(rangeHeader, totalSize);

  const baseHeaders: Record<string, string> = {
    "Accept-Ranges": "bytes",
    "Content-Type": contentType,
    "Cache-Control": "public, max-age=31536000, immutable",
    ETag: head.httpEtag,
    ...CORS_HEADERS,
  };

  if (parsedRange === "unsatisfiable") {
    return new Response(null, {
      status: 416,
      headers: {
        ...baseHeaders,
        "Content-Range": `bytes */${totalSize}`,
      },
    });
  }

  if (request.method === "HEAD") {
    if (parsedRange) {
      return new Response(null, {
        status: 206,
        headers: {
          ...baseHeaders,
          "Content-Range": `bytes ${parsedRange.offset}-${parsedRange.end}/${totalSize}`,
          "Content-Length": String(parsedRange.length),
        },
      });
    }
    return new Response(null, {
      status: 200,
      headers: {
        ...baseHeaders,
        "Content-Length": String(totalSize),
      },
    });
  }

  if (parsedRange) {
    const object = await env.AUDIO_BUCKET.get(row.audio_key, {
      range: { offset: parsedRange.offset, length: parsedRange.length },
    });
    if (!object) {
      return errorJson("Audio file missing in R2 storage", 404);
    }
    return new Response(object.body, {
      status: 206,
      headers: {
        ...baseHeaders,
        "Content-Range": `bytes ${parsedRange.offset}-${parsedRange.end}/${totalSize}`,
        "Content-Length": String(parsedRange.length),
      },
    });
  }

  const object = await env.AUDIO_BUCKET.get(row.audio_key);
  if (!object) {
    return errorJson("Audio file missing in R2 storage", 404);
  }
  return new Response(object.body, {
    status: 200,
    headers: {
      ...baseHeaders,
      "Content-Length": String(totalSize),
    },
  });
}

async function serveCover(
  id: string,
  request: Request,
  env: Env
): Promise<Response> {
  if (!isValidId(id)) {
    return errorJson("Invalid track ID", 400);
  }
  const row = await env.DB.prepare("SELECT cover_key FROM tracks WHERE id = ?")
    .bind(id)
    .first<Pick<TrackRow, "cover_key">>();
  if (!row?.cover_key) {
    return errorJson("Cover image not found", 404);
  }

  if (request.method === "HEAD") {
    const headObj = await env.AUDIO_BUCKET.head(row.cover_key);
    if (!headObj) {
      return errorJson("Cover image missing in R2 storage", 404);
    }
    return new Response(null, {
      status: 200,
      headers: {
        "Content-Type": headObj.httpMetadata?.contentType ?? "image/jpeg",
        "Content-Length": String(headObj.size),
        "Cache-Control": "public, max-age=31536000, immutable",
        ETag: headObj.httpEtag,
        ...CORS_HEADERS,
      },
    });
  }

  const object = await env.AUDIO_BUCKET.get(row.cover_key);
  if (!object) {
    return errorJson("Cover image missing in R2 storage", 404);
  }
  return new Response(object.body, {
    status: 200,
    headers: {
      "Content-Type": object.httpMetadata?.contentType ?? "image/jpeg",
      "Content-Length": String(object.size),
      "Cache-Control": "public, max-age=31536000, immutable",
      ETag: object.httpEtag,
      ...CORS_HEADERS,
    },
  });
}

function toMissingTrackDto(row: MissingTrackRow): MissingTrackDto {
  return {
    id: row.id,
    playlistId: row.playlist_id,
    title: row.title,
    artist: row.artist,
    album: row.album,
    durationMs: row.duration_ms,
    source: row.source,
    addedAt: row.added_at,
  };
}

async function reconcileMissingTracksForUpload(
  uploaded: TrackRow,
  env: Env
): Promise<void> {
  const missingRes = await env.DB.prepare(
    "SELECT * FROM playlist_missing_tracks"
  ).all<MissingTrackRow>();
  const rows = missingRes.results ?? [];
  if (rows.length === 0) return;

  const now = new Date().toISOString();
  for (const missing of rows) {
    const match = findMatchingTrack(
      {
        title: missing.title,
        artist: missing.artist,
        album: missing.album,
        durationMs: missing.duration_ms,
      },
      [uploaded]
    );
    if (!match) continue;

    const maxPos = await env.DB.prepare(
      "SELECT COALESCE(MAX(position), -1) AS max_pos FROM playlist_tracks WHERE playlist_id = ?"
    )
      .bind(missing.playlist_id)
      .first<{ max_pos: number }>();

    await env.DB.prepare(
      `INSERT OR IGNORE INTO playlist_tracks (playlist_id, track_id, position, added_at)
       VALUES (?, ?, ?, ?)`
    )
      .bind(missing.playlist_id, uploaded.id, (maxPos?.max_pos ?? -1) + 1, now)
      .run();
    await env.DB.prepare("DELETE FROM playlist_missing_tracks WHERE id = ?")
      .bind(missing.id)
      .run();
    await env.DB.prepare("UPDATE playlists SET updated_at = ? WHERE id = ?")
      .bind(now, missing.playlist_id)
      .run();
  }
}

async function listPlaylists(env: Env, origin: string): Promise<Response> {
  const playlistsRes = await env.DB.prepare(
    "SELECT * FROM playlists ORDER BY updated_at DESC"
  ).all<PlaylistRow>();
  const linksRes = await env.DB.prepare(
    `SELECT pt.playlist_id, pt.track_id, t.cover_key
     FROM playlist_tracks pt
     LEFT JOIN tracks t ON t.id = pt.track_id
     ORDER BY pt.playlist_id ASC, pt.position ASC, pt.added_at ASC`
  ).all<{ playlist_id: string; track_id: string; cover_key: string | null }>();

  // Gracefully return [] if an older D1 instance has not run the updated schema.sql yet
  const missingByPlaylist = new Map<string, MissingTrackDto[]>();
  try {
    const missingRes = await env.DB.prepare(
      "SELECT * FROM playlist_missing_tracks ORDER BY playlist_id ASC, added_at ASC"
    ).all<MissingTrackRow>();
    for (const row of missingRes.results ?? []) {
      const list = missingByPlaylist.get(row.playlist_id) ?? [];
      list.push(toMissingTrackDto(row));
      missingByPlaylist.set(row.playlist_id, list);
    }
  } catch {
    // Table optional until schema migration is applied
  }

  const trackIdsByPlaylist = new Map<string, string[]>();
  const coverByPlaylist = new Map<string, string>();
  for (const link of linksRes.results ?? []) {
    const arr = trackIdsByPlaylist.get(link.playlist_id) ?? [];
    arr.push(link.track_id);
    trackIdsByPlaylist.set(link.playlist_id, arr);
    if (!coverByPlaylist.has(link.playlist_id) && link.cover_key) {
      coverByPlaylist.set(
        link.playlist_id,
        `${origin}/api/tracks/${link.track_id}/cover`
      );
    }
  }

  const playlists: PlaylistDto[] = (playlistsRes.results ?? []).map((row) => {
    const trackIds = trackIdsByPlaylist.get(row.id) ?? [];
    return {
      id: row.id,
      name: row.name,
      description: row.description,
      trackIds,
      trackCount: trackIds.length,
      missingTracks: missingByPlaylist.get(row.id) ?? [],
      coverUrl: coverByPlaylist.get(row.id) ?? null,
      createdAt: row.created_at,
      updatedAt: row.updated_at,
    };
  });

  return json({ ok: true, playlists });
}

async function importPlaylist(
  request: Request,
  env: Env,
  origin: string
): Promise<Response> {
  let body: Record<string, unknown>;
  try {
    body = (await request.json()) as Record<string, unknown>;
  } catch {
    return errorJson("Invalid JSON body", 400);
  }

  const name = sanitizeText(body.name, "Imported Spotify Playlist", 100);
  const description = sanitizeText(
    body.description,
    "Imported from Spotify playlist metadata",
    400
  );
  const source = sanitizeText(body.source, "spotify-import", 40);
  const rawItems = Array.isArray(body.items) ? body.items : [];
  if (rawItems.length === 0) {
    return errorJson("No tracks provided to import", 400);
  }
  if (rawItems.length > 1000) {
    return errorJson("Maximum 1,000 tracks per import", 400);
  }

  const existingTracksRes = await env.DB.prepare(
    "SELECT id, title, artist, duration_ms, cover_key FROM tracks"
  ).all<Pick<TrackRow, "id" | "title" | "artist" | "duration_ms" | "cover_key">>();
  const existingTracks = existingTracksRes.results ?? [];

  const playlistId = crypto.randomUUID();
  const now = new Date().toISOString();

  await env.DB.prepare(
    "INSERT INTO playlists (id, name, description, created_at, updated_at) VALUES (?, ?, ?, ?, ?)"
  )
    .bind(playlistId, name, description, now, now)
    .run();

  const matchedIds: string[] = [];
  const matchedSet = new Set<string>();
  const missingDtos: MissingTrackDto[] = [];
  let coverUrl: string | null = null;
  let position = 0;

  for (const entry of rawItems) {
    if (typeof entry !== "object" || entry === null) continue;
    const obj = entry as Record<string, unknown>;
    const title = sanitizeText(obj.title, "", 160);
    if (!title) continue;
    const artist = sanitizeText(obj.artist, "Unknown Artist", 160);
    const album = sanitizeText(obj.album, "", 160);
    const durationMs = sanitizeDurationMs(obj.durationMs);

    const matched = findMatchingTrack(
      { title, artist, album, durationMs },
      existingTracks
    );

    if (matched) {
      if (!matchedSet.has(matched.id)) {
        matchedSet.add(matched.id);
        matchedIds.push(matched.id);
        await env.DB.prepare(
          `INSERT OR IGNORE INTO playlist_tracks (playlist_id, track_id, position, added_at)
           VALUES (?, ?, ?, ?)`
        )
          .bind(playlistId, matched.id, position++, now)
          .run();
        const fullMatch = existingTracks.find((t) => t.id === matched.id);
        if (!coverUrl && fullMatch?.cover_key) {
          coverUrl = `${origin}/api/tracks/${matched.id}/cover`;
        }
      }
    } else {
      const missingId = crypto.randomUUID();
      await env.DB.prepare(
        `INSERT INTO playlist_missing_tracks
         (id, playlist_id, title, artist, album, duration_ms, source, added_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
      )
        .bind(missingId, playlistId, title, artist, album, durationMs, source, now)
        .run();
      missingDtos.push({
        id: missingId,
        playlistId,
        title,
        artist,
        album,
        durationMs,
        source,
        addedAt: now,
      });
    }
  }

  const playlist: PlaylistDto = {
    id: playlistId,
    name,
    description,
    trackIds: matchedIds,
    trackCount: matchedIds.length,
    missingTracks: missingDtos,
    coverUrl,
    createdAt: now,
    updatedAt: now,
  };

  return json(
    {
      ok: true,
      playlist,
      matchedCount: matchedIds.length,
      missingCount: missingDtos.length,
    },
    201
  );
}

async function removeMissingTrack(
  playlistId: string,
  missingId: string,
  env: Env
): Promise<Response> {
  if (!isValidId(playlistId) || !isValidId(missingId)) {
    return errorJson("Invalid playlist or missing track ID", 400);
  }
  await env.DB.prepare(
    "DELETE FROM playlist_missing_tracks WHERE playlist_id = ? AND id = ?"
  )
    .bind(playlistId, missingId)
    .run();
  return json({ ok: true, playlistId, missingId });
}

async function createPlaylist(request: Request, env: Env): Promise<Response> {
  let body: Record<string, unknown>;
  try {
    body = (await request.json()) as Record<string, unknown>;
  } catch {
    return errorJson("Invalid JSON body", 400);
  }

  const name = sanitizeText(body.name, "", 100);
  if (!name) {
    return errorJson("Playlist name is required", 400);
  }
  const description = sanitizeText(body.description, "", 400);
  const id = crypto.randomUUID();
  const now = new Date().toISOString();

  await env.DB.prepare(
    "INSERT INTO playlists (id, name, description, created_at, updated_at) VALUES (?, ?, ?, ?, ?)"
  )
    .bind(id, name, description, now, now)
    .run();

  const playlist: PlaylistDto = {
    id,
    name,
    description,
    trackIds: [],
    trackCount: 0,
    missingTracks: [],
    coverUrl: null,
    createdAt: now,
    updatedAt: now,
  };
  return json({ ok: true, playlist }, 201);
}

async function updatePlaylist(
  id: string,
  request: Request,
  env: Env
): Promise<Response> {
  if (!isValidId(id)) {
    return errorJson("Invalid playlist ID", 400);
  }
  const existing = await env.DB.prepare("SELECT * FROM playlists WHERE id = ?")
    .bind(id)
    .first<PlaylistRow>();
  if (!existing) {
    return errorJson("Playlist not found", 404);
  }

  let body: Record<string, unknown>;
  try {
    body = (await request.json()) as Record<string, unknown>;
  } catch {
    return errorJson("Invalid JSON body", 400);
  }

  const name =
    body.name !== undefined
      ? sanitizeText(body.name, existing.name, 100)
      : existing.name;
  const description =
    body.description !== undefined
      ? sanitizeText(body.description, existing.description, 400)
      : existing.description;
  const now = new Date().toISOString();

  await env.DB.prepare(
    "UPDATE playlists SET name = ?, description = ?, updated_at = ? WHERE id = ?"
  )
    .bind(name, description, now, id)
    .run();

  return json({
    ok: true,
    playlist: {
      id,
      name,
      description,
      updatedAt: now,
    },
  });
}

async function deletePlaylist(id: string, env: Env): Promise<Response> {
  if (!isValidId(id)) {
    return errorJson("Invalid playlist ID", 400);
  }
  await env.DB.prepare("DELETE FROM playlist_missing_tracks WHERE playlist_id = ?")
    .bind(id)
    .run()
    .catch(() => {});
  await env.DB.prepare("DELETE FROM playlist_tracks WHERE playlist_id = ?")
    .bind(id)
    .run();
  const res = await env.DB.prepare("DELETE FROM playlists WHERE id = ?")
    .bind(id)
    .run();
  if ((res.meta?.changes ?? 0) === 0) {
    return errorJson("Playlist not found", 404);
  }
  return json({ ok: true, deletedId: id });
}

async function addTrackToPlaylist(
  playlistId: string,
  request: Request,
  env: Env
): Promise<Response> {
  if (!isValidId(playlistId)) {
    return errorJson("Invalid playlist ID", 400);
  }
  let body: Record<string, unknown>;
  try {
    body = (await request.json()) as Record<string, unknown>;
  } catch {
    return errorJson("Invalid JSON body", 400);
  }
  const trackId = typeof body.trackId === "string" ? body.trackId.trim() : "";
  if (!isValidId(trackId)) {
    return errorJson("Invalid trackId", 400);
  }

  const [playlist, track] = await Promise.all([
    env.DB.prepare("SELECT id FROM playlists WHERE id = ?").bind(playlistId).first(),
    env.DB.prepare("SELECT id FROM tracks WHERE id = ?").bind(trackId).first(),
  ]);
  if (!playlist) return errorJson("Playlist not found", 404);
  if (!track) return errorJson("Track not found", 404);

  const maxPos = await env.DB.prepare(
    "SELECT COALESCE(MAX(position), -1) AS max_pos FROM playlist_tracks WHERE playlist_id = ?"
  )
    .bind(playlistId)
    .first<{ max_pos: number }>();

  const nextPos = (maxPos?.max_pos ?? -1) + 1;
  const now = new Date().toISOString();

  await env.DB.prepare(
    `INSERT OR IGNORE INTO playlist_tracks (playlist_id, track_id, position, added_at)
     VALUES (?, ?, ?, ?)`
  )
    .bind(playlistId, trackId, nextPos, now)
    .run();
  await env.DB.prepare("UPDATE playlists SET updated_at = ? WHERE id = ?")
    .bind(now, playlistId)
    .run();

  return json({ ok: true, playlistId, trackId }, 201);
}

async function removeTrackFromPlaylist(
  playlistId: string,
  trackId: string,
  env: Env
): Promise<Response> {
  if (!isValidId(playlistId) || !isValidId(trackId)) {
    return errorJson("Invalid playlist or track ID", 400);
  }
  await env.DB.prepare(
    "DELETE FROM playlist_tracks WHERE playlist_id = ? AND track_id = ?"
  )
    .bind(playlistId, trackId)
    .run();
  await env.DB.prepare("UPDATE playlists SET updated_at = ? WHERE id = ?")
    .bind(new Date().toISOString(), playlistId)
    .run();
  return json({ ok: true, playlistId, trackId });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";
    const method = request.method.toUpperCase();
    const origin = url.origin;

    try {
      // Lightweight public liveness endpoint
      if (path === "/health" && (method === "GET" || method === "HEAD")) {
        return json({
          ok: true,
          service: "cloud-beat-worker",
          version: "1.0.0",
          authRequired: Boolean(env.API_KEY?.trim()),
          publicRead: env.ALLOW_PUBLIC_READ === "true",
        });
      }

      const isReadOp = method === "GET" || method === "HEAD";
      const isDetailedHealth = path === "/api/health";
      const auth = await authorizeRequest(
        request,
        env,
        isReadOp && !isDetailedHealth
      );
      if (!auth.allowed) {
        return errorJson(auth.error ?? "Unauthorized", auth.status ?? 401);
      }

      if (path === "/api/health" && method === "GET") {
        const [trackCount, playlistCount] = await Promise.all([
          env.DB.prepare("SELECT COUNT(*) AS count FROM tracks").first<{ count: number }>(),
          env.DB.prepare("SELECT COUNT(*) AS count FROM playlists").first<{ count: number }>(),
        ]);
        return json({
          ok: true,
          service: "cloud-beat-worker",
          version: "1.0.0",
          trackCount: trackCount?.count ?? 0,
          playlistCount: playlistCount?.count ?? 0,
        });
      }

      // Tracks collection
      if (path === "/api/tracks") {
        if (method === "GET") return await listTracks(request, env, origin);
        if (method === "POST") return await uploadTrack(request, env, origin);
      }

      // Track sub-routes
      const streamMatch = /^\/api\/tracks\/([^/]+)\/stream$/.exec(path);
      if (streamMatch && (method === "GET" || method === "HEAD")) {
        return await streamTrack(streamMatch[1], request, env);
      }

      const coverMatch = /^\/api\/tracks\/([^/]+)\/cover$/.exec(path);
      if (coverMatch && (method === "GET" || method === "HEAD")) {
        return await serveCover(coverMatch[1], request, env);
      }

      const playMatch = /^\/api\/tracks\/([^/]+)\/play$/.exec(path);
      if (playMatch && method === "POST") {
        return await recordPlay(playMatch[1], env);
      }

      const trackMatch = /^\/api\/tracks\/([^/]+)$/.exec(path);
      if (trackMatch) {
        const id = trackMatch[1];
        if (method === "GET") return await getTrack(id, env, origin);
        if (method === "PATCH") return await updateTrack(id, request, env, origin);
        if (method === "DELETE") return await deleteTrack(id, env);
      }

      // Playlists collection
      if (path === "/api/playlists/import" && method === "POST") {
        return await importPlaylist(request, env, origin);
      }

      if (path === "/api/playlists") {
        if (method === "GET") return await listPlaylists(env, origin);
        if (method === "POST") return await createPlaylist(request, env);
      }

      const playlistMissingRemoveMatch =
        /^\/api\/playlists\/([^/]+)\/missing\/([^/]+)$/.exec(path);
      if (playlistMissingRemoveMatch && method === "DELETE") {
        return await removeMissingTrack(
          playlistMissingRemoveMatch[1],
          playlistMissingRemoveMatch[2],
          env
        );
      }

      const playlistTrackRemoveMatch =
        /^\/api\/playlists\/([^/]+)\/tracks\/([^/]+)$/.exec(path);
      if (playlistTrackRemoveMatch && method === "DELETE") {
        return await removeTrackFromPlaylist(
          playlistTrackRemoveMatch[1],
          playlistTrackRemoveMatch[2],
          env
        );
      }

      const playlistTracksMatch = /^\/api\/playlists\/([^/]+)\/tracks$/.exec(path);
      if (playlistTracksMatch && method === "POST") {
        return await addTrackToPlaylist(playlistTracksMatch[1], request, env);
      }

      const playlistMatch = /^\/api\/playlists\/([^/]+)$/.exec(path);
      if (playlistMatch) {
        const id = playlistMatch[1];
        if (method === "PATCH") return await updatePlaylist(id, request, env);
        if (method === "DELETE") return await deletePlaylist(id, env);
      }

      return errorJson(`Route not found: ${method} ${path}`, 404);
    } catch (err) {
      const message = err instanceof Error ? err.message : "Internal server error";
      console.error("Worker error:", message);
      return errorJson("Internal server error", 500);
    }
  },
};
