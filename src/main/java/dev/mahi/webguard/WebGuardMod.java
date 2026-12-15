package dev.mahi.webguard;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

public final class WebGuardMod implements ClientModInitializer {

    public static final Logger LOG = LoggerFactory.getLogger("webguard");

    @Override
    public void onInitializeClient() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("webguard.json");
        WebGuard guard = new WebGuard(path);
        ClientTickEvents.END_CLIENT_TICK.register(guard::tick);
        LOG.info("webguard loaded, config: {}", path);
    }
}
