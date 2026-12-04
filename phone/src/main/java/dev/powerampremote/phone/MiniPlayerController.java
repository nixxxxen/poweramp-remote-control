package dev.powerampremote.phone;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Shared listener and renderer for the fixed mini-player used by non-Player main tabs. */
final class MiniPlayerController implements PhoneConnectionService.Listener {
    private final Activity activity;
    private final ComposeMiniPlayer root;
    private final MiniPlayerPresentation presentation = new MiniPlayerPresentation();

    private PhoneConnectionService.LocalBinder binder;
    private MiniPlayerPresentation.Model model = presentation.model();
    private Bitmap artwork;

    MiniPlayerController(Activity activity) {
        this.activity = activity;
        root = activity.findViewById(R.id.mini_player);
        root.initialize(() -> {
            root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            BottomNavigation.open(activity, BottomNavigation.Tab.PLAYER);
        }, () -> {
            PhoneConnectionService.LocalBinder activeBinder = binder;
            if (activeBinder == null || !model.controlsEnabled) return;
            root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (model.playing) activeBinder.pause();
            else activeBinder.play();
        });
        render();
    }

    void attach(PhoneConnectionService.LocalBinder binder) {
        detach();
        if (binder == null) return;
        // Every bind starts only from the service replay. This clears a stale Activity copy after
        // Forget or a Server change, while retained disconnected snapshots are replayed normally.
        artwork = null;
        model = presentation.reset();
        render();
        this.binder = binder;
        binder.addListener(this);
    }

    void detach() {
        PhoneConnectionService.LocalBinder attached = binder;
        binder = null;
        if (attached != null) attached.removeListener(this);
        model = presentation.updateConnection(false);
        render();
    }

    void onServiceDisconnected() {
        binder = null;
        model = presentation.updateConnection(false);
        render();
    }

    @Override
    public void onStatusChanged(
            RemoteClientController.Status status,
            long retryDelayMilliseconds
    ) {
        model = presentation.updateConnection(
                status == RemoteClientController.Status.CONNECTED
                        || status == RemoteClientController.Status.CONNECTED_DIRECT
        );
        render();
    }

    @Override
    public void onStateChanged(RemoteState state, long receivedRealtimeMilliseconds) {
        model = presentation.updateState(state);
        if (!model.artworkVisible) artwork = null;
        render();
    }

    @Override
    public void onArtworkChanged(Bitmap artwork) {
        model = presentation.updateArtwork(artwork != null);
        if (artwork != null && model.artworkVisible) this.artwork = artwork;
        else if (!model.artworkVisible) this.artwork = null;
        render();
    }

    @Override public void onPairingFailed(RemoteClientController.PairingError error) { }
    @Override public void onPairingSucceeded(String serviceName) { }
    @Override public void onCommandError(boolean authenticationError) { }
    @Override public void onPlaybackSnapshot(PlaybackUiSnapshot snapshot) { }

    private void render() {
        root.setVisibility(model.visible ? View.VISIBLE : View.GONE);
        if (!model.visible) {
            root.render(null, null, null, false, false);
            return;
        }
        root.render(textOrFallback(model.title, R.string.unknown_title),
                textOrFallback(model.artist, R.string.unknown_artist),
                model.artworkVisible ? artwork : null, model.playing, model.controlsEnabled);
    }

    private String textOrFallback(String value, int fallback) {
        return value == null || value.trim().isEmpty() ? activity.getString(fallback) : value;
    }
}
