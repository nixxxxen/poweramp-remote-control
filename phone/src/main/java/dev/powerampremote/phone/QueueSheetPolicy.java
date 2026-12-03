package dev.powerampremote.phone;

/** One vertical auxiliary transition; a new Back can reverse entry, never duplicate dismissal. */
final class QueueSheetPolicy {
    enum Phase { NEW, ENTERING, SHOWN, DISMISSING, FINISHED }
    private Phase phase = Phase.NEW;
    private long generation;
    private int destination;

    long enter(boolean restored) {
        if (phase != Phase.NEW) return -1;
        phase = restored ? Phase.SHOWN : Phase.ENTERING;
        return ++generation;
    }

    long dismiss(int destinationTab) {
        if (destinationTab < 0 || destinationTab > 3 || phase == Phase.DISMISSING || phase == Phase.FINISHED) return -1;
        destination = destinationTab;
        phase = Phase.DISMISSING;
        return ++generation;
    }

    boolean accepts(long token) { return token == generation; }
    boolean complete(long token) {
        if (!accepts(token)) return false;
        if (phase == Phase.ENTERING) phase = Phase.SHOWN;
        else if (phase == Phase.DISMISSING) phase = Phase.FINISHED;
        else return false;
        return true;
    }
    Phase phase() { return phase; }
    int destination() { return destination; }

    static boolean needsDestinationActivity(int owner, int destination) { return owner != destination; }
    static boolean backClearsSelection(boolean hasSelection) { return hasSelection; }

    /** One pending/visible Queue per retained Player, including the asynchronous backdrop task. */
    static final class LaunchGate {
        private boolean occupied;
        private boolean launched;
        private long generation;
        long begin() {
            if (occupied) return -1;
            occupied = true;
            launched = false;
            return ++generation;
        }
        boolean accepts(long token) { return occupied && generation == token; }
        void launched(long token) { if (accepts(token)) launched = true; }
        void stop() { if (!launched) resume(); }
        void resume() { generation++; occupied = false; launched = false; }
        boolean occupied() { return occupied; }
    }
}
