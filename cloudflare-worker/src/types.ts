export interface Env {
  AUDIO_BUCKET: R2Bucket;
  DB: D1Database;
  API_KEY?: string;
  ALLOW_PUBLIC_READ?: string;
  ALLOW_UNAUTHENTICATED_DEV?: string;
  MAX_UPLOAD_MB?: string;
}

export interface TrackRow {
  id: string;
  title: string;
  artist: string;
  album: string;
  genre: string;
  duration_ms: number;
  audio_key: string;
  cover_key: string | null;
  mime_type: string;
  file_size_bytes: number;
  lyrics: string;
  is_liked: number;
  play_count: number;
  last_played_at: string | null;
  created_at: string;
}

export interface TrackDto {
  id: string;
  title: string;
  artist: string;
  album: string;
  genre: string;
  durationMs: number;
  mimeType: string;
  fileSizeBytes: number;
  streamUrl: string;
  coverUrl: string | null;
  lyrics: string;
  isLiked: boolean;
  playCount: number;
  lastPlayedAt: string | null;
  createdAt: string;
}

export interface PlaylistRow {
  id: string;
  name: string;
  description: string;
  created_at: string;
  updated_at: string;
}

export interface MissingTrackRow {
  id: string;
  playlist_id: string;
  title: string;
  artist: string;
  album: string;
  duration_ms: number;
  source: string;
  added_at: string;
}

export interface MissingTrackDto {
  id: string;
  playlistId: string;
  title: string;
  artist: string;
  album: string;
  durationMs: number;
  source: string;
  addedAt: string;
}

export interface PlaylistDto {
  id: string;
  name: string;
  description: string;
  trackIds: string[];
  trackCount: number;
  missingTracks: MissingTrackDto[];
  coverUrl: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ByteRange {
  offset: number;
  length: number;
  end: number;
}
