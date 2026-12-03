package dev.powerampremote.phone;

import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.*;

public final class PlayerLyricsPresentationTest {
    @Test public void activeHueIsDistinctRatherThanMostlyGray() {
        assertEquals(0xfff0f2f5, LyricsColors.active(null));
        assertEquals(LyricsColors.NEUTRAL, LyricsColors.active(ArtworkPalette.FALLBACK));
        for (int source : new int[]{0xffff3820, 0xff20be50, 0xff3055fa, 0xffa044db, 0xffce9c24}) {
            int normalized = ArtworkPalettePolicy.normalizeForDarkInterface(source);
            int active = LyricsColors.active(new ArtworkPalette(2, normalized, normalized, normalized));
            int r = ArtworkPalette.red(active), g = ArtworkPalette.green(active), b = ArtworkPalette.blue(active);
            assertTrue(Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 41);
            assertEquals(Integer.signum(ArtworkPalette.red(normalized) - ArtworkPalette.blue(normalized)), Integer.signum(r - b));
            assertTrue(LyricsColors.contrast(active, 0xff101720) > LyricsColors.contrast(0xffa7adb6, 0xff101720));
        }
    }

    @Test public void activeContrastCoversTheBrightestDynamicBackgroundEnvelope() {
        int red = ArtworkPalettePolicy.normalizeForDarkInterface(0xffff8080);
        int green = ArtworkPalettePolicy.normalizeForDarkInterface(0xff80ff80);
        int blue = ArtworkPalettePolicy.normalizeForDarkInterface(0xff8080ff);
        for (int primary : new int[]{red, green, blue}) {
            ArtworkPalette palette = new ArtworkPalette(3, primary, green, blue);
            assertTrue(LyricsColors.contrast(LyricsColors.active(palette), LyricsColors.backgroundEnvelope(palette)) >= 4.5);
        }
    }

    @Test public void unsynchronizedNoticeIsOnlyForReadyPlainText() {
        RemoteLyrics plain = lyrics("plain", "{\"text\":\"Original plain test\",\"timeMilliseconds\":null}");
        assertTrue(LyricsPresentationPolicy.showUnsynchronizedNotice(plain));
        RemoteLyrics synced = lyrics("synced", "{\"text\":\"Preamble\",\"timeMilliseconds\":null},"
                + "{\"text\":\"First phrase\",\"timeMilliseconds\":10000}");
        assertEquals(-1, synced.lineAt(0));
        assertFalse(LyricsPresentationPolicy.showUnsynchronizedNotice(synced));
        assertFalse(LyricsPresentationPolicy.showUnsynchronizedNotice(null));
        for (String status : new String[]{"loading", "read_error", "not_found", "disconnected", "access_required", "ready"}) {
            assertFalse(LyricsPresentationPolicy.showUnsynchronizedNotice(RemoteLyrics.status(41, status)));
        }
    }

    @Test public void fourTextStrokesMorphContinuouslyIntoTheArtworkFrame() {
        float[][] text = {{4,5,20,5}, {4,10,16,10}, {4,15,20,15}, {4,20,14,20}};
        float[][] frame = {{3,3,21,3}, {21,3,21,21}, {21,21,3,21}, {3,21,3,3}};
        for (int stroke = 0; stroke < 4; stroke++) for (int coordinate = 0; coordinate < 4; coordinate++) {
            assertEquals(text[stroke][coordinate], LyricsMorphGeometry.coordinate(stroke, coordinate, 0), 0);
            assertEquals(frame[stroke][coordinate], LyricsMorphGeometry.coordinate(stroke, coordinate, 1), 0);
            assertEquals(text[stroke][coordinate] * .63f + frame[stroke][coordinate] * .37f,
                    LyricsMorphGeometry.coordinate(stroke, coordinate, .37f), .00001);
            assertEquals(text[stroke][coordinate], LyricsMorphGeometry.coordinate(stroke, coordinate, -1), 0);
            assertEquals(frame[stroke][coordinate], LyricsMorphGeometry.coordinate(stroke, coordinate, 2), 0);
        }
    }

    @Test public void restoredLyricsModeSnapsWhileRapidTapsReverseFromTheCurrentGlyph() {
        ControlMotionPolicy.Binary mode = new ControlMotionPolicy.Binary();
        assertEquals(ControlMotionPolicy.Mode.IMMEDIATE, mode.update(true, true, true, true, 0).mode);
        assertEquals(1, mode.confirmedProgress(), 0);
        ControlMotionPolicy.Update toText = mode.update(false, false, true, true, 1);
        assertEquals(ControlMotionPolicy.Mode.ANIMATE, toText.mode);
        ControlMotionPolicy.Update reverse = mode.update(true, false, true, true, .37f);
        assertEquals(.37f, reverse.startProgress, 0);
        assertEquals(1, reverse.targetProgress, 0);
        assertEquals(ControlMotionPolicy.Mode.NONE, mode.update(true, false, true, true, .51f).mode);
        assertEquals(ControlMotionPolicy.Mode.IMMEDIATE, mode.update(false, false, true, false, .51f).mode);
        assertEquals(ControlMotionPolicy.Mode.IMMEDIATE, mode.update(true, true, false, true, .51f).mode);
    }

    @Test public void fiveControlsFitA320DpScreenWithFixedTargetsAndACenteredPrimary() throws Exception {
        Element main = resource("layout/activity_main.xml");
        Element controls = find(main, "@+id/transport_controls");
        assertNotNull(controls);
        assertNull(find(find(main, "@+id/player_visual_region"), "@+id/lyrics_toggle"));
        Map<String, Integer> dimensions = new HashMap<>();
        for (Node node = resource("values/dimens.xml").getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element) dimensions.put("@dimen/" + ((Element) node).getAttribute("name"), dp(node.getTextContent()));
        }
        List<String> order = new ArrayList<>();
        int totalWidth = 0, primaryWidth = 0;
        for (Node node = controls.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (!(node instanceof Element)) continue;
            Element button = (Element) node;
            if (!button.hasAttribute("android:id")) continue;
            String id = button.getAttribute("android:id");
            order.add(id);
            String width = button.getAttribute("android:layout_width");
            String height = button.getAttribute("android:layout_height");
            int resolved = width.startsWith("@dimen/") ? dimensions.get(width) : dp(width);
            assertTrue(resolved >= 48);
            assertTrue((height.startsWith("@dimen/") ? dimensions.get(height) : dp(height)) >= 48);
            totalWidth += resolved;
            if (id.equals("@+id/play_pause_button")) primaryWidth = resolved;
            else assertTrue(resolved < dimensions.get("@dimen/transport_primary_size"));
        }
        assertEquals(List.of("@+id/queue_button", "@+id/previous_button", "@+id/play_pause_button",
                "@+id/next_button", "@+id/lyrics_toggle"), order);
        assertEquals(64, primaryWidth);
        assertTrue(totalWidth <= 320 - 2 * dimensions.get("@dimen/screen_padding"));
        assertEquals(268, totalWidth); // Symmetric widths + four equal-weight gaps keep Play centered.
    }

    @Test public void queueChromeIsOutsideTheMovingContent() throws Exception {
        Element queue = resource("layout/activity_queue.xml");
        Element content = find(queue, "@+id/queue_content");
        assertNotNull(content);
        List<String> chrome = new ArrayList<>();
        for (Node node = queue.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element && "include".equals(node.getNodeName())) {
                chrome.add(((Element) node).getAttribute("layout"));
            }
        }
        assertEquals(List.of("@layout/mini_player", "@layout/bottom_navigation"), chrome);
        assertEquals(0, content.getElementsByTagName("include").getLength());
    }

    private static int dp(String value) { return Integer.parseInt(value.trim().replace("dp", "")); }

    private static Element resource(String name) throws Exception {
        Path root = Path.of("src/main/res");
        if (!Files.isDirectory(root)) root = Path.of("phone/src/main/res");
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(root.resolve(name).toFile()).getDocumentElement();
    }

    private static Element find(Element root, String id) {
        if (id.equals(root.getAttribute("android:id"))) return root;
        for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element) {
                Element found = find((Element) node, id);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static RemoteLyrics lyrics(String kind, String lines) {
        return RemoteLyrics.parse("{\"trackRealId\":41,\"status\":\"ready\",\"source\":\"sidecar_lrc\",\"kind\":\""
                + kind + "\",\"lines\":[" + lines + "]}", 41);
    }
}
