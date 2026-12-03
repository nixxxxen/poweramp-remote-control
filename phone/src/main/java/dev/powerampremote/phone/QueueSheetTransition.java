package dev.powerampremote.phone;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;

import java.util.function.IntConsumer;

/** Only Queue content translates. Chrome and the blurred backdrop are never animation targets. */
final class QueueSheetTransition {
    private final View sheet;
    private final IntConsumer dismissed;
    private final QueueSheetPolicy policy = new QueueSheetPolicy();
    private ViewTreeObserver.OnPreDrawListener pendingEnter;
    private long policyToken;

    QueueSheetTransition(View sheet, IntConsumer dismissed) {
        this.sheet = sheet;
        this.dismissed = dismissed;
    }

    void show(boolean restored) {
        long token = policy.enter(restored);
        if (token < 0) return;
        policyToken = token;
        if (restored || !ArtworkTransitionFrameLayout.animationsEnabled()) {
            sheet.setTranslationY(0);
            policy.complete(token);
            return;
        }
        sheet.setVisibility(View.INVISIBLE);
        pendingEnter = () -> {
            removePendingEnter();
            if (!policy.accepts(token)) return true;
            sheet.setTranslationY(distance());
            sheet.setVisibility(View.VISIBLE);
            animate(0, token, 320);
            return true;
        };
        sheet.getViewTreeObserver().addOnPreDrawListener(pendingEnter);
    }

    void dismiss(int destination) {
        long token = policy.dismiss(destination);
        if (token < 0) return;
        policyToken = token;
        removePendingEnter();
        if (sheet.getVisibility() != View.VISIBLE) {
            // Back before the first layout never flashes an unpositioned sheet.
            complete(token);
            return;
        }
        animate(distance(), token, 280);
    }

    private void animate(float target, long token, long duration) {
        cancelAnimator(); // Keep the actual visual offset when Back reverses an unfinished entry.
        if (!ArtworkTransitionFrameLayout.animationsEnabled() || sheet.getHeight() == 0) {
            sheet.setTranslationY(target);
            complete(token);
            return;
        }
        float fraction = Math.min(1, Math.abs(target - sheet.getTranslationY()) / Math.max(1, distance()));
        sheet.animate().translationY(target).setDuration(Math.max(1, Math.round(duration * fraction)))
                .setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) { complete(token); }
                });
    }

    private void complete(long token) {
        if (!policy.complete(token)) return;
        sheet.animate().setListener(null);
        if (policy.phase() == QueueSheetPolicy.Phase.FINISHED) dismissed.accept(policy.destination());
        else sheet.setTranslationY(0);
    }

    void onHostStop() {
        removePendingEnter();
        cancelAnimator();
        if (policy.phase() == QueueSheetPolicy.Phase.DISMISSING) {
            sheet.setTranslationY(distance());
            complete(policyToken);
        } else if (policy.phase() == QueueSheetPolicy.Phase.ENTERING) {
            sheet.setVisibility(View.VISIBLE);
            sheet.setTranslationY(0);
            complete(policyToken);
        }
        // FINISHED stays offscreen until its window is gone, not one stale frame at y=0.
    }

    void dispose() { removePendingEnter(); cancelAnimator(); }

    private float distance() {
        View parent = sheet.getParent() instanceof View ? (View) sheet.getParent() : sheet;
        return Math.max(sheet.getHeight(), parent.getHeight());
    }

    private void cancelAnimator() {
        sheet.animate().setListener(null);
        sheet.animate().cancel();
    }

    private void removePendingEnter() {
        if (pendingEnter != null && sheet.getViewTreeObserver().isAlive()) {
            sheet.getViewTreeObserver().removeOnPreDrawListener(pendingEnter);
        }
        pendingEnter = null;
    }
}
