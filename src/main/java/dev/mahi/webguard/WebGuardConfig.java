package dev.mahi.webguard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class WebGuardConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean enabled = true;
    public boolean chatMessages = true;

    // hp is in half-hearts: 20 = 10 hearts. All thresholds below are uncalibrated defaults.
    public float hpThreshold = 12.0f;
    public float damageTriggerDelta = 1.0f;
    public int foodThreshold = 14;
    public boolean triggerOnFire = true;

    public float resumeHp = 16.0f;
    public int resumeFood = 18;

    // -1 = auto (any hotbar slot holding food, biggest stack wins), 0..8 = fixed slot
    public int foodSlot = -1;

    public int settleTicks = 3;
    public int biteTimeoutTicks = 60;
    public int postBiteWaitTicks = 6;
    public int maxBitesPerEpisode = 40;
    public int fireTimeoutTicks = 100;
    public int regenWaitTicks = 400;
    public int cooldownTicks = 60;

    public String pauseCommand = "pause";
    public String resumeCommand = "resume";

    public List<String> foodBlacklist = new ArrayList<>(List.of(
            "minecraft:rotten_flesh",
            "minecraft:spider_eye",
            "minecraft:poisonous_potato",
            "minecraft:pufferfish",
            "minecraft:chicken",
            "minecraft:chorus_fruit",
            "minecraft:suspicious_stew"));

    public transient Set<String> blacklist = new HashSet<>();

    public WebGuardConfig validate() {
        foodSlot = Math.max(-1, Math.min(8, foodSlot));
        hpThreshold = Math.max(1.0f, hpThreshold);
        damageTriggerDelta = Math.max(0.5f, damageTriggerDelta);
        foodThreshold = Math.max(0, Math.min(19, foodThreshold));
        resumeFood = Math.max(foodThreshold + 1, Math.min(20, resumeFood));
        resumeHp = Math.max(hpThreshold + 1.0f, resumeHp);
        settleTicks = Math.max(0, settleTicks);
        biteTimeoutTicks = Math.max(40, biteTimeoutTicks);
        postBiteWaitTicks = Math.max(0, postBiteWaitTicks);
        maxBitesPerEpisode = Math.max(1, maxBitesPerEpisode);
        fireTimeoutTicks = Math.max(20, fireTimeoutTicks);
        regenWaitTicks = Math.max(20, regenWaitTicks);
        cooldownTicks = Math.max(0, cooldownTicks);
        if (pauseCommand == null || pauseCommand.isBlank()) pauseCommand = "pause";
        if (resumeCommand == null || resumeCommand.isBlank()) resumeCommand = "resume";
        if (foodBlacklist == null) foodBlacklist = new ArrayList<>();
        blacklist = new HashSet<>(foodBlacklist);
        return this;
    }

    public static WebGuardConfig loadOrCreate(Path path) throws IOException {
        if (!Files.exists(path)) {
            WebGuardConfig fresh = new WebGuardConfig().validate();
            try (Writer w = Files.newBufferedWriter(path)) {
                GSON.toJson(fresh, w);
            }
            return fresh;
        }
        WebGuardConfig cfg;
        try (Reader r = Files.newBufferedReader(path)) {
            cfg = GSON.fromJson(r, WebGuardConfig.class);
        }
        if (cfg == null) cfg = new WebGuardConfig();
        return cfg.validate();
    }
}
