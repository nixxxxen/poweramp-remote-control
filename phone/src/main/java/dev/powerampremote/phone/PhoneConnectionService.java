package dev.powerampremote.phone;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.OptIn;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.UUID;

/**
 * Foreground owner of LAN discovery, Wi-Fi Direct, API connections, and reconnect state.
 *
 * <p>The activity binds only while visible. Unbinding never stops discovery, a P2P group, or the
 * WebSocket; only the notification Stop action or final service destruction closes the runtime.</p>
 */
@OptIn(markerClass = UnstableApi.class)
public final class PhoneConnectionService extends MediaSessionService
        implements RemoteClientController.Listener {
    static final String ACTION_START =
            "dev.powerampremote.phone.action.START_CONNECTION_SERVICE";
    static final String ACTION_STOP =
            "dev.powerampremote.phone.action.STOP_CONNECTION_SERVICE";
    private static final String ACTION_PAIR_QR =
            "dev.powerampremote.phone.action.PAIR_QR";
    private static final String ACTION_PAIR_MANUAL =
            "dev.powerampremote.phone.action.PAIR_MANUAL";
    private static final String ACTION_REFRESH_LANGUAGE =
            "dev.powerampremote.phone.action.REFRESH_LANGUAGE";
    private static final String ACTION_REFRESH_CONNECTION_SETTINGS =
            "dev.powerampremote.phone.action.REFRESH_CONNECTION_SETTINGS";
    private static final String ACTION_LOCAL_BIND =
            "dev.powerampremote.phone.action.BIND_CONNECTION_SERVICE";
    private static final String ACTION_NOTIFICATION_PREVIOUS =
            "dev.powerampremote.phone.action.NOTIFICATION_PREVIOUS";
    private static final String ACTION_NOTIFICATION_PLAY_PAUSE =
            "dev.powerampremote.phone.action.NOTIFICATION_PLAY_PAUSE";
    private static final String ACTION_NOTIFICATION_NEXT =
            "dev.powerampremote.phone.action.NOTIFICATION_NEXT";
    private static final String EXTRA_INTERNAL_TOKEN =
            "dev.powerampremote.phone.extra.INTERNAL_TOKEN";
    private static final String EXTRA_PAIRING_VALUE =
            "dev.powerampremote.phone.extra.PAIRING_VALUE";
    private static final String EXTRA_PAIRING_DELIVERY_ID =
            "dev.powerampremote.phone.extra.PAIRING_DELIVERY_ID";
    private static final String PROCESS_START_TOKEN = UUID.randomUUID().toString();

    private static final String TAG = "PhoneConnectionService";
    private static final String NOTIFICATION_CHANNEL_ID = "phone_connection";
    private static final int NOTIFICATION_ID = 700;
    private static final int OPEN_ACTIVITY_REQUEST_CODE = 701;
    private static final int STOP_SERVICE_REQUEST_CODE = 702;
    private static final int PREVIOUS_REQUEST_CODE = 703;
    private static final int PLAY_PAUSE_REQUEST_CODE = 704;
    private static final int NEXT_REQUEST_CODE = 705;

    interface Listener extends RemoteClientController.Listener {
        void onPlaybackSnapshot(PlaybackUiSnapshot snapshot);

        default void onQueueAddCompleted(
                long operationId,
                int connectionGeneration,
                QueueAddResult result,
                RemoteClientController.LibraryFailure failure
        ) { }
    }

    static final class QueueAddOperation {
        final long id;
        final int connectionGeneration;
        final boolean inFlight;
        final QueueAddResult result;
        final RemoteClientController.LibraryFailure failure;

        QueueAddOperation(
                long id,
                int connectionGeneration,
                boolean inFlight,
                QueueAddResult result,
                RemoteClientController.LibraryFailure failure
        ) {
            this.id = id;
            this.connectionGeneration = connectionGeneration;
            this.inFlight = inFlight;
            this.result = result;
            this.failure = failure;
        }
    }

    final class LocalBinder extends Binder {
        void addListener(Listener listener) {
            PhoneConnectionService.this.addListener(listener);
        }

        void removeListener(Listener listener) {
            listeners.remove(listener);
        }

        boolean hasPairing() {
            return controller != null && controller.hasPairing();
        }

        boolean isPairingInProgress() {
            return controller != null && controller.isPairingInProgress();
        }

        RemoteClientController.PairingMode pairingMode() {
            return controller == null
                    ? RemoteClientController.PairingMode.NONE : controller.pairingMode();
        }

        RemoteClientController.PairingError consumePairingError() {
            RemoteClientController.PairingError error = currentPairingError;
            currentPairingError = null;
            return error;
        }

        PlayerDeviceSnapshot playerDeviceSnapshot() {
            return PhoneConnectionService.this.playerDeviceSnapshot();
        }

        ConnectionPolicy connectionPolicy() {
            return controller.connectionPolicy();
        }

        boolean switchingTransport() { return controller != null && controller.isSwitchingTransport(); }

        RemoteClientController.SwitchFailure switchFailure() {
            return controller == null ? RemoteClientController.SwitchFailure.NONE
                    : controller.switchFailure();
        }

        boolean switchTransport(DiscoveredServer.Transport transport) {
            return controller != null && controller.switchTransport(transport);
        }

        boolean forgetPairing() {
            if (controller == null) return false;
            currentState = null;
            currentStateServerId = null;
            playbackConnectionGeneration = -1;
            lyricsReadingState = null;
            currentPlaybackSnapshot = null;
            currentArtwork = null;
            currentArtworkData = null;
            if (remoteSessionPlayer != null) {
                remoteSessionPlayer.updateArtwork(null);
                remoteSessionPlayer.updateRemoteState(null, null);
            }
            boolean forgotten = controller.forgetPairing();
            if (forgotten) pairingRequestState.reset();
            return forgotten;
        }

        void play() {
            if (controller != null) controller.play();
        }

        void pause() {
            if (controller != null) controller.pause();
        }

        void previous() {
            if (controller != null) controller.previous();
        }

        void next() {
            if (controller != null) controller.next();
        }

        void seek(int seconds) {
            if (controller != null) controller.seek(seconds);
        }

        void setRating(int rating) {
            if (controller != null) controller.setRating(rating);
        }

        void setShuffle(boolean enabled) {
            if (controller != null) controller.setShuffle(enabled);
        }

        void setVolume(int volume) {
            if (controller != null) controller.setVolume(volume);
        }

        int libraryConnectionGeneration() {
            return controller == null ? -1 : controller.libraryConnectionGeneration();
        }

        RemoteLyrics lyricsSnapshot() { return controller == null ? RemoteLyrics.status(0, "disconnected") : controller.lyricsSnapshot(); }
        String lyricsServerId() { return controller == null ? null : controller.lyricsServerId(); }
        void retryLyrics() { if (controller != null) controller.retryLyrics(); }

        boolean lyricsVisible() { return lyricsVisible; }
        void setLyricsVisible(boolean value) {
            if (lyricsVisible == value) return;
            lyricsVisible = value;
            getSharedPreferences("lyrics_presentation", MODE_PRIVATE).edit().putBoolean("visible", value).apply();
        }
        android.os.Bundle lyricsReadingState() { return lyricsReadingState == null ? null : new android.os.Bundle(lyricsReadingState); }
        void saveLyricsReadingState(android.os.Bundle value) {
            lyricsReadingState = value == null ? null : new android.os.Bundle(value);
        }

        long queueContentGeneration() {
            return controller == null ? 0L : controller.queueContentGeneration();
        }

        void requestLibraryPage(
                LibraryRequest request,
                String pageToken,
                RemoteClientController.LibraryPageCallback callback
        ) {
            if (controller == null) {
                callback.onResult(-1, null, RemoteClientController.LibraryFailure.DISCONNECTED);
                return;
            }
            controller.requestLibraryPage(request, pageToken, callback);
        }

        void requestLibraryCapabilities(
                RemoteClientController.LibraryCapabilitiesCallback callback
        ) {
            if (controller == null) {
                callback.onResult(
                        -1,
                        null,
                        RemoteClientController.LibraryFailure.DISCONNECTED
                );
                return;
            }
            controller.requestLibraryCapabilities(callback);
        }

        void requestCategorizedSearch(
                CategorizedSearchRequest request,
                RemoteClientController.CategorizedSearchCallback callback
        ) {
            if (controller == null) {
                callback.onResult(
                        -1,
                        null,
                        RemoteClientController.LibraryFailure.DISCONNECTED
                );
                return;
            }
            controller.requestCategorizedSearch(request, callback);
        }

        void playLibraryTarget(
                LibraryPlayTarget target,
                RemoteClientController.LibraryActionCallback callback
        ) {
            if (controller == null) {
                callback.onResult(-1, RemoteClientController.LibraryFailure.DISCONNECTED);
                return;
            }
            controller.playLibraryTarget(target, callback);
        }

        QueueAddOperation queueAddOperation() {
            return queueAddOperation;
        }

        long addToQueue(QueueAddRequest request) {
            if (controller == null || queueAddOperation != null
                    && queueAddOperation.inFlight) return -1L;
            if (queueAddOperationSequence == Long.MAX_VALUE) {
                queueAddOperationSequence = 0L;
            }
            long operationId = ++queueAddOperationSequence;
            int generation = controller.libraryConnectionGeneration();
            queueAddOperation = new QueueAddOperation(
                    operationId, generation, true, null, null
            );
            controller.addToQueue(request, (resultGeneration, result, failure) ->
                    mainHandler.post(() -> finishQueueAdd(
                            operationId, resultGeneration, result, failure
                    ))
            );
            return operationId;
        }

        void requestLibraryArtwork(
                String artworkPath,
            RemoteClientController.LibraryArtworkCallback callback
        ) {
            if (controller == null) {
                callback.onResult(
                        -1,
                        null,
                        null,
                        RemoteClientController.LibraryArtworkFailure.TRANSIENT_FAILURE
                );
                return;
            }
            controller.requestLibraryArtwork(artworkPath, callback);
        }

        LibraryArtworkKey libraryArtworkKey(String artworkPath) {
            return controller == null ? null : controller.libraryArtworkKey(artworkPath);
        }

        Bitmap cachedLibraryArtwork(LibraryArtworkKey key) {
            return controller == null ? null : controller.cachedLibraryArtwork(key);
        }

        RepresentativeArtworkKey representativeArtworkKey(
                String categoryType,
                long categoryId
        ) {
            return controller == null
                    ? null : controller.representativeArtworkKey(categoryType, categoryId);
        }

        Bitmap cachedRepresentativeArtwork(RepresentativeArtworkKey key) {
            return controller == null
                    ? null : controller.cachedRepresentativeArtwork(key);
        }

        void rememberRepresentativeCandidates(
                RepresentativeArtworkKey key,
                java.util.List<LibraryItem> items
        ) {
            if (controller != null) controller.rememberRepresentativeCandidates(key, items);
        }

        void requestRepresentativeArtwork(
                RepresentativeArtworkKey key,
                RemoteClientController.RepresentativeArtworkCallback callback
        ) {
            if (controller == null) {
                callback.onResult(-1, key, null);
                return;
            }
            controller.requestRepresentativeArtwork(key, callback);
        }

        void retryDirectConnection() {
            if (controller != null) controller.retryDirectConnection();
        }

        void retryLanDiscovery() {
            if (controller != null) controller.retryLanDiscovery();
        }

        void onDirectPermissionOrSettingsChanged() {
            if (controller != null) controller.onDirectPermissionOrSettingsChanged();
        }
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private long queueAddOperationSequence;
    private QueueAddOperation queueAddOperation;
    private final LocalBinder binder = new LocalBinder();
    private final String notificationActionToken = UUID.randomUUID().toString();
    private final PairingRequestState pairingRequestState = new PairingRequestState();

    private RemoteClientController controller;
    private NotificationManager notificationManager;
    private RemoteClientController.Status currentStatus =
            RemoteClientController.Status.SEARCHING;
    private long currentRetryDelayMilliseconds;
    private RemoteState currentState;
    private int playbackConnectionGeneration = -1;
    private String currentStateServerId;
    private boolean lyricsVisible;
    private android.os.Bundle lyricsReadingState;
    private PlaybackUiSnapshot currentPlaybackSnapshot;
    private Bitmap currentArtwork;
    private byte[] currentArtworkData;
    private RemoteClientController.PairingError currentPairingError;
    private RemoteSessionPlayer remoteSessionPlayer;
    private MediaSession mediaSession;
    private boolean foreground;
    private boolean destroyed;

    static void start(Context context) {
        startWithIntent(context, ACTION_START, null, null);
    }

    static void requestQrPairing(
            Context context,
            String scannedContents,
            String deliveryId
    ) {
        PairingRequest request = PairingRequest.qr(scannedContents, deliveryId);
        startWithIntent(context, ACTION_PAIR_QR, request.value, deliveryId);
    }

    static void requestManualPairing(Context context, String enteredToken) {
        PairingRequest request = PairingRequest.manualToken(enteredToken);
        startWithIntent(context, ACTION_PAIR_MANUAL, request.value, null);
    }

    static void refreshLanguage(Context context) {
        Intent intent = new Intent(context, PhoneConnectionService.class)
                .setAction(ACTION_REFRESH_LANGUAGE)
                .setPackage(context.getPackageName())
                .putExtra(EXTRA_INTERNAL_TOKEN, PROCESS_START_TOKEN);
        context.startService(intent);
    }

    static void refreshConnectionSettings(Context context) {
        startWithIntent(context, ACTION_REFRESH_CONNECTION_SETTINGS, null, null);
    }

    static Intent bindingIntent(Context context) {
        return new Intent(context, PhoneConnectionService.class)
                .setAction(ACTION_LOCAL_BIND)
                .setPackage(context.getPackageName());
    }

    private static void startWithIntent(
            Context context,
            String action,
            String pairingValue,
            String pairingDeliveryId
    ) {
        Intent intent = new Intent(context, PhoneConnectionService.class)
                .setAction(action)
                .setPackage(context.getPackageName())
                .putExtra(EXTRA_INTERNAL_TOKEN, PROCESS_START_TOKEN);
        if (pairingValue != null) intent.putExtra(EXTRA_PAIRING_VALUE, pairingValue);
        if (pairingDeliveryId != null) {
            intent.putExtra(EXTRA_PAIRING_DELIVERY_ID, pairingDeliveryId);
        }
        context.startForegroundService(intent);
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(PhoneLocale.wrap(newBase));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        lyricsVisible = savedLyricsVisible(this);
        ConnectionDiagnostics.setEnabled(new ConnectionPreferences(this).developerMode());
        notificationManager = getSystemService(NotificationManager.class);
        createNotificationChannel();
        controller = new RemoteClientController(this, this);
        createMediaSessionRuntime();
        Log.i(TAG, "Connection runtime created");
    }

    private void createMediaSessionRuntime() {
        if (remoteSessionPlayer != null || mediaSession != null) return;
        remoteSessionPlayer = new RemoteSessionPlayer(
                Looper.getMainLooper(),
                new RemoteSessionPlayer.CommandSink() {
                    @Override
                    public void play() { controller.play(); }

                    @Override
                    public void pause() { controller.pause(); }

                    @Override
                    public void previous() { controller.previous(); }

                    @Override
                    public void next() { controller.next(); }

                    @Override
                    public void seek(int positionSeconds) {
                        controller.seek(positionSeconds);
                    }

                    @Override
                    public void setVolume(int volume) {
                        controller.setVolume(volume);
                    }
                }
        );
        mediaSession = new MediaSession.Builder(this, remoteSessionPlayer)
                .setId("poweramp-remote-phone")
                .setSessionActivity(activityPendingIntent())
                .build();
        remoteSessionPlayer.updateConnection(isConnectedStatus(currentStatus));
        if (currentState != null) {
            remoteSessionPlayer.updateRemoteState(currentState, currentPlaybackSnapshot);
        }
        if (currentArtworkData != null) remoteSessionPlayer.updateArtwork(currentArtworkData);
        Log.i(TAG, "MediaSession proxy runtime created");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        int inheritedResult = super.onStartCommand(intent, flags, startId);
        String action = intent == null ? null : intent.getAction();
        if (isInternalRuntimeAction(action)
                && !PROCESS_START_TOKEN.equals(intent.getStringExtra(EXTRA_INTERNAL_TOKEN))) {
            Log.w(TAG, "Rejected external connection-service runtime action");
            stopSelfResult(startId);
            return START_NOT_STICKY;
        }
        if (isNotificationAction(action) && !isTrustedNotificationAction(intent)) {
            Log.w(TAG, "Rejected untrusted notification action");
            return inheritedResult;
        }
        if (intent != null && !isInternalRuntimeAction(action)
                && !isNotificationAction(action)
                && !Intent.ACTION_MEDIA_BUTTON.equals(action)) {
            Log.w(TAG, "Rejected unsupported external service start action");
            stopSelfResult(startId);
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            Log.i(TAG, "Explicit notification Stop requested");
            controller.stop();
            currentStatus = RemoteClientController.Status.SEARCHING;
            currentRetryDelayMilliseconds = 0L;
            releaseMediaSessionRuntime();
            removeForegroundNotification();
            stopSelfResult(startId);
            return START_NOT_STICKY;
        }

        try {
            if (isInternalRuntimeAction(action)) createMediaSessionRuntime();
            if (mediaSession == null || remoteSessionPlayer == null) {
                Log.w(TAG, "Ignoring media start after explicit Stop");
                stopSelfResult(startId);
                return START_NOT_STICKY;
            }
            promoteToForeground();
            controller.start();
            if (ACTION_REFRESH_LANGUAGE.equals(action)) createNotificationChannel();
            if (ACTION_REFRESH_CONNECTION_SETTINGS.equals(action)) {
                ConnectionPreferences preferences = new ConnectionPreferences(this);
                ConnectionDiagnostics.setEnabled(preferences.developerMode());
                controller.changeConnectionPolicy(preferences.policy());
            }
            submitPairingRequest(intent, action);
            pairingRequestState.dispatchTo(controller);
            dispatchTrustedNotificationAction(action);
            Log.i(TAG, "Connection runtime started or already active");
            return START_STICKY;
        } catch (RuntimeException exception) {
            Log.e(TAG, "Unable to start foreground connection runtime");
            controller.stop();
            removeForegroundNotification();
            stopSelfResult(startId);
            return START_NOT_STICKY;
        }
    }

    private void submitPairingRequest(Intent intent, String action) {
        if (!ACTION_PAIR_QR.equals(action) && !ACTION_PAIR_MANUAL.equals(action)) return;
        try {
            String value = intent == null ? null : intent.getStringExtra(EXTRA_PAIRING_VALUE);
            if (ACTION_PAIR_QR.equals(action)) {
                String deliveryId = intent == null
                        ? null : intent.getStringExtra(EXTRA_PAIRING_DELIVERY_ID);
                PairingRequestState.Submission submission =
                        pairingRequestState.submitQr(value, deliveryId);
                switch (submission.status) {
                    case ACCEPTED:
                        currentPairingError = null;
                        break;
                    case DUPLICATE_ACTIVE:
                        // Replay the service-owned status so Activity state follows the one active
                        // request without dispatching another exchange.
                        publishCurrentStatus();
                        break;
                    case REPLAY_SUCCESS:
                        publishPairingSuccess(submission.successfulDeviceName);
                        break;
                    case REPLAY_FAILURE:
                        publishPairingFailure(submission.failure);
                        break;
                    default:
                        throw new IllegalStateException("Unknown QR submission outcome");
                }
            } else {
                pairingRequestState.submitManualToken(value);
                currentPairingError = null;
            }
        } catch (IllegalArgumentException exception) {
            publishPairingFailure(ACTION_PAIR_QR.equals(action)
                    ? RemoteClientController.PairingError.INVALID_QR
                    : RemoteClientController.PairingError.INVALID_TOKEN);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        IBinder mediaBinder = super.onBind(intent);
        if (mediaBinder != null) return mediaBinder;
        if (intent != null
                && ACTION_LOCAL_BIND.equals(intent.getAction())) {
            // LocalBinder exposes no Binder transaction protocol, so an out-of-process caller
            // cannot invoke these package-private methods even though MediaSessionService itself
            // must be exported for Android media controllers.
            return binder;
        }
        Log.w(TAG, "Rejected non-Media3 service binding");
        return null;
    }

    @Override
    public MediaSession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public void onUpdateNotification(MediaSession session, boolean startInForegroundRequired) {
        if (startInForegroundRequired && !foreground) promoteToForeground();
        else updateNotification();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Log.d(TAG, "Phone task removed; keeping connection and MediaSession runtime active");
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        createNotificationChannel();
        updateNotification();
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        listeners.clear();
        if (controller != null) controller.close();
        releaseMediaSessionRuntime();
        currentArtwork = null;
        currentArtworkData = null;
        mainHandler.removeCallbacksAndMessages(null);
        removeForegroundNotification();
        Log.i(TAG, "Connection runtime destroyed");
        super.onDestroy();
    }

    private void releaseMediaSessionRuntime() {
        boolean released = mediaSession != null || remoteSessionPlayer != null;
        if (mediaSession != null) {
            mediaSession.release();
            mediaSession = null;
        }
        if (remoteSessionPlayer != null) {
            remoteSessionPlayer.release();
            remoteSessionPlayer = null;
        }
        if (released) Log.i(TAG, "MediaSession proxy runtime released");
    }

    @Override
    public void onStatusChanged(
            RemoteClientController.Status status,
            long retryDelayMilliseconds
    ) {
        boolean freezingPlayback = !isConnectedStatus(status) && isConnectedStatus(currentStatus)
                && currentPlaybackSnapshot != null;
        if (freezingPlayback) {
            playbackConnectionGeneration = -1;
            currentPlaybackSnapshot = currentPlaybackSnapshot.frozenAt(
                    SystemClock.elapsedRealtime()
            );
            if (remoteSessionPlayer != null && currentState != null) {
                remoteSessionPlayer.updateRemoteState(currentState, currentPlaybackSnapshot);
            }
        }
        currentStatus = status;
        currentRetryDelayMilliseconds = retryDelayMilliseconds;
        if (status == RemoteClientController.Status.AUTH_REQUIRED) {
            pairingRequestState.reset();
        }
        if (remoteSessionPlayer != null) {
            remoteSessionPlayer.updateConnection(isConnectedStatus(status));
        }
        publishCurrentStatus();
        if (freezingPlayback) {
            for (Listener listener : listeners) listener.onPlaybackSnapshot(currentPlaybackSnapshot);
        }
        updateNotification();
    }

    private void publishCurrentStatus() {
        for (Listener listener : listeners) {
            listener.onStatusChanged(currentStatus, currentRetryDelayMilliseconds);
        }
    }

    @Override
    public void onPairingFailed(RemoteClientController.PairingError error) {
        pairingRequestState.onPairingFailed(error);
        publishPairingFailure(error);
    }

    private void publishPairingFailure(RemoteClientController.PairingError error) {
        currentPairingError = error;
        for (Listener listener : listeners) listener.onPairingFailed(error);
    }

    @Override
    public void onPairingSucceeded(String serviceName) {
        pairingRequestState.onPairingSucceeded(serviceName);
        publishPairingSuccess(serviceName);
    }

    private void publishPairingSuccess(String serviceName) {
        currentPairingError = null;
        for (Listener listener : listeners) listener.onPairingSucceeded(serviceName);
        updateNotification();
    }

    @Override
    public void onStateChanged(RemoteState state, long receivedRealtimeMilliseconds) {
        String serverId = controller == null ? null : controller.pairedServerId();
        int generation = controller == null ? -1 : controller.libraryConnectionGeneration();
        boolean sameConnection = generation >= 0 && generation == playbackConnectionGeneration
                && serverId != null && serverId.equals(currentStateServerId);
        currentPlaybackSnapshot = PlaybackUiSnapshot.reconcile(
                currentPlaybackSnapshot, currentState, state, receivedRealtimeMilliseconds, sameConnection);
        currentState = state;
        currentStateServerId = serverId;
        playbackConnectionGeneration = generation;
        if (remoteSessionPlayer != null) {
            remoteSessionPlayer.updateRemoteState(state, currentPlaybackSnapshot);
        }
        for (Listener listener : listeners) {
            listener.onStateChanged(state, receivedRealtimeMilliseconds);
            listener.onPlaybackSnapshot(currentPlaybackSnapshot);
        }
        updateNotification();
    }

    @Override
    public void onArtworkChanged(Bitmap artwork) {
        currentArtwork = artwork;
        for (Listener listener : listeners) listener.onArtworkChanged(artwork);
        updateNotification();
    }

    @Override
    public void onArtworkBytesChanged(byte[] artwork) {
        currentArtworkData = artwork == null ? null : artwork.clone();
        if (remoteSessionPlayer != null) remoteSessionPlayer.updateArtwork(currentArtworkData);
    }

    @Override public void onLyricsChanged(String serverId, RemoteLyrics lyrics) {
        for (Listener listener : listeners) listener.onLyricsChanged(serverId, lyrics);
    }

    @Override
    public void onCommandError(boolean authenticationError) {
        for (Listener listener : listeners) listener.onCommandError(authenticationError);
    }

    private void addListener(Listener listener) {
        if (listener == null || destroyed) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post(() -> addListener(listener));
            return;
        }
        listeners.addIfAbsent(listener);
        listener.onStatusChanged(currentStatus, currentRetryDelayMilliseconds);
        // Pairing can change while the host is stopped and before the next device sends a snapshot.
        PlaybackUiSnapshot playbackSnapshot = currentPlaybackSnapshot;
        boolean replayPlayback = currentState != null && playbackSnapshot != null
                && currentStateServerId != null && controller != null
                && currentStateServerId.equals(controller.pairedServerId());
        if (replayPlayback) {
            listener.onStateChanged(currentState, playbackSnapshot.confirmedRealtimeMilliseconds());
            listener.onPlaybackSnapshot(playbackSnapshot);
        }
        listener.onArtworkChanged(replayPlayback ? currentArtwork : null);
        if (controller != null) listener.onLyricsChanged(controller.lyricsServerId(), controller.lyricsSnapshot());
        QueueAddOperation operation = queueAddOperation;
        if (operation != null && !operation.inFlight) {
            listener.onQueueAddCompleted(
                    operation.id,
                    operation.connectionGeneration,
                    operation.result,
                    operation.failure
            );
        }
    }

    private void finishQueueAdd(
            long operationId,
            int connectionGeneration,
            QueueAddResult result,
            RemoteClientController.LibraryFailure failure
    ) {
        if (destroyed) return;
        QueueAddOperation current = queueAddOperation;
        if (current == null || current.id != operationId || !current.inFlight) return;
        queueAddOperation = new QueueAddOperation(
                operationId, connectionGeneration, false, result, failure
        );
        for (Listener listener : listeners) {
            listener.onQueueAddCompleted(
                    operationId, connectionGeneration, result, failure
            );
        }
    }

    private PlayerDeviceSnapshot playerDeviceSnapshot() {
        if (controller == null || !controller.hasPairing()) {
            return new PlayerDeviceSnapshot(
                    false,
                    null,
                    null,
                    null,
                    PlayerDeviceSnapshot.Connection.DISCONNECTED,
                    PlayerDeviceSnapshot.Transport.NONE,
                    null,
                    currentStatus,
                    PairingQrPayload.API_VERSION
            );
        }
        DiscoveredServer endpoint = controller.currentEndpoint();
        boolean connected = isConnectedStatus(currentStatus);
        PlayerDeviceSnapshot.Transport transport = PlayerDeviceSnapshot.Transport.NONE;
        if (connected && endpoint != null) {
            transport = endpoint.transport == DiscoveredServer.Transport.WIFI_DIRECT
                    ? PlayerDeviceSnapshot.Transport.WIFI_DIRECT
                    : PlayerDeviceSnapshot.Transport.LAN;
        }
        return new PlayerDeviceSnapshot(
                true,
                controller.pairedDeviceName(),
                controller.pairedServiceName(),
                controller.pairedServerId(),
                connected
                        ? PlayerDeviceSnapshot.Connection.CONNECTED
                        : PlayerDeviceSnapshot.Connection.DISCONNECTED,
                transport,
                endpoint == null ? null : endpoint.addressLabel(),
                currentStatus,
                PairingQrPayload.API_VERSION
        );
    }

    private void createNotificationChannel() {
        if (notificationManager == null) return;
        Context localized = PhoneLocale.wrap(this);
        NotificationChannel channel = new NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                localized.getString(R.string.connection_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription(
                localized.getString(R.string.connection_service_channel_description)
        );
        channel.setShowBadge(false);
        notificationManager.createNotificationChannel(channel);
    }

    private void promoteToForeground() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                            | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        foreground = true;
    }

    private void updateNotification() {
        if (!foreground || notificationManager == null || destroyed) return;
        notificationManager.notify(NOTIFICATION_ID, buildNotification());
    }

    private Notification buildNotification() {
        Context localized = PhoneLocale.wrap(this);
        PendingIntent openPendingIntent = activityPendingIntent();
        PendingIntent stopPendingIntent = notificationPendingIntent(
                ACTION_STOP,
                STOP_SERVICE_REQUEST_CODE
        );

        int contentResource;
        switch (currentStatus) {
            case CONNECTED:
                contentResource = R.string.connection_service_notification_lan;
                break;
            case CONNECTED_DIRECT:
                contentResource = R.string.connection_service_notification_direct;
                break;
            case DIRECT_PERMISSION_REQUIRED:
            case DIRECT_LOCATION_REQUIRED:
            case DIRECT_WIFI_REQUIRED:
            case DIRECT_UNSUPPORTED:
            case DIRECT_ACTION_REQUIRED:
            case AUTH_REQUIRED:
            case ERROR:
                contentResource = R.string.connection_service_notification_action;
                break;
            default:
                contentResource = R.string.connection_service_notification_searching;
                break;
        }

        boolean playing = currentState != null
                && "playing".equals(currentState.playbackState);
        String title = currentState != null && currentState.hasTrack
                && currentState.title != null && !currentState.title.trim().isEmpty()
                ? currentState.title
                : localized.getString(R.string.connection_service_notification_title);
        String detail = currentState != null && currentState.hasTrack
                && currentState.artist != null && !currentState.artist.trim().isEmpty()
                ? currentState.artist : localized.getString(contentResource);

        Notification.Builder builder = new Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(detail)
                .setContentIntent(openPendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setColor(getColor(R.color.accent))
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_previous),
                        localized.getString(R.string.previous_track),
                        notificationPendingIntent(
                                ACTION_NOTIFICATION_PREVIOUS,
                                PREVIOUS_REQUEST_CODE
                        )
                ).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(
                                this,
                                playing ? R.drawable.ic_pause : R.drawable.ic_play
                        ),
                        localized.getString(playing ? R.string.pause : R.string.play),
                        notificationPendingIntent(
                                ACTION_NOTIFICATION_PLAY_PAUSE,
                                PLAY_PAUSE_REQUEST_CODE
                        )
                ).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_next),
                        localized.getString(R.string.next_track),
                        notificationPendingIntent(
                                ACTION_NOTIFICATION_NEXT,
                                NEXT_REQUEST_CODE
                        )
                ).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_notification),
                        localized.getString(R.string.connection_service_notification_stop),
                        stopPendingIntent
                ).build());
        if (mediaSession != null) {
            builder.setStyle(new Notification.MediaStyle()
                    .setMediaSession(mediaSession.getPlatformToken())
                    .setShowActionsInCompactView(0, 1, 2));
        }
        if (currentArtwork != null) builder.setLargeIcon(currentArtwork);
        String serviceName = controller == null ? null : controller.pairedServiceName();
        if (serviceName != null) builder.setSubText(serviceName);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return builder.build();
    }

    private PendingIntent notificationPendingIntent(String action, int requestCode) {
        Intent intent = new Intent(this, PhoneConnectionService.class)
                .setAction(action)
                .setPackage(getPackageName())
                .putExtra(EXTRA_INTERNAL_TOKEN, notificationActionToken);
        return PendingIntent.getService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private PendingIntent activityPendingIntent() {
        Intent openIntent = new Intent(this, MainActivity.class)
                .setAction(MainActivity.ACTION_OPEN_PLAYER)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(
                this,
                OPEN_ACTIVITY_REQUEST_CODE,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private boolean isTrustedNotificationAction(Intent intent) {
        return intent != null && notificationActionToken.equals(
                intent.getStringExtra(EXTRA_INTERNAL_TOKEN)
        );
    }

    private static boolean isNotificationAction(String action) {
        return ACTION_STOP.equals(action)
                || ACTION_NOTIFICATION_PREVIOUS.equals(action)
                || ACTION_NOTIFICATION_PLAY_PAUSE.equals(action)
                || ACTION_NOTIFICATION_NEXT.equals(action);
    }

    private static boolean isInternalRuntimeAction(String action) {
        return ACTION_START.equals(action)
                || ACTION_PAIR_QR.equals(action)
                || ACTION_PAIR_MANUAL.equals(action)
                || ACTION_REFRESH_CONNECTION_SETTINGS.equals(action)
                || ACTION_REFRESH_LANGUAGE.equals(action);
    }

    private void dispatchTrustedNotificationAction(String action) {
        if (remoteSessionPlayer == null) return;
        if (ACTION_NOTIFICATION_PREVIOUS.equals(action)) {
            remoteSessionPlayer.seekToPreviousMediaItem();
        } else if (ACTION_NOTIFICATION_NEXT.equals(action)) {
            remoteSessionPlayer.seekToNextMediaItem();
        } else if (ACTION_NOTIFICATION_PLAY_PAUSE.equals(action)) {
            if (remoteSessionPlayer.getPlayWhenReady()) remoteSessionPlayer.pause();
            else remoteSessionPlayer.play();
        }
    }

    private static boolean isConnectedStatus(RemoteClientController.Status status) {
        return status == RemoteClientController.Status.CONNECTED
                || status == RemoteClientController.Status.CONNECTED_DIRECT;
    }

    static boolean savedLyricsVisible(Context context) {
        return context.getSharedPreferences("lyrics_presentation", MODE_PRIVATE).getBoolean("visible", false);
    }

    private void removeForegroundNotification() {
        if (!foreground) return;
        foreground = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
    }
}
