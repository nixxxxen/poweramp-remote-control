package dev.powerampremote.server;

import org.gagravarr.ogg.OggFile;
import org.gagravarr.ogg.OggPacketWriter;
import org.gagravarr.opus.OpusInfo;
import org.gagravarr.opus.OpusTags;
import org.gagravarr.vorbis.VorbisComments;
import org.gagravarr.vorbis.VorbisInfo;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

/** Original text, synthetic metadata-only containers, no music/copyrighted lyric fixtures. */
public class ExpandedLyricsTest {
    @Test public void bomUnicodeAndStrictUtf8PreserveTiming() {
        String text = "[00:01.25]Оригинальная тестовая строка 🎵";
        for (String encoding : new String[]{"UTF-8", "UTF-16LE", "UTF-16BE", "UTF-32LE", "UTF-32BE"}) {
            byte[] bom = encoding.equals("UTF-8") ? bytes(239,187,191)
                    : encoding.equals("UTF-16LE") ? bytes(255,254) : encoding.equals("UTF-16BE") ? bytes(254,255)
                    : encoding.equals("UTF-32LE") ? bytes(255,254,0,0) : bytes(0,0,254,255);
            List<LyricsResult.Line> lines = LrcParser.parse(LyricsTextDecoder.decode(
                    concat(bom, text.getBytes(Charset.forName(encoding))), LyricsTextDecoder.Encoding.AUTO));
            assertEquals(Long.valueOf(1250), lines.get(0).timeMilliseconds);
            assertEquals("Оригинальная тестовая строка 🎵", lines.get(0).text);
        }
        assertThrows(LyricsTextDecoder.EncodingException.class, () -> LyricsTextDecoder.decode(
                bytes(255,254,1), LyricsTextDecoder.Encoding.AUTO));
    }

    @Test public void legacyEncodingsUseModelsOrExplicitChoiceNeverDecodeSuccessGuessing() {
        String cyrillic = "Это оригинальный тестовый текст. Здесь проверяются слова и буквы русского языка, "
                + "а также чтение локального файла без изменения данных. ";
        cyrillic = cyrillic.repeat(6);
        for (String encoding : new String[]{"windows-1251", "KOI8-R"}) {
            assertEquals(encoding, cyrillic, LyricsTextDecoder.decode(cyrillic.getBytes(Charset.forName(encoding)),
                    LyricsTextDecoder.Encoding.AUTO));
        }
        String latin = "Déjà vu – naïve façade. C’était une vérification créée pour tester l’encodage. ".repeat(8);
        // Mixed accents/smart punctuation is not strong enough evidence in these models.
        assertThrows(LyricsTextDecoder.EncodingException.class, () -> LyricsTextDecoder.decode(
                latin.getBytes(Charset.forName("windows-1252")), LyricsTextDecoder.Encoding.AUTO));
        assertEquals(latin, LyricsTextDecoder.decode(latin.getBytes(Charset.forName("windows-1252")),
                LyricsTextDecoder.Encoding.WINDOWS_1252));
        assertEquals(cyrillic, LyricsTextDecoder.decode(cyrillic.getBytes(StandardCharsets.UTF_8),
                LyricsTextDecoder.Encoding.WINDOWS_1251)); // legacy fallback does not corrupt UTF-8 files
        for (LyricsTextDecoder.Encoding encoding : new LyricsTextDecoder.Encoding[]{
                LyricsTextDecoder.Encoding.WINDOWS_1251, LyricsTextDecoder.Encoding.WINDOWS_1252,
                LyricsTextDecoder.Encoding.KOI8_R}) {
            String value = encoding == LyricsTextDecoder.Encoding.WINDOWS_1252 ? "café" : "Привет";
            assertEquals(value, LyricsTextDecoder.decode(value.getBytes(Charset.forName(encoding.charset)), encoding));
        }
        assertThrows(LyricsTextDecoder.EncodingException.class, () -> LyricsTextDecoder.decode(
                "café".getBytes(Charset.forName("windows-1252")), LyricsTextDecoder.Encoding.AUTO));
        assertThrows(LyricsTextDecoder.EncodingException.class, () -> LyricsTextDecoder.decode(
                bytes(0,1,2,3,4,5), LyricsTextDecoder.Encoding.WINDOWS_1252));
    }

    @Test public void id3UsltV22V23V24AndDeclaredStringEncodings() throws Exception {
        for (int version : new int[]{2,3,4}) {
            int maxEncoding = version == 4 ? 3 : 1;
            for (int encoding = 0; encoding <= maxEncoding; encoding++) {
                String text = encoding == 0 ? "Original plain test" : "Оригинальная строка";
                byte[] encoded = text.getBytes(Charset.forName(encoding == 0 ? "ISO-8859-1"
                        : encoding == 1 ? "UTF-16" : encoding == 2 ? "UTF-16BE" : "UTF-8"));
                byte[] descriptor = encoding == 1 ? bytes(254,255,0,0) : encoding == 2 ? bytes(0,0) : bytes(0);
                byte[] body = concat(bytes(encoding,'e','n','g'), descriptor, encoded);
                List<LyricsResult.Line> lines = Id3LyricsReader.read(new ByteArrayInputStream(
                        id3(version, version == 2 ? "ULT" : "USLT", body)));
                assertEquals(text, lines.get(0).text);
                assertNull(lines.get(0).timeMilliseconds);
            }
        }
    }

    @Test public void syltUsesMillisecondsAndMpegFrameUnitsRemainPlain() throws Exception {
        for (int version : new int[]{2,3,4}) {
            byte[] contents = concat(bytes(0,'e','n','g',2,1,0),
                    "Original phrase\n".getBytes(StandardCharsets.ISO_8859_1), bytes(0), integer(1250),
                    "Another phrase".getBytes(StandardCharsets.ISO_8859_1), bytes(0), integer(3250));
            List<LyricsResult.Line> rows = Id3LyricsReader.read(new ByteArrayInputStream(
                    id3(version, version == 2 ? "SLT" : "SYLT", contents)));
            assertEquals(2, rows.size());
            assertEquals(Long.valueOf(1250), rows.get(0).timeMilliseconds);
            assertEquals(Long.valueOf(3250), rows.get(1).timeMilliseconds);
            assertEquals("Original phrase", rows.get(0).text);
            contents[4] = 1;
            for (LyricsResult.Line row : Id3LyricsReader.synced(contents, version)) assertNull(row.timeMilliseconds);
            assertThrows(IOException.class, () -> Id3LyricsReader.synced(Arrays.copyOf(contents, contents.length - 2), version));
        }
    }

    @Test public void oversizedTruncatedAndInvalidId3AreControlled() {
        assertThrows(IOException.class, () -> Id3LyricsReader.read(new ByteArrayInputStream(bytes('I','D','3',4))));
        assertThrows(LrcParser.TooLargeException.class, () -> Id3LyricsReader.read(new ByteArrayInputStream(
                concat(bytes('I','D','3',4,0,0), syncSafe(16 * 1024 * 1024)))));
        assertThrows(LyricsTextDecoder.EncodingException.class, () -> Id3LyricsReader.synced(
                bytes(3,'e','n','g',2,1,0,'a',0,0,0,0,1), 3));
    }

    @Test public void oggVorbisAndOpusCommentsIncludingMultiplePages() throws Exception {
        for (boolean opus : new boolean[]{false,true}) {
            String value = "Original test phrase for a multi-page comment ".repeat(4) + "\n";
            value = value.repeat(450);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (OggFile file = new OggFile(output)) {
                OggPacketWriter writer = file.getPacketWriter(41);
                if (opus) {
                    OpusInfo info = new OpusInfo(); info.setNumChannels(1); info.setSampleRate(48000);
                    writer.bufferPacket(info.write()); writer.flush();
                    OpusTags tags = new OpusTags(); tags.setVendor("Original fixture"); tags.addComment("LYRICS", value);
                    writer.bufferPacket(tags.write());
                } else {
                    VorbisInfo info = new VorbisInfo(); info.setChannels(1); info.setRate(48000);
                    writer.bufferPacket(info.write()); writer.flush();
                    VorbisComments tags = new VorbisComments(); tags.setVendor("Original fixture"); tags.addComment("LYRICS", value);
                    writer.bufferPacket(tags.write());
                }
                writer.close();
            }
            EmbeddedLyricsReader.Text text = EmbeddedLyricsReader.read(new ByteArrayInputStream(output.toByteArray()),
                    null, budget());
            assertEquals(opus ? "embedded_opus" : "embedded_vorbis", text.source);
            assertEquals(450, text.lines.size());
            assertNull(text.lines.get(0).timeMilliseconds);
        }
    }

    @Test public void mp4LyricsUtf8Utf16AndMoovAfterLargeAudioSkip() throws Exception {
        for (int type : new int[]{1,2}) {
            String value = "[00:02.500]Оригинальная строка 🎵";
            byte[] data = concat(integer(type), bytes(0,0,0,0), value.getBytes(
                    type == 1 ? StandardCharsets.UTF_8 : StandardCharsets.UTF_16BE));
            byte[] metadata = atom("moov", atom("udta", atom("meta", concat(bytes(0,0,0,0),
                    atom("ilst", atom("©lyr", atom("data", data)))))));
            byte[] file = concat(atom("ftyp", "M4A     ".getBytes(StandardCharsets.ISO_8859_1)),
                    atom("mdat", new byte[5 * 1024 * 1024]), metadata);
            MemoryChannel channel = new MemoryChannel(file);
            EmbeddedLyricsReader.Text result = EmbeddedLyricsReader.read(new ByteArrayInputStream(file), channel, budget());
            assertEquals("embedded_mp4", result.source);
            assertEquals("Оригинальная строка 🎵", result.lines.get(0).text);
            assertEquals(Long.valueOf(2500), result.lines.get(0).timeMilliseconds);
            assertTrue(channel.bytesRead < 1024);
        }
    }

    @Test public void mp4RejectsHugeMetadataAndMalformedParentBoundsBeforeAllocation() throws Exception {
        byte[] huge = atom("moov", atom("udta", atom("meta", concat(bytes(0,0,0,0),
                atom("ilst", atom("©lyr", new byte[LyricsResult.MAX_TEXT_BYTES + 17]))))));
        assertThrows(LrcParser.TooLargeException.class, () -> Mp4LyricsReader.read(new MemoryChannel(huge), budget()));
        byte[] invalid = concat(integer(99999), "moov".getBytes(StandardCharsets.US_ASCII));
        assertThrows(IOException.class, () -> Mp4LyricsReader.read(new MemoryChannel(invalid), budget()));
        byte[] tagless = concat(atom("free",bytes()),bytes(0,0,0,0),"mdat".getBytes(StandardCharsets.US_ASCII),bytes(1,2,3));
        assertNull(Mp4LyricsReader.read(new MemoryChannel(tagless),budget()));
        byte[] malformedField = atom("moov",atom("meta",concat(bytes(0,0,0,0),
                atom("ilst",atom("©lyr",concat(integer(17),"fake".getBytes(StandardCharsets.US_ASCII),
                        integer(1),integer(0),bytes('a')))))));
        assertThrows(IOException.class,() -> Mp4LyricsReader.read(new MemoryChannel(malformedField),budget()));
    }

    @Test public void metadataBudgetHonorsCancellationReadLimitAndDeadline() throws Exception {
        LibraryCancellation cancellation = new LibraryCancellation(); cancellation.cancel();
        assertThrows(IOException.class, () -> new LyricsReadBudget(cancellation, () -> 0)
                .stream(new ByteArrayInputStream(bytes(1))).read());
        java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong();
        LyricsReadBudget budget = new LyricsReadBudget(new LibraryCancellation(), clock::get);
        clock.set(5001); assertThrows(IOException.class, budget::check);
        assertThrows(LrcParser.TooLargeException.class, () -> budget().consumed(LyricsReadBudget.MAX_METADATA_BYTES + 1));
    }

    private static LyricsReadBudget budget() { return new LyricsReadBudget(new LibraryCancellation(), () -> 0); }
    private static byte[] bytes(int... values) {
        byte[] result = new byte[values.length]; for (int i = 0; i < values.length; i++) result[i] = (byte) values[i]; return result;
    }
    private static byte[] integer(int value) { return ByteBuffer.allocate(4).putInt(value).array(); }
    private static byte[] syncSafe(int value) { return bytes((value >> 21) & 127, (value >> 14) & 127, (value >> 7) & 127, value & 127); }
    private static byte[] concat(byte[]... values) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte[] value : values) output.write(value, 0, value.length); return output.toByteArray();
    }
    private static byte[] atom(String type, byte[] data) {
        return concat(integer(8 + data.length), type.getBytes(StandardCharsets.ISO_8859_1), data);
    }
    private static byte[] id3(int version, String frame, byte[] data) {
        byte[] size = version == 2 ? bytes(data.length >> 16, data.length >> 8, data.length)
                : version == 4 ? syncSafe(data.length) : integer(data.length);
        byte[] body = concat(frame.getBytes(StandardCharsets.US_ASCII), size, version == 2 ? bytes() : bytes(0,0), data);
        return concat(bytes('I','D','3',version,0,0), syncSafe(body.length), body);
    }

    private static final class MemoryChannel implements SeekableByteChannel {
        final ByteBuffer buffer; int bytesRead; boolean open = true;
        MemoryChannel(byte[] bytes) { buffer = ByteBuffer.wrap(bytes); }
        @Override public int read(ByteBuffer target) {
            int count = Math.min(buffer.remaining(), target.remaining());
            if (count == 0) return -1;
            byte[] bytes = new byte[count]; buffer.get(bytes); target.put(bytes); bytesRead += count; return count;
        }
        @Override public long position() { return buffer.position(); }
        @Override public SeekableByteChannel position(long value) { buffer.position((int) value); return this; }
        @Override public long size() { return buffer.capacity(); }
        @Override public boolean isOpen() { return open; }
        @Override public void close() { open = false; }
        @Override public int write(ByteBuffer input) { throw new UnsupportedOperationException(); }
        @Override public SeekableByteChannel truncate(long size) { throw new UnsupportedOperationException(); }
    }
}
