package dev.powerampremote.phone;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Small Bearer-authenticated REST/artwork client for the fixed API v1 routes. */
final class RemoteApiClient {
    static final String STATE_PATH = "/api/v1/state";
    static final String CONTROL_PATH = "/api/v1/control";
    static final String ARTWORK_PATH = "/api/v1/artwork";
    static final String PAIRING_PATH = "/api/v1/pair";
    static final String LIBRARY_PLAY_PATH = "/api/v1/library/play";
    static final String LIBRARY_PATH = "/api/v1/library";
    static final String QUEUE_ADD_PATH = "/api/v1/queue/add";
    static final String LYRICS_PATH = "/api/v1/lyrics";

    private static final int CONNECT_TIMEOUT_MILLISECONDS = 5_000;
    private static final int READ_TIMEOUT_MILLISECONDS = 10_000;
    private static final int MAX_JSON_BYTES = 128 * 1024;
    private static final int MAX_CATEGORIZED_SEARCH_JSON_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ARTWORK_BYTES = 8 * 1024 * 1024;

    static final class HttpStatusException extends IOException {
        final int statusCode;

        HttpStatusException(int statusCode) {
            super("HTTP " + statusCode);
            this.statusCode = statusCode;
        }
    }

    PairingExchangeResponse exchangePairing(
            DiscoveredServer server,
            PairingQrPayload payload
    ) throws IOException {
        byte[] body = payload.requestJson().getBytes(StandardCharsets.UTF_8);
        Response response = request(
                server,
                null,
                "POST",
                PAIRING_PATH,
                body,
                MAX_JSON_BYTES
        );
        if (response.statusCode != HttpURLConnection.HTTP_OK) {
            throw new HttpStatusException(response.statusCode);
        }
        try {
            return PairingExchangeResponse.parse(
                    new String(response.body, StandardCharsets.UTF_8),
                    payload.serverId
            );
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid pairing response", exception);
        }
    }

    RemoteState getState(DiscoveredServer server, String token) throws IOException {
        Response response = request(server, token, "GET", STATE_PATH, null, MAX_JSON_BYTES);
        if (response.statusCode != HttpURLConnection.HTTP_OK) {
            throw new HttpStatusException(response.statusCode);
        }
        try {
            return RemoteStateParser.parse(new String(response.body, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid API state", exception);
        }
    }

    RemoteLyrics getLyrics(DiscoveredServer server, String token, long realId,
                           LyricsReadRequest cancellation) throws IOException {
        if (realId <= 0) throw new IllegalArgumentException("Invalid lyrics track");
        Response response = request(server, token, "GET", LYRICS_PATH + "?trackRealId=" + realId,
                null, 1024 * 1024, cancellation);
        if (response.statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
            return RemoteLyrics.status(realId, "server_unsupported");
        }
        if (response.statusCode != HttpURLConnection.HTTP_OK) throw new HttpStatusException(response.statusCode);
        try { return RemoteLyrics.parse(new String(response.body, StandardCharsets.UTF_8), realId); }
        catch (IllegalArgumentException exception) { throw new IOException("Invalid lyrics response"); }
    }

    void sendControl(DiscoveredServer server, String token, String commandJson)
            throws IOException {
        byte[] body = commandJson.getBytes(StandardCharsets.UTF_8);
        Response response = request(server, token, "POST", CONTROL_PATH, body, MAX_JSON_BYTES);
        if (response.statusCode != HttpURLConnection.HTTP_ACCEPTED) {
            throw new HttpStatusException(response.statusCode);
        }
    }

    LibraryPage getLibraryPage(
            DiscoveredServer server,
            String token,
            LibraryRequest request,
            String pageToken
    ) throws IOException {
        Response response = request(
                server,
                token,
                "GET",
                request.path(pageToken),
                null,
                MAX_JSON_BYTES
        );
        if (response.statusCode != HttpURLConnection.HTTP_OK) {
            throw new HttpStatusException(response.statusCode);
        }
        try {
            return LibraryPageParser.parse(new String(response.body, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid library response", exception);
        }
    }

    LibrarySortCapabilities getLibraryCapabilities(
            DiscoveredServer server,
            String token
    ) throws IOException {
        Response response = request(
                server, token, "GET", LIBRARY_PATH, null, MAX_JSON_BYTES
        );
        if (response.statusCode != HttpURLConnection.HTTP_OK) {
            throw new HttpStatusException(response.statusCode);
        }
        try {
            return LibrarySortCapabilities.parse(
                    new String(response.body, StandardCharsets.UTF_8)
            );
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid Library capabilities", exception);
        }
    }

    CategorizedSearchResult getCategorizedSearch(
            DiscoveredServer server,
            String token,
            CategorizedSearchRequest request
    ) throws IOException {
        Response response = request(
                server,
                token,
                "GET",
                request.path(),
                null,
                MAX_CATEGORIZED_SEARCH_JSON_BYTES
        );
        if (response.statusCode != HttpURLConnection.HTTP_OK) {
            throw new HttpStatusException(response.statusCode);
        }
        try {
            return CategorizedSearchParser.parse(
                    new String(response.body, StandardCharsets.UTF_8)
            );
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid categorized Search response", exception);
        }
    }

    void playLibraryTarget(
            DiscoveredServer server,
            String token,
            LibraryPlayTarget target
    ) throws IOException {
        byte[] body = target.toJson().getBytes(StandardCharsets.UTF_8);
        Response response = request(
                server,
                token,
                "POST",
                LIBRARY_PLAY_PATH,
                body,
                MAX_JSON_BYTES
        );
        if (response.statusCode != HttpURLConnection.HTTP_ACCEPTED) {
            throw new HttpStatusException(response.statusCode);
        }
    }

    QueueAddResult addToQueue(
            DiscoveredServer server,
            String token,
            QueueAddRequest addRequest
    ) throws IOException {
        byte[] body = addRequest.toJson().getBytes(StandardCharsets.UTF_8);
        Response response = request(
                server, token, "POST", QUEUE_ADD_PATH, body, MAX_JSON_BYTES
        );
        if (response.statusCode != HttpURLConnection.HTTP_OK
                && response.statusCode != HttpURLConnection.HTTP_FORBIDDEN
                && response.statusCode != HttpURLConnection.HTTP_NOT_FOUND
                && response.statusCode != HttpURLConnection.HTTP_UNAVAILABLE) {
            throw new HttpStatusException(response.statusCode);
        }
        try {
            return QueueAddResult.parse(
                    new String(response.body, StandardCharsets.UTF_8)
            );
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid Queue add response", exception);
        }
    }

    byte[] getArtwork(DiscoveredServer server, String token, String artworkPath)
            throws IOException {
        if (!ARTWORK_PATH.equals(artworkPath)) {
            throw new IOException("Unexpected artwork path");
        }
        Response response = request(server, token, "GET", artworkPath, null, MAX_ARTWORK_BYTES);
        if (response.statusCode != HttpURLConnection.HTTP_OK) {
            throw new HttpStatusException(response.statusCode);
        }
        if (response.contentType == null
                || !response.contentType.toLowerCase(Locale.ROOT).startsWith("image/jpeg")) {
            throw new IOException("Unexpected artwork content type");
        }
        return response.body;
    }

    byte[] getLibraryArtwork(DiscoveredServer server, String token, String artworkPath)
            throws IOException {
        if (artworkPath == null || !artworkPath.matches(
                "/api/v1/library/artwork/tracks/[1-9][0-9]{0,18}"
        )) {
            throw new IOException("Unexpected library artwork path");
        }
        Response response = request(server, token, "GET", artworkPath, null, MAX_ARTWORK_BYTES);
        if (response.statusCode != HttpURLConnection.HTTP_OK) {
            throw new HttpStatusException(response.statusCode);
        }
        if (response.contentType == null
                || !response.contentType.toLowerCase(Locale.ROOT).startsWith("image/jpeg")) {
            throw new IOException("Unexpected artwork content type");
        }
        return response.body;
    }

    private static Response request(
            DiscoveredServer server,
            String token,
            String method,
            String path,
            byte[] requestBody,
            int maxResponseBytes
    ) throws IOException {
        return request(server, token, method, path, requestBody, maxResponseBytes, null);
    }

    private static Response request(DiscoveredServer server, String token, String method, String path,
                                    byte[] requestBody, int maxResponseBytes,
                                    LyricsReadRequest cancellation) throws IOException {
        if (token != null && !PairingCredentials.isValidToken(token)) {
            throw new IOException("Invalid Bearer token");
        }
        HttpURLConnection connection = (HttpURLConnection) (server.network == null
                ? server.httpUrl(path).openConnection()
                : server.network.openConnection(server.httpUrl(path)));
        try {
            if (cancellation != null) {
                cancellation.attach(connection);
                if (cancellation.isCancelled()) throw new IOException("Cancelled");
            }
            connection.setConnectTimeout(CONNECT_TIMEOUT_MILLISECONDS);
            connection.setReadTimeout(READ_TIMEOUT_MILLISECONDS);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setRequestMethod(method);
            if (token != null) {
                connection.setRequestProperty("Authorization", "Bearer " + token);
            }
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Cache-Control", "no-store");
            connection.setRequestProperty("Connection", "close");
            if (requestBody != null) {
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(requestBody.length);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(requestBody);
                }
            }
            int statusCode = connection.getResponseCode();
            InputStream responseStream = statusCode >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream();
            byte[] responseBody = responseStream == null
                    ? new byte[0]
                    : readBounded(responseStream, maxResponseBytes);
            return new Response(statusCode, connection.getContentType(), responseBody);
        } finally {
            connection.disconnect();
            if (cancellation != null) cancellation.finished();
        }
    }

    private static byte[] readBounded(InputStream input, int limit) throws IOException {
        try (InputStream closeableInput = input;
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8 * 1024];
            int total = 0;
            int count;
            while ((count = closeableInput.read(buffer)) >= 0) {
                total += count;
                if (total > limit) {
                    throw new IOException("Response too large");
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private static final class Response {
        final int statusCode;
        final String contentType;
        final byte[] body;

        Response(int statusCode, String contentType, byte[] body) {
            this.statusCode = statusCode;
            this.contentType = contentType;
            this.body = body;
        }
    }
}
