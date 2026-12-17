package net.kasax.dctest.mixin;

import net.kasax.dctest.FilmSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The local player wears the film skin from -Ddc.skin (see FilmSkin); everyone else keeps their skin. */
@Mixin(AbstractClientPlayer.class)
public class SkinMixin {
    @Inject(method = "getSkin", at = @At("HEAD"), cancellable = true)
    private void dctest$skin(CallbackInfoReturnable<PlayerSkin> cir) {
        if ((Object) this != Minecraft.getInstance().player) return;
        PlayerSkin skin = FilmSkin.get();
        if (skin != null) cir.setReturnValue(skin);
    }
}
