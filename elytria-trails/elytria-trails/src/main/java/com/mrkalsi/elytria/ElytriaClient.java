package com.mrkalsi.elytria;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public class ElytriaClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(TrailManager::tick);
        RibbonRenderer.INSTANCE.init();
    }
}
