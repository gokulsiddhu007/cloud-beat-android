import type { ByteRange } from "./types.ts";

/**
 * Parses a single HTTP byte Range header (e.g. "bytes=0-1023", "bytes=1024-", "bytes=-512").
 * Returns:
 *   - ByteRange when valid and satisfiable
 *   - "unsatisfiable" when syntactically valid or out of bounds for totalSize
 *   - null when no Range header is present
 */
export function parseRangeHeader(
  rangeHeader: string | null,
  totalSize: number
): ByteRange | "unsatisfiable" | null {
  if (!rangeHeader) {
    return null;
  }
  const trimmed = rangeHeader.trim();
  if (!trimmed.toLowerCase().startsWith("bytes=")) {
    return "unsatisfiable";
  }

  const spec = trimmed.slice(6).trim();
  // Only handle single-range requests (standard for audio streaming)
  if (!spec || spec.includes(",")) {
    return "unsatisfiable";
  }

  const match = /^(\d*)-(\d*)$/.exec(spec);
  if (!match) {
    return "unsatisfiable";
  }

  const [, startStr, endStr] = match;
  if (!startStr && !endStr) {
    return "unsatisfiable";
  }
  if (totalSize <= 0) {
    return "unsatisfiable";
  }

  let start: number;
  let end: number;

  if (!startStr && endStr) {
    // Suffix byte range: bytes=-500
    const suffixLength = Number.parseInt(endStr, 10);
    if (!Number.isFinite(suffixLength) || suffixLength <= 0) {
      return "unsatisfiable";
    }
    start = Math.max(0, totalSize - suffixLength);
    end = totalSize - 1;
  } else {
    start = Number.parseInt(startStr, 10);
    if (!Number.isFinite(start) || start < 0 || start >= totalSize) {
      return "unsatisfiable";
    }
    if (!endStr) {
      end = totalSize - 1;
    } else {
      end = Number.parseInt(endStr, 10);
      if (!Number.isFinite(end) || end < start) {
        return "unsatisfiable";
      }
      end = Math.min(end, totalSize - 1);
    }
  }

  return {
    offset: start,
    end,
    length: end - start + 1,
  };
}
