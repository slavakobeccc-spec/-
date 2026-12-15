package dev.mahi.webguard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class WebGuard {

    private static final int RELOAD_INTERVAL_TICKS = 100;

    private final GuardLogic logic = new GuardLogic();
    private final Path configPath;

    private WebGuardConfig cfg;
    private long cfgMtime = Long.MIN_VALUE;
    private int reloadTimer;

    private BaritoneLink link;
    private boolean linkChecked;
    private boolean holding;

    WebGuard(Path configPath) {
        this.configPath = configPath;
    }

    void tick(Minecraft mc) {
        reloadIfDue();

        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || !p.isAlive()) {
            if (logic.reset()) {
                WebGuardMod.LOG.warn("player gone mid-episode, baritone left paused (run #resume)");
            }
            if (holding) applyHold(mc, false);
            return;
        }
        if (mc.screen != null) return;

        if (!linkChecked) {
            linkChecked = true;
            link = BaritoneLink.tryCreate();
            WebGuardMod.LOG.info(link != null
                    ? "baritone link: ok"
                    : "baritone link: not found, guard eats without pausing");
        }

        McBridge bridge = new McBridge(mc);
        GuardLogic.Snapshot snap = bridge.snapshot(cfg);
        if (snap == null) return;

        GuardLogic.Step step = logic.tick(snap, cfg);

        if (step.pause() && link != null && !link.execute(cfg.pauseCommand)) {
            WebGuardMod.LOG.warn("pause command '{}' was not accepted", cfg.pauseCommand);
        }
        if (step.selectSlot() >= 0) bridge.selectSlot(step.selectSlot());
        if (step.startUse()) bridge.startUse();

        if (step.holdUse()) {
            applyHold(mc, true);
        } else if (holding) {
            applyHold(mc, false);
        }

        if (step.resume() && link != null && !link.execute(cfg.resumeCommand)) {
            WebGuardMod.LOG.warn("resume command '{}' was not accepted", cfg.resumeCommand);
        }
        if (step.message() != null) {
            WebGuardMod.LOG.info(step.message());
            if (cfg.chatMessages) bridge.message(step.message());
        }
    }

    private void applyHold(Minecraft mc, boolean down) {
        mc.options.keyUse.setDown(down);
        if (link != null) link.forceRightClick(down);
        holding = down;
    }

    private void reloadIfDue() {
        if (--reloadTimer > 0) return;
        reloadTimer = RELOAD_INTERVAL_TICKS;
        try {
            long mtime = Files.exists(configPath) ? Files.getLastModifiedTime(configPath).toMillis() : -1L;
            if (cfg != null && mtime == cfgMtime) return;
            cfgMtime = mtime;
            cfg = WebGuardConfig.loadOrCreate(configPath);
            if (mtime != -1L || Files.exists(configPath)) {
                cfgMtime = Files.getLastModifiedTime(configPath).toMillis();
            }
        } catch (IOException | RuntimeException e) {
            WebGuardMod.LOG.warn("config load failed, keeping previous values: {}", e.toString());
            if (cfg == null) cfg = new WebGuardConfig().validate();
        }
    }
}
