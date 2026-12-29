import type { TrackRow } from "./types.ts";

export interface ImportedTrackInput {
  title: string;
  artist?: string;
  album?: string;
  durationMs?: number;
}

export function normalizeForMatch(value: string): string {
  return value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    // Strip common parenthetical/bracketed tags like (feat. X), [Remastered], (Radio Edit)
    .replace(/\((?:feat\.?|ft\.?|remaster(?:ed)?|radio edit|explicit|clean|deluxe|official|live|audio|lyric(?:s)?|version)[^)]*\)/g, " ")
    .replace(/\[[^\]]*\]/g, " ")
    .replace(/\b(?:feat|ft)\.?\s+.+$/g, " ")
    .replace(/\s*-\s*(?:remaster(?:ed)?|radio edit|single version|bonus track|live|mono|stereo).*$/g, " ")
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}

export function primaryArtist(artist: string): string {
  const first = artist.split(/[,;&/]/)[0] ?? artist;
  return normalizeForMatch(first);
}

export function findMatchingTrack(
  item: ImportedTrackInput,
  tracks: Pick<TrackRow, "id" | "title" | "artist" | "duration_ms">[]
): Pick<TrackRow, "id" | "title" | "artist" | "duration_ms"> | null {
  const targetTitle = normalizeForMatch(item.title);
  if (!targetTitle) return null;

  const targetArtist = normalizeForMatch(item.artist ?? "");
  const targetPrimaryArtist = primaryArtist(item.artist ?? "");

  // 1. Exact normalized title + exact artist match
  if (targetArtist) {
    const exact = tracks.find(
      (t) =>
        normalizeForMatch(t.title) === targetTitle &&
        normalizeForMatch(t.artist) === targetArtist
    );
    if (exact) return exact;
  }

  // 2. Exact normalized title + primary artist overlap
  if (targetPrimaryArtist && targetPrimaryArtist !== "unknown artist") {
    const artistOverlap = tracks.find((t) => {
      if (normalizeForMatch(t.title) !== targetTitle) return false;
      const trackArtist = normalizeForMatch(t.artist);
      return (
        trackArtist.includes(targetPrimaryArtist) ||
        targetArtist.includes(trackArtist)
      );
    });
    if (artistOverlap) return artistOverlap;
  }

  // 3. Unique normalized title match when artist is blank/unknown or absent
  const titleMatches = tracks.filter(
    (t) => normalizeForMatch(t.title) === targetTitle
  );
  if (
    titleMatches.length === 1 &&
    (!targetArtist || targetArtist === "unknown artist")
  ) {
    return titleMatches[0];
  }

  return null;
}
