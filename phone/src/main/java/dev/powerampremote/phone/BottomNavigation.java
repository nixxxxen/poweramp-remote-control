package dev.powerampremote.phone;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.content.Intent;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.ImageButton;

import java.util.WeakHashMap;

/** Fixed tab chrome plus content-only transitions over the one service-owned runtime. */
final class BottomNavigation {
    private static final String EXTRA_TRANSITION_FROM =
            "dev.powerampremote.phone.extra.TAB_TRANSITION_FROM";
    private static final String EXTRA_TRANSITION_TO =
            "dev.powerampremote.phone.extra.TAB_TRANSITION_TO";
    private static final long EXIT_DURATION_MILLISECONDS = 130L;
    private static final long ENTER_DURATION_MILLISECONDS = 170L;
    private static final WeakHashMap<Activity, Binding> BINDINGS = new WeakHashMap<>();

    enum Tab {
        PLAYER(0),
        LIBRARY(1),
        SEARCH(2),
        SETTINGS(3);

        final int index;

        Tab(int index) {
            this.index = index;
        }
    }

    private static final class Binding {
        Tab selected;
        View content;
        boolean auxiliary;
        boolean transitionRunning;
        long generation;
        final QueueSheetPolicy.LaunchGate queueLaunch = new QueueSheetPolicy.LaunchGate();
        QueueSheetTransition queueSheet;
    }

    static void bind(Activity activity, Tab selected, View content) {
        if (content == null) {
            throw new IllegalArgumentException("Tab content is required");
        }
        Binding binding = BINDINGS.get(activity);
        if (binding == null) {
            binding = new Binding();
            BINDINGS.put(activity, binding);
        }
        binding.selected = selected;
        binding.content = content;
        binding.auxiliary = false;

        ImageButton player = activity.findViewById(R.id.nav_player);
        ImageButton library = activity.findViewById(R.id.nav_library);
        ImageButton search = activity.findViewById(R.id.nav_search);
        ImageButton settings = activity.findViewById(R.id.nav_settings);
        style(player, selected == Tab.PLAYER);
        style(library, selected == Tab.LIBRARY);
        style(search, selected == Tab.SEARCH);
        style(settings, selected == Tab.SETTINGS);
        player.setOnClickListener(view -> select(activity, view, Tab.PLAYER));
        library.setOnClickListener(view -> select(activity, view, Tab.LIBRARY));
        search.setOnClickListener(view -> select(activity, view, Tab.SEARCH));
        settings.setOnClickListener(view -> select(activity, view, Tab.SETTINGS));
        consumePendingEnter(activity, binding);
    }

    /** Binds the standard four tabs while an auxiliary screen belongs to one tab. */
    static void bindAuxiliary(Activity activity, Tab owner, View content) {
        if (content == null || owner == null) {
            throw new IllegalArgumentException("Auxiliary navigation requires an owner and content");
        }
        Binding binding = BINDINGS.get(activity);
        if (binding == null) {
            binding = new Binding();
            BINDINGS.put(activity, binding);
        }
        binding.selected = owner;
        binding.content = content;
        binding.auxiliary = true;

        ImageButton player = activity.findViewById(R.id.nav_player);
        ImageButton library = activity.findViewById(R.id.nav_library);
        ImageButton search = activity.findViewById(R.id.nav_search);
        ImageButton settings = activity.findViewById(R.id.nav_settings);
        style(player, owner == Tab.PLAYER);
        style(library, owner == Tab.LIBRARY);
        style(search, owner == Tab.SEARCH);
        style(settings, owner == Tab.SETTINGS);
        player.setOnClickListener(view -> select(activity, view, Tab.PLAYER));
        library.setOnClickListener(view -> select(activity, view, Tab.LIBRARY));
        search.setOnClickListener(view -> select(activity, view, Tab.SEARCH));
        settings.setOnClickListener(view -> select(activity, view, Tab.SETTINGS));
    }

    static boolean open(Activity activity, Tab tab) {
        return request(activity, tab);
    }

    /** Player keeps its window stationary; only the existing auxiliary Queue content moves. */
    @SuppressWarnings("deprecation")
    static boolean openQueue(Activity activity) {
        Binding binding = BINDINGS.get(activity);
        if (binding == null || binding.auxiliary || binding.transitionRunning) return false;
        long launch = binding.queueLaunch.begin();
        if (launch < 0) return false;
        QueueBackdrop.prepare(activity, binding.content, () -> {
            if (!binding.queueLaunch.accepts(launch) || activity.isFinishing() || activity.isDestroyed()) return;
            if (!activity.hasWindowFocus()) {
                binding.queueLaunch.resume();
                QueueBackdrop.clear();
                return;
            }
            binding.queueLaunch.launched(launch);
            activity.startActivity(new Intent(activity, QueueActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            activity.overridePendingTransition(0, 0);
        });
        return true;
    }

    static void onPlayerResumed(Activity activity) {
        Binding binding = BINDINGS.get(activity);
        if (binding != null) binding.queueLaunch.resume();
        QueueBackdrop.clear();
    }

    static void presentQueue(QueueActivity activity, boolean restored) {
        Binding binding = BINDINGS.get(activity);
        if (binding == null || binding.queueSheet != null) return;
        binding.queueSheet = new QueueSheetTransition(binding.content, destination -> {
            Tab tab = Tab.values()[destination];
            if (QueueSheetPolicy.needsDestinationActivity(binding.selected.index, destination)) {
                // A vertical dismissal is the ENTIRE auxiliary transition. Do not attach tab-enter
                // extras or reveal the old Player before the requested destination covers it.
                navigateNow(activity, tab, null);
            }
            activity.finishAfterSheet();
        });
        binding.queueSheet.show(restored);
    }

    static boolean closeQueue(Activity activity) {
        Binding binding = BINDINGS.get(activity);
        if (binding == null || binding.queueSheet == null) return false;
        binding.queueSheet.dismiss(binding.selected.index);
        return true;
    }

    static void cancel(Activity activity) {
        Binding binding = BINDINGS.get(activity);
        if (binding == null) return;
        boolean wasPreparing = binding.queueLaunch.occupied();
        binding.queueLaunch.stop();
        if (wasPreparing && !binding.queueLaunch.occupied()) QueueBackdrop.clear();
        if (binding.queueSheet != null) {
            binding.queueSheet.onHostStop();
            return;
        }
        binding.generation++;
        binding.transitionRunning = false;
        if (binding.content != null) {
            binding.content.animate().setListener(null);
            binding.content.animate().cancel();
            binding.content.setTranslationX(0f);
        }
    }

    static void release(Activity activity) {
        cancel(activity);
        Binding binding = BINDINGS.remove(activity);
        if (binding != null && binding.queueSheet != null) binding.queueSheet.dispose();
    }

    private static void select(Activity activity, View source, Tab tab) {
        Binding binding = BINDINGS.get(activity);
        if (binding != null && binding.queueLaunch.occupied()) return;
        if (binding != null && binding.transitionRunning) {
            return;
        }
        if (binding != null && binding.auxiliary) {
            source.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            leaveAuxiliary(activity, binding, tab);
            return;
        }
        if (binding != null && binding.selected == tab) return;
        source.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        request(activity, tab);
    }

    private static boolean request(Activity activity, Tab tab) {
        Binding binding = BINDINGS.get(activity);
        if (binding != null && binding.queueLaunch.occupied()) return false;
        if (binding != null && binding.auxiliary) {
            leaveAuxiliary(activity, binding, tab);
            return true;
        }
        if (binding == null || binding.content == null) {
            navigateNow(activity, tab, inferredTab(activity));
            return true;
        }
        TabTransitionPolicy.Direction direction = TabTransitionPolicy.direction(
                binding.selected.index,
                tab.index
        );
        if (direction == TabTransitionPolicy.Direction.NONE
                || binding.transitionRunning) {
            return false;
        }
        binding.transitionRunning = true;
        long generation = ++binding.generation;
        View content = binding.content;
        content.animate().setListener(null);
        content.animate().cancel();
        content.animate()
                .translationX(TabTransitionPolicy.outgoingOffset(
                        direction,
                        transitionWidth(activity, content)
                ))
                .setDuration(EXIT_DURATION_MILLISECONDS)
                .setListener(new AnimatorListenerAdapter() {
                    private boolean cancelled;

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        cancelled = true;
                    }

                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (cancelled || binding.generation != generation) return;
                        content.animate().setListener(null);
                        if (activity instanceof LibrarySearchActivity
                                && (tab == Tab.LIBRARY || tab == Tab.SEARCH)) {
                            // Replace the content while the old presentation is fully offscreen.
                            // Resetting it to zero before showTab() exposes one stale frame.
                            ((LibrarySearchActivity) activity).showTab(tab);
                            animateEnter(activity, binding, direction);
                        } else {
                            // Keep the old content offscreen until the destination window covers it.
                            // onStop() restores the retained Activity for a future REORDER_TO_FRONT.
                            navigateNow(activity, tab, binding.selected);
                        }
                    }
                });
        return true;
    }

    private static void leaveAuxiliary(Activity activity, Binding binding, Tab tab) {
        if (binding.queueSheet != null) {
            binding.queueSheet.dismiss(tab.index);
            return;
        }
        Tab owner = binding.selected;
        if (tab != owner) navigateNow(activity, tab, owner);
        activity.finish();
    }

    @SuppressWarnings("deprecation")
    private static void navigateNow(Activity activity, Tab tab, Tab from) {
        Class<?> target;
        if (tab == Tab.PLAYER) target = MainActivity.class;
        else if (tab == Tab.SETTINGS) target = SettingsActivity.class;
        else target = LibrarySearchActivity.class;
        if (target.isInstance(activity)) return;
        Intent intent = new Intent(activity, target)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (from != null && from != tab) {
            intent.putExtra(EXTRA_TRANSITION_FROM, from.index);
            intent.putExtra(EXTRA_TRANSITION_TO, tab.index);
        }
        if (target == LibrarySearchActivity.class) {
            intent.putExtra(LibrarySearchActivity.EXTRA_TAB, tab.name());
        }
        activity.startActivity(intent);
        activity.overridePendingTransition(0, 0);
    }

    private static void consumePendingEnter(Activity activity, Binding binding) {
        Intent intent = activity.getIntent();
        if (intent == null || !intent.hasExtra(EXTRA_TRANSITION_FROM)
                || !intent.hasExtra(EXTRA_TRANSITION_TO)) {
            return;
        }
        int fromIndex = intent.getIntExtra(EXTRA_TRANSITION_FROM, binding.selected.index);
        int toIndex = intent.getIntExtra(EXTRA_TRANSITION_TO, binding.selected.index);
        intent.removeExtra(EXTRA_TRANSITION_FROM);
        intent.removeExtra(EXTRA_TRANSITION_TO);
        if (toIndex != binding.selected.index) return;
        TabTransitionPolicy.Direction direction =
                TabTransitionPolicy.direction(fromIndex, toIndex);
        if (direction != TabTransitionPolicy.Direction.NONE) {
            animateEnter(activity, binding, direction);
        }
    }

    private static void animateEnter(
            Activity activity,
            Binding binding,
            TabTransitionPolicy.Direction direction
    ) {
        View content = binding.content;
        if (content == null) return;
        binding.transitionRunning = true;
        long generation = ++binding.generation;
        content.animate().setListener(null);
        content.animate().cancel();
        content.setTranslationX(TabTransitionPolicy.incomingOffset(
                direction,
                transitionWidth(activity, content)
        ));
        content.post(() -> {
            if (binding.generation != generation || binding.content != content) return;
            content.animate()
                    .translationX(0f)
                    .setDuration(ENTER_DURATION_MILLISECONDS)
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (binding.generation != generation) return;
                            content.animate().setListener(null);
                            content.setTranslationX(0f);
                            binding.transitionRunning = false;
                        }
                    });
        });
    }

    private static int transitionWidth(Activity activity, View content) {
        int width = content.getWidth();
        return width > 0 ? width : activity.getResources().getDisplayMetrics().widthPixels;
    }

    private static Tab inferredTab(Activity activity) {
        if (activity instanceof MainActivity) return Tab.PLAYER;
        if (activity instanceof SettingsActivity) return Tab.SETTINGS;
        return activity instanceof LibrarySearchActivity ? Tab.LIBRARY : null;
    }

    private static void style(ImageButton button, boolean selected) {
        button.setSelected(selected);
    }

    private BottomNavigation() { }
}
