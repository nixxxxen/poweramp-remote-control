package dev.powerampremote.server;

import org.mozilla.universalchardet.prober.CharsetProber;
import org.mozilla.universalchardet.prober.Latin1Prober;
import org.mozilla.universalchardet.prober.SingleByteCharsetProber;
import org.mozilla.universalchardet.prober.sequence.Koi8rModel;
import org.mozilla.universalchardet.prober.sequence.Win1251Model;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** BOM / strict UTF-8 first. Legacy text needs statistical evidence or an explicit choice. */
final class LyricsTextDecoder {
    enum Encoding {
        AUTO(null), UTF8("UTF-8"), UTF16_LE("UTF-16LE"), UTF16_BE("UTF-16BE"),
        UTF32_LE("UTF-32LE"), UTF32_BE("UTF-32BE"),
        WINDOWS_1251("windows-1251"), WINDOWS_1252("windows-1252"), KOI8_R("KOI8-R");
        final String charset;
        Encoding(String charset) { this.charset = charset; }
    }

    static String decode(byte[] bytes, Encoding choice) {
        if (bytes.length > LyricsResult.MAX_TEXT_BYTES) throw new LrcParser.TooLargeException();
        int skip = 0;
        String charset = null;
        if (starts(bytes, 0, 0, 254, 255)) { charset = "UTF-32BE"; skip = 4; }
        else if (starts(bytes, 255, 254, 0, 0)) { charset = "UTF-32LE"; skip = 4; }
        else if (starts(bytes, 239, 187, 191)) { charset = "UTF-8"; skip = 3; }
        else if (starts(bytes, 254, 255)) { charset = "UTF-16BE"; skip = 2; }
        else if (starts(bytes, 255, 254)) { charset = "UTF-16LE"; skip = 2; }
        if (charset != null) return strict(bytes, skip, bytes.length - skip, charset);
        boolean legacy = choice == Encoding.WINDOWS_1251 || choice == Encoding.WINDOWS_1252 || choice == Encoding.KOI8_R;
        if (choice != Encoding.AUTO && !legacy) return strict(bytes, 0, bytes.length, choice.charset);
        try { return strict(bytes, 0, bytes.length, StandardCharsets.UTF_8.name()); }
        catch (EncodingException ignored) { /* no replacement decoding */ }
        if (legacy) return strict(bytes, 0, bytes.length, choice.charset);

        // These are language models, not a loop of "decoding succeeded" guesses.
        CharsetProber[] models = {new SingleByteCharsetProber(new Win1251Model()),
                new SingleByteCharsetProber(new Koi8rModel()), new Latin1Prober()};
        float[] scores = new float[models.length];
        int highBytes = 0, distinct = 0;
        boolean[] seen = new boolean[256];
        for (byte b : bytes) if (b < 0) {
            highBytes++;
            if (!seen[b & 255]) { seen[b & 255] = true; distinct++; }
        }
        if (highBytes < 16 || distinct < 4) throw new EncodingException();
        for (int i = 0; i < models.length; i++) {
            models[i].handleData(bytes, 0, bytes.length);
            scores[i] = models[i].getConfidence();
        }
        Integer[] order = {0, 1, 2};
        Arrays.sort(order, (a, b) -> Float.compare(scores[b], scores[a]));
        int best = order[0];
        // Latin1's calibrated ceiling is .73; Cyrillic models need stronger evidence.
        if (scores[best] < (best == 2 ? .70f : .90f)
                || scores[best] - scores[order[1]] < .20f) throw new EncodingException();
        return strict(bytes, 0, bytes.length, best == 0 ? "windows-1251"
                : best == 1 ? "KOI8-R" : "windows-1252");
    }

    static String strict(byte[] bytes, int offset, int length, String charset) {
        try {
            String value = Charset.forName(charset).newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, offset, length)).toString();
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                if (Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t') {
                    throw new EncodingException();
                }
                if (c == '\uFFFD' || c == '\uFFFE' || c == '\uFFFF') throw new EncodingException();
            }
            return value;
        } catch (CharacterCodingException | java.nio.charset.UnsupportedCharsetException exception) {
            throw new EncodingException();
        }
    }

    private static boolean starts(byte[] bytes, int... prefix) {
        if (bytes.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if ((bytes[i] & 255) != prefix[i]) return false;
        return true;
    }
    static final class EncodingException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        EncodingException() { super("Text encoding needs an explicit choice"); }
    }
    private LyricsTextDecoder() { }
}
