package dev.powerampremote.server;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Runs only on the service-owned lyrics worker, after exact underlying-ID revalidation. */
final class LocalLyricsReader {
    private final PowerampLibraryProvider provider;
    final LocalLyricsAccess access;

    LocalLyricsReader(PowerampLibraryProvider provider, LocalLyricsAccess access) {
        this.provider = provider;
        this.access = access;
    }

    LyricsResult read(long id, LibraryCancellation cancellation) {
        String stage = "identity";
        try {
            String path;
            try (PowerampLibraryProvider.Rows rows = provider.query(
                    PowerampLibraryContract.lyricsTrack(id), 1, cancellation)) {
                if (!rows.moveToNext() || !Long.valueOf(id).equals(
                        rows.longValue(PowerampLibraryContract.COLUMN_TRACK_ID))) {
                    return LyricsResult.status(id, LyricsResult.Status.NOT_FOUND);
                }
                path = rows.textValue(PowerampLibraryContract.COLUMN_LYRICS_FILE_PATH);
            }
            stage = "resolve";
            LocalLyricsAccess.Resolved file = access.resolve(path);
            stage = "sidecar";
            try (InputStream sidecar = file.open(true, cancellation)) {
                LyricsResult result = parsed(id, "sidecar_lrc", LrcParser.parse(
                        LyricsTextDecoder.decode(text(sidecar), access.encoding())));
                if (result.status == LyricsResult.Status.READY) return result;
            } catch (FileNotFoundException ignored) {
                // Only an absent sidecar falls through. Permission/read errors are not "not found".
            } finally {
                cancellation.detach();
            }
            stage = "embedded";
            try (InputStream audio = file.open(false, cancellation)) {
                EmbeddedLyricsReader.Text embedded = EmbeddedLyricsReader.read(audio,
                        audio instanceof java.io.FileInputStream ? ((java.io.FileInputStream) audio).getChannel() : null,
                        new LyricsReadBudget(cancellation, android.os.SystemClock::elapsedRealtime));
                return parsed(id, embedded.source, embedded.lines);
            } finally {
                cancellation.detach();
            }
        } catch (LocalLyricsAccess.AccessException exception) {
            return LyricsResult.status(id, exception.status);
        } catch (PowerampLibraryProvider.ProviderException exception) {
            return LyricsResult.status(id, exception.failure == PowerampLibraryProvider.Failure.PERMISSION_REQUIRED
                    ? LyricsResult.Status.ACCESS_REQUIRED : LyricsResult.Status.PROVIDER_UNAVAILABLE);
        } catch (SecurityException exception) {
            return LyricsResult.status(id, LyricsResult.Status.ACCESS_REQUIRED);
        } catch (FlacLyricsReader.UnsupportedFormatException exception) {
            return LyricsResult.status(id, LyricsResult.Status.UNSUPPORTED);
        } catch (FileNotFoundException exception) {
            return LyricsResult.status(id, LyricsResult.Status.NOT_FOUND);
        } catch (LrcParser.TooLargeException exception) {
            return LyricsResult.status(id, LyricsResult.Status.TOO_LARGE);
        } catch (LyricsTextDecoder.EncodingException exception) {
            return LyricsResult.status(id, "sidecar".equals(stage)
                    ? LyricsResult.Status.ENCODING_REQUIRED : LyricsResult.Status.READ_ERROR);
        } catch (LyricsReadBudget.DeadlineExceeded exception) {
            return LyricsResult.timedOut(id);
        } catch (IOException | RuntimeException exception) {
            android.util.Log.i("LocalLyrics", "read stage=" + stage
                    + " failureClass=" + exception.getClass().getSimpleName()
                    + " causeClass=" + (exception.getCause() == null ? "none"
                    : exception.getCause().getClass().getSimpleName()));
            return LyricsResult.status(id, cancellation.isCancelled()
                    ? LyricsResult.Status.CANCELLED : LyricsResult.Status.READ_ERROR);
        }
    }

    private static LyricsResult parsed(long id, String source, List<LyricsResult.Line> lines) {
        return lines.isEmpty() ? LyricsResult.status(id, LyricsResult.Status.NOT_FOUND)
                : new LyricsResult(id, LyricsResult.Status.READY, source, lines);
    }

    private static byte[] text(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (count == 0) throw new IOException("No read progress");
            if (output.size() + count > LyricsResult.MAX_TEXT_BYTES) throw new LrcParser.TooLargeException();
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }
}
