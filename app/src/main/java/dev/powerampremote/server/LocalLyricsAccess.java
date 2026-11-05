package dev.powerampremote.server;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Read-only grants belong to Server, independently of pairing and the Phone. */
final class LocalLyricsAccess {
    static final String AUTHORITY = "com.android.externalstorage.documents";
    private static final int MAX_TREES = 4;
    private final ContentResolver resolver;
    private final SharedPreferences preferences;
    private final StorageManager storage;

    LocalLyricsAccess(Context context) {
        resolver = context.getContentResolver();
        preferences = context.getSharedPreferences("local_lyrics_access", Context.MODE_PRIVATE);
        storage = context.getSystemService(StorageManager.class);
    }

    static Intent picker() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
    }

    synchronized boolean remember(Uri tree, int returnedFlags) {
        if (tree == null || !AUTHORITY.equals(tree.getAuthority())
                || !DocumentsContract.isTreeUri(tree)
                || (returnedFlags & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0) return false;
        try {
            String root = DocumentsContract.getTreeDocumentId(tree);
            if (root.indexOf(':') < 1) return false;
            resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            List<String> trees = storedTrees();
            trees.remove(tree.toString());
            trees.add(0, tree.toString());
            while (trees.size() > MAX_TREES) {
                String removed = trees.remove(trees.size() - 1);
                try {
                    resolver.releasePersistableUriPermission(Uri.parse(removed),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (RuntimeException ignored) { /* already revoked */ }
            }
            preferences.edit().putString("trees", new JSONArray(trees).toString()).apply();
            changed(); refreshGrants();
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    synchronized int folderCount() {
        return storedTrees().size();
    }

    synchronized LyricsTextDecoder.Encoding encoding() {
        try { return LyricsTextDecoder.Encoding.valueOf(preferences.getString("encoding", "AUTO")); }
        catch (IllegalArgumentException exception) { return LyricsTextDecoder.Encoding.AUTO; }
    }

    synchronized void encoding(LyricsTextDecoder.Encoding value) {
        if (value == encoding()) return;
        preferences.edit().putString("encoding", value.name()).apply();
        changed();
    }

    synchronized long version() { return Math.max(1, preferences.getLong("version", 1L)); }

    synchronized boolean refreshGrants() {
        int mask = 0;
        List<String> trees = storedTrees();
        for (int i = 0; i < trees.size(); i++) {
            for (UriPermission permission : resolver.getPersistedUriPermissions()) {
                if (permission.isReadPermission() && trees.get(i).equals(permission.getUri().toString())) mask |= 1 << i;
            }
        }
        int previous = preferences.getInt("grant_mask", mask);
        preferences.edit().putInt("grant_mask", mask).apply();
        if (previous != mask) changed();
        return previous != mask;
    }

    private void changed() {
        long value = version();
        preferences.edit().putLong("version", value == Long.MAX_VALUE ? 1 : value + 1).apply();
    }

    synchronized void forget() {
        for (String value : storedTrees()) {
            try {
                resolver.releasePersistableUriPermission(Uri.parse(value),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (RuntimeException ignored) { /* already revoked */ }
        }
        preferences.edit().remove("trees").apply();
        changed(); refreshGrants();
    }

    private List<String> storedTrees() {
        List<String> trees = new ArrayList<>();
        try {
            JSONArray values = new JSONArray(preferences.getString("trees", "[]"));
            for (int i = 0; i < Math.min(values.length(), MAX_TREES); i++) trees.add(values.getString(i));
        } catch (JSONException ignored) { /* corrupt preferences require a fresh grant */ }
        return trees;
    }

    Resolved resolve(String powerampPath) throws AccessException {
        String normalized = powerampPath;
        if (storage != null && normalized != null && normalized.startsWith("/")) {
            for (StorageVolume volume : storage.getStorageVolumes()) {
                File directory = Build.VERSION.SDK_INT >= 30 ? volume.getDirectory()
                        : volume.isPrimary() ? Environment.getExternalStorageDirectory() : null;
                String label = volume.isPrimary() ? "primary" : volume.getUuid();
                if (directory != null && label != null
                        && normalized.startsWith(directory.getAbsolutePath() + '/')) {
                    normalized = label + normalized.substring(directory.getAbsolutePath().length());
                    break;
                }
            }
        }
        LyricsPath path = LyricsPath.parse(normalized);
        if (path == null) throw new AccessException(LyricsResult.Status.UNSUPPORTED);
        boolean mounted = false;
        if (storage != null) {
            for (StorageVolume volume : storage.getStorageVolumes()) {
                String label = volume.isPrimary() ? "primary" : volume.getUuid();
                if (path.volume.equalsIgnoreCase(label)
                        && (Environment.MEDIA_MOUNTED.equals(volume.getState())
                        || Environment.MEDIA_MOUNTED_READ_ONLY.equals(volume.getState()))) mounted = true;
            }
        }
        if (!mounted) throw new AccessException(LyricsResult.Status.PROVIDER_UNAVAILABLE);
        for (String value : storedTrees()) {
            Uri tree = Uri.parse(value);
            if (!AUTHORITY.equals(tree.getAuthority())) continue;
            String root = DocumentsContract.getTreeDocumentId(tree);
            if (!path.coveredBy(root)) continue;
            for (UriPermission permission : resolver.getPersistedUriPermissions()) {
                if (permission.isReadPermission() && tree.equals(permission.getUri())) {
                    String documentId = path.documentId(root);
                    return new Resolved(tree, documentId,
                            root.substring(0, root.indexOf(':') + 1) + path.sidecarRelative());
                }
            }
        }
        throw new AccessException(LyricsResult.Status.ACCESS_REQUIRED);
    }

    final class Resolved {
        private final Uri tree;
        private final String audioId;
        private final String sidecarId;

        Resolved(Uri tree, String audioId, String sidecarId) {
            this.tree = tree;
            this.audioId = audioId;
            this.sidecarId = sidecarId;
        }

        InputStream open(boolean sidecar, LibraryCancellation cancellation) throws IOException {
            String id = sidecar ? findSidecar(cancellation) : audioId;
            if (id == null) throw new FileNotFoundException();
            Uri uri = DocumentsContract.buildDocumentUriUsingTree(tree, id);
            CancellationSignal signal = new CancellationSignal();
            if (cancellation.isCancelled()) throw new IOException("Cancelled");
            // Android ExternalStorageProvider's documented source maps volume:relative exactly.
            // Sidecar existence was checked in its parent; open the resolved document read-only.
            cancellation.attach(signal::cancel);
            android.os.ParcelFileDescriptor descriptor = resolver.openFileDescriptor(uri, "r", signal);
            if (descriptor == null) throw new IOException("Document provider unavailable");
            InputStream input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor);
            cancellation.attach(() -> {
                try { input.close(); } catch (IOException ignored) { /* cancellation */ }
            });
            if (cancellation.isCancelled()) {
                input.close();
                throw new IOException("Cancelled");
            }
            return input;
        }

        private String findSidecar(LibraryCancellation cancellation) throws IOException {
            int slash = audioId.lastIndexOf('/');
            int colon = audioId.indexOf(':');
            String parent = slash > colon ? audioId.substring(0, slash) : audioId.substring(0, colon + 1);
            String name = sidecarId.substring(Math.max(sidecarId.lastIndexOf('/'),
                    sidecarId.indexOf(':')) + 1);
            CancellationSignal signal = new CancellationSignal();
            cancellation.attach(signal::cancel);
            // A single adjacent-directory lookup is required on Android 12: an absent child
            // may fail tree validation with IllegalArgumentException before openFile is reached.
            // No recursion, audio/tag scan, or exception-message parsing is performed.
            try (Cursor cursor = resolver.query(
                    DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent),
                    new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null, signal)) {
                if (cursor == null) throw new IOException("Document provider unavailable");
                int rows = 0;
                while (cursor.moveToNext()) {
                    if (cancellation.isCancelled()) throw new IOException("Cancelled");
                    if (++rows > 4096) throw new LrcParser.TooLargeException();
                    if (name.equals(cursor.getString(1))) return cursor.getString(0);
                }
                return null;
            } finally {
                cancellation.detach();
            }
        }
    }

    static final class AccessException extends Exception {
        private static final long serialVersionUID = 1L;
        final LyricsResult.Status status;
        AccessException(LyricsResult.Status status) { this.status = status; }
    }
}
