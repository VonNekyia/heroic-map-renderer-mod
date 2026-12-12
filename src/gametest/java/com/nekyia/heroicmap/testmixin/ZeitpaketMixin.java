package com.nekyia.heroicmap.testmixin;

import com.nekyia.heroicmap.OrtAendern;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Nur im Gametest: lässt das Zeitpaket des Servers fallen, solange {@link OrtAendern#ohneZeitpaket} es will. Der Client zählt
 * die Spielzeit dann selbst ab 0. Siehe docs/download.md, „Ausweis“.
 */
@Mixin(ClientPacketListener.class)
abstract class ZeitpaketMixin {

    @Inject(method = "handleSetTime", at = @At("HEAD"), cancellable = true)
    private void heroicmapTests$fallenLassen(ClientboundSetTimePacket paket, CallbackInfo info) {
        if (OrtAendern.ohneZeitpaket) {
            info.cancel();
        }
    }
}
