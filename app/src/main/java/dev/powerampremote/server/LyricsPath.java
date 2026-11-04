package dev.powerampremote.server;

/** Exact local-volume path mapping, never based on display metadata. */
final class LyricsPath {
    final String volume;
    final String relative;

    private LyricsPath(String volume, String relative) {
        this.volume = volume;
        this.relative = relative;
    }

    static LyricsPath parse(String powerampPath) {
        if (powerampPath == null || powerampPath.length() > 4096) return null;
        int split = powerampPath.indexOf('/');
        if (split < 1) return null;
        String volume = powerampPath.substring(0, split);
        String relative = powerampPath.substring(split + 1);
        if (!("primary".equals(volume) || volume.matches("[A-Fa-f0-9]{4}-[A-Fa-f0-9]{4}"))
                || !validRelative(relative)) return null;
        return new LyricsPath(volume, relative);
    }

    boolean coveredBy(String documentRootId) {
        int split = documentRootId.indexOf(':');
        if (split < 1 || !volume.equalsIgnoreCase(documentRootId.substring(0, split))) return false;
        String folder = documentRootId.substring(split + 1);
        return folder.isEmpty() || validRelative(folder) && relative.startsWith(folder + '/');
    }

    String documentId(String rootId) {
        // Preserve the provider's actual root ID case, and the exact file-name case/Unicode.
        return rootId.substring(0, rootId.indexOf(':') + 1) + relative;
    }

    String sidecarRelative() {
        int slash = relative.lastIndexOf('/');
        int dot = relative.lastIndexOf('.');
        return (dot > slash ? relative.substring(0, dot) : relative) + ".lrc";
    }

    private static boolean validRelative(String value) {
        if (value.isEmpty() || value.indexOf('\0') >= 0 || value.indexOf('\\') >= 0) return false;
        String[] segments = value.split("/", -1);
        if (segments.length > 64) return false;
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) return false;
        }
        return true;
    }
}
