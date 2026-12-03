package dev.powerampremote.phone;

import org.junit.Test;

import static org.junit.Assert.*;

public final class QueueSheetPolicyTest {
    @Test public void normalEntryDismissalAndRestoredEntryHaveOneCompletion() {
        QueueSheetPolicy sheet = new QueueSheetPolicy();
        long enter = sheet.enter(false);
        assertEquals(QueueSheetPolicy.Phase.ENTERING, sheet.phase());
        assertTrue(sheet.complete(enter));
        assertFalse(sheet.complete(enter));
        assertEquals(QueueSheetPolicy.Phase.SHOWN, sheet.phase());
        assertEquals(-1, sheet.enter(false));
        long close = sheet.dismiss(0);
        assertTrue(sheet.complete(close));
        assertFalse(sheet.complete(close));
        assertEquals(QueueSheetPolicy.Phase.FINISHED, sheet.phase());
        QueueSheetPolicy restored = new QueueSheetPolicy();
        restored.enter(true);
        assertEquals(QueueSheetPolicy.Phase.SHOWN, restored.phase());
    }

    @Test public void backDuringEntryRejectsTheOldAnimationAndRepeatedNavigation() {
        QueueSheetPolicy sheet = new QueueSheetPolicy();
        long enter = sheet.enter(false), close = sheet.dismiss(0);
        assertFalse(sheet.accepts(enter));
        assertFalse(sheet.complete(enter));
        assertEquals(-1, sheet.dismiss(2));
        assertEquals(0, sheet.destination());
        assertTrue(sheet.complete(close));
        assertEquals(-1, sheet.dismiss(3));
    }

    @Test public void miniPlayerAndEveryTabUseOneVerticalExitWithoutHorizontalEnter() {
        for (int destination = 0; destination <= 3; destination++) {
            QueueSheetPolicy sheet = new QueueSheetPolicy();
            sheet.enter(true);
            long close = sheet.dismiss(destination);
            assertTrue(sheet.complete(close));
            assertEquals(destination, sheet.destination());
            assertEquals(destination != 0, QueueSheetPolicy.needsDestinationActivity(0, destination));
        }
        assertTrue(QueueSheetPolicy.backClearsSelection(true));
        assertFalse(QueueSheetPolicy.backClearsSelection(false));
    }

    @Test public void launchGateBlocksDoubleTapUntilReturnAndInvalidatesStoppedPreparation() {
        QueueSheetPolicy.LaunchGate gate = new QueueSheetPolicy.LaunchGate();
        long old = gate.begin();
        assertEquals(-1, gate.begin());
        gate.stop();
        assertFalse(gate.accepts(old));
        long launch = gate.begin();
        assertFalse(gate.accepts(old));
        gate.launched(launch);
        gate.stop(); // The retained Player stopping does not allow a second visible Queue.
        assertTrue(gate.occupied());
        assertEquals(-1, gate.begin());
        gate.resume();
        assertFalse(gate.accepts(launch));
        assertTrue(gate.begin() > launch);
    }

    @Test public void blurIsBoundedPreservesUniformColorAndActuallySoftensEdges() {
        int[] solid = new int[31 * 19];
        java.util.Arrays.fill(solid, 0xff334455);
        QueueBackdropBlur.blur(solid, 31, 19);
        for (int pixel : solid) assertEquals(0xff334455, pixel);
        int[] edge = new int[80 * 60];
        for (int y = 0; y < 60; y++) for (int x = 0; x < 80; x++) edge[y * 80 + x] = x < 40 ? 0xff000000 : 0xffffffff;
        QueueBackdropBlur.blur(edge, 80, 60);
        assertTrue(ArtworkPalette.red(edge[30 * 80 + 35]) > 0);
        assertTrue(ArtworkPalette.red(edge[30 * 80 + 45]) < 255);
        assertEquals(0xff000000, edge[30 * 80]);
        assertEquals(0xffffffff, edge[30 * 80 + 79]);
        assertThrows(IllegalArgumentException.class, () -> QueueBackdropBlur.blur(new int[321], 321, 1));
    }

    @Test public void cancelledBackdropDoesNotPublishOrMutateItsPixels() {
        int[] pixels = {0xff000000, 0xffffffff};
        Thread.currentThread().interrupt();
        try {
            QueueBackdropBlur.blur(pixels, 2, 1);
            assertArrayEquals(new int[]{0xff000000, 0xffffffff}, pixels);
        } finally { Thread.interrupted(); }
    }
}
