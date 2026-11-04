package dev.powerampremote.server;

/** Current-track read only; no path, URI, category, or arbitrary file selector is accepted. */
final class LyricsApiQuery {
    static long parse(String query) {
        if (query == null || !query.matches("trackRealId=[1-9][0-9]{0,18}")) {
            throw new IllegalArgumentException("Invalid lyrics request");
        }
        return PowerampLibraryContract.parsePositiveId(query.substring("trackRealId=".length()));
    }
    private LyricsApiQuery() { }
}
