package dev.powerampremote.server;

import org.gagravarr.ogg.OggFile;
import org.gagravarr.ogg.OggPacket;
import org.gagravarr.ogg.OggPacketReader;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/** Container detection uses file bytes, never display names or untrusted URIs. */
final class EmbeddedLyricsReader {
    static final class Text {
        final String source;
        final List<LyricsResult.Line> lines;
        Text(String source, List<LyricsResult.Line> lines) { this.source = source; this.lines = lines; }
    }

    static Text read(InputStream audio, SeekableByteChannel channel, LyricsReadBudget budget) throws IOException {
        BufferedInputStream input = new BufferedInputStream(budget.stream(audio));
        input.mark(16);
        byte[] prefix = new byte[12];
        int count = 0, n;
        while (count < prefix.length && (n = input.read(prefix, count, prefix.length - count)) > 0) count += n;
        input.reset();
        if (count >= 4 && matches(prefix, "fLaC")) {
            return text("embedded_flac", FlacLyricsReader.read(input));
        }
        if (count >= 3 && matches(prefix, "ID3")) {
            return new Text("embedded_id3", Id3LyricsReader.read(input));
        }
        if (count >= 4 && matches(prefix, "OggS")) return ogg(input);
        if (count >= 8 && java.util.Arrays.asList("ftyp", "moov", "mdat", "free", "wide", "skip")
                .contains(new String(prefix, 4, 4, StandardCharsets.US_ASCII))) {
            return text("embedded_mp4", Mp4LyricsReader.read(channel, budget));
        }
        if (count >= 2 && (prefix[0] & 255) == 255 && (prefix[1] & 224) == 224) {
            return text("embedded_id3", null); // MPEG without an ID3v2 lyric tag
        }
        throw new FlacLyricsReader.UnsupportedFormatException();
    }

    private static Text ogg(InputStream input) throws IOException {
        try (OggFile file = new OggFile(input)) {
            OggPacketReader reader = file.getPacketReader();
            OggPacket first = reader.getNextPacket();
            if (first == null) throw new IOException("Missing Ogg header");
            byte[] header = first.getData();
            boolean opus = matches(header, "OpusHead");
            boolean vorbis = header.length >= 7 && header[0] == 1
                    && matches(Arrays.copyOfRange(header, 1, 7), "vorbis");
            if (!opus && !vorbis) throw new FlacLyricsReader.UnsupportedFormatException();
            OggPacket packet = reader.getNextPacketWithSid(first.getSid());
            if (packet == null) throw new IOException("Missing Ogg comments");
            byte[] bytes = packet.getData();
            int skip = opus ? 8 : 7;
            if (opus ? !matches(bytes, "OpusTags") : bytes.length < 7 || bytes[0] != 3
                    || !matches(Arrays.copyOfRange(bytes, 1, 7), "vorbis")) {
                throw new IOException("Invalid Ogg comment packet");
            }
            return text(opus ? "embedded_opus" : "embedded_vorbis",
                    FlacLyricsReader.comments(Arrays.copyOfRange(bytes, skip, bytes.length)));
        }
    }

    private static Text text(String source, String value) {
        return new Text(source, value == null ? java.util.Collections.emptyList() : LrcParser.parse(value));
    }
    private static boolean matches(byte[] bytes, String text) {
        byte[] expected = text.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length < expected.length) return false;
        for (int i = 0; i < expected.length; i++) if (bytes[i] != expected[i]) return false;
        return true;
    }
    private EmbeddedLyricsReader() { }
}
