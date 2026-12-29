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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

public class ShieldBreakerClient implements ClientModInitializer {

    private boolean enabled = true;
    private int swordSlot = -1;  // slot to go back to; -1 means no swap is running
    private LivingEntity pending; // who to hit with the axe on the next tick
    private int ticks;            // client ticks since the swap started

    @Override
    public void onInitializeClient() {
        KeyMapping toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.shieldbreaker.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, KeyMapping.Category.MISC));

        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!level.isClientSide() || !enabled || !(player instanceof LocalPlayer local)) {
                return InteractionResult.PASS;
            }
            if (swordSlot >= 0) {
                // a swap is already running: ignore extra clicks until the axe has hit
                return pending != null ? InteractionResult.FAIL : InteractionResult.PASS;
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
                    pending = target;
                    ticks = 0;
                    return InteractionResult.FAIL; // hold the hit; it lands next tick with the axe
                }
            }
            return InteractionResult.PASS; // no axe: normal attack
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (swordSlot >= 0) {
                runSwap(client);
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

    /** Tick 0: axe in hand. Tick 1: hit. Tick 2: back to the sword. */
    private void runSwap(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || client.gameMode == null) {
            pending = null;
            swordSlot = -1;
            return;
        }
        ticks++;
        if (ticks == 2 && pending != null) {
            LivingEntity target = pending;
            pending = null; // clear first so our own hit is not cancelled by the callback
            if (target.isAlive()) {
                client.gameMode.attack(player, target);
                player.swing(InteractionHand.MAIN_HAND);
            }
        } else if (ticks >= 3) {
            select(player, swordSlot);
            swordSlot = -1;
        }
    }

    /** Changes the hotbar slot and tells the server straight away, so packet order is correct. */
    private static void select(LocalPlayer player, int slot) {
        player.getInventory().setSelectedSlot(slot);
        player.connection.send(new ServerboundSetCarriedItemPacket(slot));
    }
}
