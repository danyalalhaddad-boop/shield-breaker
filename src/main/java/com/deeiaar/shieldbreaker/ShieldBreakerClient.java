package com.deeiaar.shieldbreaker;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

public class ShieldBreakerClient implements ClientModInitializer {

    private boolean enabled = true;
    private int swordSlot = -1; // slot to go back to after the axe hit

    @Override
    public void onInitializeClient() {
        KeyMapping toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.shieldbreaker.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, KeyMapping.Category.MISC));

        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!level.isClientSide() || !enabled || !(player instanceof LocalPlayer local)) {
                return InteractionResult.PASS;
            }
            if (!(entity instanceof LivingEntity target) || !target.isBlocking()) {
                return InteractionResult.PASS;
            }
            if (!local.getMainHandItem().is(ItemTags.SWORDS)) {
                return InteractionResult.PASS;
            }
            for (int slot = 0; slot < 9; slot++) {
                if (local.getInventory().getItem(slot).is(ItemTags.AXES)) {
                    swordSlot = local.getInventory().getSelectedSlot();
                    select(local, slot);
                    break;
                }
            }
            return InteractionResult.PASS; // let the normal attack happen, now with the axe
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (swordSlot >= 0) {
                if (client.player != null) {
                    select(client.player, swordSlot);
                }
                swordSlot = -1;
            }
            while (toggle.consumeClick()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.displayClientMessage(
                            Component.literal("Shield Breaker: " + (enabled ? "ON" : "OFF")), true);
                }
            }
        });
    }

    /** Changes the hotbar slot and tells the server straight away, so packet order is correct. */
    private static void select(LocalPlayer player, int slot) {
        player.getInventory().setSelectedSlot(slot);
        player.connection.send(new ServerboundSetCarriedItemPacket(slot));
    }
}
