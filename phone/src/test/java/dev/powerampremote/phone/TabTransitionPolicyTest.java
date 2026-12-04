package dev.powerampremote.phone;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class TabTransitionPolicyTest {
    @Test
    public void fixedTabOrderProducesExpectedDirection() {
        assertEquals(0, PhoneTab.LIBRARY.ordinal());
        assertEquals(1, PhoneTab.SEARCH.ordinal());
        assertEquals(2, PhoneTab.SETTINGS.ordinal());
        assertEquals(
                TabTransitionPolicy.Direction.TO_RIGHT_TAB,
                TabTransitionPolicy.direction(0, 1)
        );
        assertEquals(
                TabTransitionPolicy.Direction.TO_RIGHT_TAB,
                TabTransitionPolicy.direction(1, 2)
        );
        assertEquals(
                TabTransitionPolicy.Direction.TO_LEFT_TAB,
                TabTransitionPolicy.direction(2, 1)
        );
        assertEquals(
                TabTransitionPolicy.Direction.TO_LEFT_TAB,
                TabTransitionPolicy.direction(2, 0)
        );
        assertEquals(
                TabTransitionPolicy.Direction.NONE,
                TabTransitionPolicy.direction(2, 2)
        );
        assertEquals(
                TabTransitionPolicy.Direction.NONE,
                TabTransitionPolicy.direction(-1, 2)
        );
        assertEquals(
                TabTransitionPolicy.Direction.NONE,
                TabTransitionPolicy.direction(2, 3)
        );
    }

    @Test
    public void rightTabMovesOldLeftAndNewFromRight() {
        TabTransitionPolicy.Direction direction =
                TabTransitionPolicy.direction(0, 2);

        assertEquals(-400f, TabTransitionPolicy.outgoingOffset(direction, 400), 0f);
        assertEquals(400f, TabTransitionPolicy.incomingOffset(direction, 400), 0f);
    }

    @Test
    public void leftTabMovesOldRightAndNewFromLeft() {
        TabTransitionPolicy.Direction direction =
                TabTransitionPolicy.direction(2, 0);

        assertEquals(400f, TabTransitionPolicy.outgoingOffset(direction, 400), 0f);
        assertEquals(-400f, TabTransitionPolicy.incomingOffset(direction, 400), 0f);
    }
}
