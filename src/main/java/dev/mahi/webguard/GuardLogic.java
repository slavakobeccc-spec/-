package dev.mahi.webguard;

import java.util.Locale;

public final class GuardLogic {

    public enum Phase { IDLE, SETTLE, EATING, WAIT_FIRE, WAIT_REGEN, HALTED }

    public record Snapshot(float hp, float maxHp, int food, boolean onFire,
                           boolean usingItem, int selectedSlot, int foodSlot) {
    }

    public record Step(boolean pause, int selectSlot, boolean startUse,
                       boolean holdUse, boolean resume, String message) {
        static final Step NONE = new Step(false, -1, false, false, false, null);
    }

    private static final int BITE_CONFIRM_TICKS = 3;
    private static final int HALT_RETRY_TICKS = 100;
    private static final int FAR = 1_000_000;

    private Phase phase = Phase.IDLE;
    private int phaseTicks;
    private int cooldown;
    private int returnSlot = -1;
    private int bites;
    private int sinceBiteStart = FAR;
    private int sinceBiteEnd = FAR;
    private boolean prevUsing;
    private float lastHp = Float.NaN;

    public Phase phase() {
        return phase;
    }

    /** Returns true when an episode was in flight, so the caller knows baritone is still paused. */
    public boolean reset() {
        boolean wasActive = phase != Phase.IDLE;
        phase = Phase.IDLE;
        phaseTicks = 0;
        cooldown = 0;
        returnSlot = -1;
        bites = 0;
        sinceBiteStart = FAR;
        sinceBiteEnd = FAR;
        prevUsing = false;
        lastHp = Float.NaN;
        return wasActive;
    }

    public Step tick(Snapshot s, WebGuardConfig c) {
        if (!Float.isFinite(s.hp()) || !Float.isFinite(s.maxHp()) || s.maxHp() <= 0f) {
            return Step.NONE;
        }
        float prevHp = lastHp;
        lastHp = s.hp();

        if (cooldown > 0) cooldown--;
        phaseTicks++;
        sinceBiteStart++;
        sinceBiteEnd++;
        if (prevUsing && !s.usingItem()) sinceBiteEnd = 0;
        prevUsing = s.usingItem();

        if (!c.enabled) {
            if (phase == Phase.IDLE) return Step.NONE;
            return finish("guard disabled, resuming", c);
        }

        return switch (phase) {
            case IDLE -> onIdle(s, c, prevHp);
            case SETTLE -> onSettle(s, c);
            case EATING -> onEating(s, c);
            case WAIT_FIRE -> onWaitFire(s, c);
            case WAIT_REGEN -> onWaitRegen(s, c);
            case HALTED -> onHalted(s, c);
        };
    }

    private Step onIdle(Snapshot s, WebGuardConfig c, float prevHp) {
        if (cooldown > 0) return Step.NONE;
        String reason = trigger(s, c, prevHp);
        if (reason == null) return Step.NONE;
        returnSlot = s.selectedSlot();
        bites = 0;
        sinceBiteStart = FAR;
        sinceBiteEnd = FAR;
        enter(Phase.SETTLE);
        return new Step(true, -1, false, false, false, "guard: " + reason + ", paused");
    }

    private Step onSettle(Snapshot s, WebGuardConfig c) {
        if (phaseTicks < c.settleTicks) return Step.NONE;
        return proceed(s, c);
    }

    private Step onEating(Snapshot s, WebGuardConfig c) {
        if (!needsFood(s, c)) return proceed(s, c);
        if (s.usingItem()) {
            if (sinceBiteStart > c.biteTimeoutTicks) return halt("bite timed out", s);
            return hold();
        }
        if (sinceBiteStart < BITE_CONFIRM_TICKS) return hold();
        if (sinceBiteEnd < c.postBiteWaitTicks) return Step.NONE;
        if (bites >= c.maxBitesPerEpisode) return halt("bite limit reached", s);
        if (s.foodSlot() < 0) return halt("no food in hotbar", s);
        bites++;
        sinceBiteStart = 0;
        return new Step(false, s.foodSlot(), true, true, false, null);
    }

    private Step onWaitFire(Snapshot s, WebGuardConfig c) {
        if (!s.onFire()) return proceed(s, c);
        if (needsFood(s, c)) return proceed(s, c);
        if (phaseTicks > c.fireTimeoutTicks) return halt("still burning", s);
        return Step.NONE;
    }

    private Step onWaitRegen(Snapshot s, WebGuardConfig c) {
        if (needsFood(s, c) || s.onFire()) return proceed(s, c);
        if (!hpLow(s, c)) return finish("recovered, hp " + fmt(s.hp()) + " food " + s.food(), c);
        if (phaseTicks > c.regenWaitTicks) {
            return finish("regen timeout, resuming at hp " + fmt(s.hp()), c);
        }
        return Step.NONE;
    }

    private Step onHalted(Snapshot s, WebGuardConfig c) {
        if (needsFood(s, c) && s.foodSlot() >= 0 && phaseTicks >= HALT_RETRY_TICKS) {
            bites = 0;
            sinceBiteStart = FAR;
            sinceBiteEnd = FAR;
            enter(Phase.EATING);
            return Step.NONE;
        }
        if (!needsFood(s, c) && !s.onFire() && !hpLow(s, c)) {
            return finish("conditions cleared after halt", c);
        }
        return Step.NONE;
    }

    private Step proceed(Snapshot s, WebGuardConfig c) {
        if (needsFood(s, c)) {
            if (phase != Phase.EATING) enter(Phase.EATING);
            return onEating(s, c);
        }
        if (s.onFire()) {
            enter(Phase.WAIT_FIRE);
            return Step.NONE;
        }
        if (hpLow(s, c)) {
            enter(Phase.WAIT_REGEN);
            return Step.NONE;
        }
        return finish("recovered, hp " + fmt(s.hp()) + " food " + s.food(), c);
    }

    private Step finish(String message, WebGuardConfig c) {
        int slot = returnSlot;
        phase = Phase.IDLE;
        phaseTicks = 0;
        cooldown = c.cooldownTicks;
        returnSlot = -1;
        return new Step(false, slot, false, false, true, "guard: " + message);
    }

    private Step halt(String why, Snapshot s) {
        enter(Phase.HALTED);
        return new Step(false, returnSlot, false, false, false,
                "guard halted: " + why + " (hp " + fmt(s.hp()) + ", food " + s.food()
                        + "), baritone stays paused");
    }

    private void enter(Phase next) {
        phase = next;
        phaseTicks = 0;
    }

    private static Step hold() {
        return new Step(false, -1, false, true, false, null);
    }

    private static boolean needsFood(Snapshot s, WebGuardConfig c) {
        return s.food() < c.resumeFood;
    }

    private static boolean hpLow(Snapshot s, WebGuardConfig c) {
        return s.hp() < Math.min(c.resumeHp, s.maxHp());
    }

    private static String trigger(Snapshot s, WebGuardConfig c, float prevHp) {
        if (c.triggerOnFire && s.onFire()) return "burning";
        if (s.hp() <= c.hpThreshold) return "hp " + fmt(s.hp());
        if (!Float.isNaN(prevHp) && prevHp - s.hp() >= c.damageTriggerDelta) {
            return "damage " + fmt(prevHp - s.hp());
        }
        if (s.food() <= c.foodThreshold) return "food " + s.food();
        return null;
    }

    private static String fmt(float v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
