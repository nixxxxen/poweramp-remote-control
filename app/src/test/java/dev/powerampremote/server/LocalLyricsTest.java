package dev.powerampremote.server;

import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.*;

/** All fixture text below is original test text; no copyrighted lyric/audio fixture is included. */
public class LocalLyricsTest {
    @Test public void currentTrackQueryRejectsEveryOtherSelector() {
        assertEquals(41, LyricsApiQuery.parse("trackRealId=41"));
        for (String query : new String[]{"", "trackRealId=0", "trackRealId=-1",
                "trackRealId=01", "trackRealId=1.0", "trackRealId=9223372036854775808",
                "trackRealId=1&trackRealId=2", "trackRealId=1&uri=file:///test",
                "path=/test", "trackRealId=%31"}) {
            assertThrows(IllegalArgumentException.class, () -> LyricsApiQuery.parse(query));
        }
        assertThrows(IllegalArgumentException.class, () -> LyricsApiQuery.parse(null));
    }

    @Test public void multipleStampsFractionsOffsetBomAndStableDuplicateTimes() {
        List<LyricsResult.Line> lines = LrcParser.parse("\uFEFF[ti:Fixture]\nIntro\n"
                + "[00:05.5][00:02.25]First\n[00:02.250]Second\n[00:07.001]\n[offset:+250]");
        assertEquals(4, lines.size());
        assertNull(lines.get(0).timeMilliseconds);
        assertEquals("Intro", lines.get(0).text);
        assertEquals(Long.valueOf(2000), lines.get(1).timeMilliseconds);
        assertEquals("First\nSecond", lines.get(1).text);
        assertEquals(Long.valueOf(5250), lines.get(2).timeMilliseconds);
        assertEquals(Long.valueOf(6751), lines.get(3).timeMilliseconds);
        assertEquals("", lines.get(3).text);
    }

    @Test public void plainTextAndMalformedTimestampsNeverInventSync() {
        List<LyricsResult.Line> lines = LrcParser.parse("\nFirst\n\nSecond\n[00:99]Malformed\n");
        assertEquals(4, lines.size());
        assertEquals("", lines.get(1).text);
        for (LyricsResult.Line line : lines) assertNull(line.timeMilliseconds);
        assertTrue(LrcParser.parse("[ar:Fixture]\n[ti:Test]\n").isEmpty());
    }

    @Test public void negativeOffsetDelaysAndPositiveOffsetClampsAtZero() {
        assertEquals(Long.valueOf(1500), LrcParser.parse("[offset:-500]\n[00:01]A")
                .get(0).timeMilliseconds);
        assertEquals(Long.valueOf(0), LrcParser.parse("[00:01]A\n[offset:2000]")
                .get(0).timeMilliseconds);
    }

    @Test public void rejectsInvalidEncodingAndOversizedExpansion() {
        assertThrows(IllegalArgumentException.class, () -> LrcParser.parse(new byte[]{(byte) 0xff}));
        assertThrows(LrcParser.TooLargeException.class,
                () -> LrcParser.parse("x".repeat(LyricsResult.MAX_LINE_CHARACTERS + 1)));
        String stamps = "[00:01]".repeat(1001);
        assertThrows(LrcParser.TooLargeException.class, () -> LrcParser.parse(stamps));
    }

    @Test public void flacEnhancedLrcProducesCleanLineAndOptionalSegments() throws Exception {
        byte[] fixture = flac("LYRICS=[00:03.00]<00:03.00>Пу<00:03.25>ть 🌙 <00:03.625>домой<00:04.00>");
        String tag = FlacLyricsReader.read(new ByteArrayInputStream(fixture));
        LyricsResult result = new LyricsResult(41, LyricsResult.Status.READY, "embedded_flac", LrcParser.parse(tag));
        JSONObject row = new JSONObject(result.toJson()).getJSONArray("lines").getJSONObject(0);
        assertEquals("Путь 🌙 домой", row.getString("text"));
        assertEquals(3000, row.getLong("timeMilliseconds"));
        assertEquals("[[3000,0,2],[3250,2,8],[3625,8,13]]", row.getJSONArray("segments").toString());
    }

    @Test public void enhancedLrcPreservesOffsetsRepeatedRowsAndPlainLrc() {
        List<LyricsResult.Line> lines = LrcParser.parse("[offset:+250]\n"
                + "[00:02.00][00:06.00]<00:02.10>Mo<00:02.42>tion\n"
                + "[00:08.00]Literal [annotation] and <3");
        assertEquals(3, lines.size());
        assertEquals("Motion", lines.get(0).text);
        assertEquals(Long.valueOf(1750), lines.get(0).timeMilliseconds);
        assertEquals(1850, lines.get(0).segments.get(0).time);
        assertEquals(6170, lines.get(1).segments.get(1).time);
        assertEquals("Literal [annotation] and <3", lines.get(2).text);
        assertTrue(lines.get(2).segments.isEmpty());
    }

    @Test public void squareAndInvalidInlineTimingRemainReadable() {
        List<LyricsResult.Line> lines = LrcParser.parse("[00:01.00]Prefix [00:01.25]in[00:01.5]line\n"
                + "[00:02.00]<00:03.25>Broken <00:03.00>order\n"
                + "[00:05.00]<00:05.00>First\n[00:05.00]<00:05.10>Second");
        assertEquals("Prefix inline", lines.get(0).text);
        assertEquals(1250, lines.get(0).segments.get(0).time);
        assertEquals(7, lines.get(0).segments.get(0).start);
        assertEquals("Broken order", lines.get(1).text);
        assertTrue(lines.get(1).segments.isEmpty());
        assertEquals("First\nSecond", lines.get(2).text);
        assertTrue(lines.get(2).segments.isEmpty());
    }

    @Test public void stripsOnlyTimedVoiceLabelsAndAttachesExplicitBacking() throws Exception {
        List<LyricsResult.Line> lines = LrcParser.parse("v1: a literal preamble\n"
                + "[00:02.00]v1:<00:02.00>Main<00:02.50>\n"
                + "[bg:(<00:02.10>Echo<00:02.45>)]\n"
                + "v2: [00:03.00]<00:03.00>Reply<00:03.40> [bg:<00:03.10>Again]\n"
                + "[00:04.00]Another row");
        assertEquals(4, lines.size());
        assertEquals("v1: a literal preamble", lines.get(0).text);
        assertEquals("Main", lines.get(1).text);
        assertEquals("Echo", lines.get(1).backing);
        assertEquals(2500, lines.get(1).segments.get(0).until);
        assertEquals("Reply", lines.get(2).text);
        assertEquals("Again", lines.get(2).backing);
        assertEquals("", lines.get(3).backing);
        JSONObject row = new JSONObject(new LyricsResult(41, LyricsResult.Status.READY,
                "embedded_flac", lines).toJson()).getJSONArray("lines").getJSONObject(1);
        assertEquals("Echo", row.getString("backingText"));
        assertEquals(2500, row.getJSONArray("segmentEndsMilliseconds").getLong(0));
    }

    @Test public void skipsOrphanBackingAndKeepsBothMainVoices() {
        List<LyricsResult.Line> lines = LrcParser.parse("[bg:<00:01.00>orphan]\n"
                + "[00:02.00]v1: Rose\n[00:02.00]v2: Cobalt\n[00:03.00]Plain");
        assertEquals(2, lines.size());
        assertEquals("Rose\nCobalt", lines.get(0).text);
        assertEquals("", lines.get(0).backing);
    }

    @Test public void exactPathBoundariesUnicodeAndOccurrenceRevalidation() {
        LyricsPath path = LyricsPath.parse("04EF-1111/Music/Sān-Z/Test.flac");
        assertNotNull(path);
        assertTrue(path.coveredBy("04EF-1111:Music"));
        assertFalse(path.coveredBy("04EF-1111:Music/Sān"));
        assertFalse(path.coveredBy("primary:Music"));
        assertEquals("04EF-1111:Music/Sān-Z/Test.flac", path.documentId("04EF-1111:Music"));
        assertEquals("Music/Sān-Z/Test.lrc", path.sidecarRelative());
        assertNull(LyricsPath.parse("04EF-1111/Music/../Private/test.flac"));
        assertNull(LyricsPath.parse("@provider/opaque/track"));
        assertNull(LyricsPath.parse("https://example.com/test.flac"));
        PowerampLibraryContract.Query query = PowerampLibraryContract.lyricsTrack(41);
        assertEquals("content://com.maxmpz.audioplayer.data/files/41?lim=1", query.providerUri(1));
        assertTrue(query.projection()[1].contains("COALESCE(folder_files.file_path,path||folder_files.name"));
    }

    @Test public void flacMetadataFixtureSupportsRealTagAndRejectsWrongFormat() throws Exception {
        String fixtureText = "[00:01.25]Original fixture line\n[00:03]Another fixture line";
        byte[] fixture = flac("LYRICS=" + fixtureText);
        assertEquals(fixtureText, FlacLyricsReader.read(new ByteArrayInputStream(fixture)));
        assertNull(FlacLyricsReader.read(new ByteArrayInputStream(flac("TITLE=Fixture"))));
        assertThrows(FlacLyricsReader.UnsupportedFormatException.class,
                () -> FlacLyricsReader.read(new ByteArrayInputStream("ID3!".getBytes(StandardCharsets.US_ASCII))));
        assertThrows(IOException.class,
                () -> FlacLyricsReader.read(new ByteArrayInputStream(new byte[]{'f','L','a','C',4,0,0,3,0,0,0})));
    }

    @Test public void contractContainsIdentityAndTextButNoFilesystemAccess() throws Exception {
        LyricsResult result = new LyricsResult(41, LyricsResult.Status.READY, "sidecar_lrc",
                LrcParser.parse("[00:01]Fixture"));
        JSONObject json = new JSONObject(result.toJson());
        assertEquals(41, json.getLong("trackRealId"));
        assertEquals("synced", json.getString("kind"));
        assertFalse(json.has("path"));
        assertFalse(json.has("uri"));
        assertEquals(1000, json.getJSONArray("lines").getJSONObject(0).getLong("timeMilliseconds"));
    }

    private static byte[] flac(String field) throws IOException {
        // Minimal FLAC metadata-only fixture, not a playable audio file.
        ByteArrayOutputStream comment = new ByteArrayOutputStream();
        littleEndian(comment, 0);
        littleEndian(comment, 1);
        byte[] text = field.getBytes(StandardCharsets.UTF_8);
        littleEndian(comment, text.length);
        comment.write(text);
        byte[] content = comment.toByteArray();
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.write(new byte[]{'f','L','a','C', (byte) 0x84,
                (byte)(content.length >> 16), (byte)(content.length >> 8), (byte)content.length});
        file.write(content);
        return file.toByteArray();
    }

    private static void littleEndian(ByteArrayOutputStream output, int value) {
        for (int i = 0; i < 4; i++) output.write((value >> (8 * i)) & 255);
    }
}
