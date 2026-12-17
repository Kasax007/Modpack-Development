package net.kasax.dctest.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.core.UUIDUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import java.util.UUID;

/**
 * The dev client logs in as a random "PlayerNNN" on every start, so the default skin (picked from the UUID) changed
 * from run to run. Footage that is cut together needs the same player in every shot: the film scene always logs in
 * as -Ddc.user (default "Dreamer", offline UUID 2fbdaa06-…: default skin Alex, wide arms). Other scenes keep the
 * random dev user unless -Ddc.user is given.
 */
@Mixin(Minecraft.class)
public class UserMixin {
    @Unique
    private static final String DCTEST_NAME = System.getProperty("dc.user", "film".equals(System.getProperty("dc.scene")) ? "Dreamer" : "");
    @Unique
    private static final UUID DCTEST_ID = DCTEST_NAME.isEmpty() ? null : UUIDUtil.createOfflinePlayerUUID(DCTEST_NAME);
    @Unique
    private static final User DCTEST_USER = DCTEST_NAME.isEmpty() ? null : new User(DCTEST_NAME, DCTEST_ID, "", Optional.empty(), Optional.empty());

    @Inject(method = "getUser", at = @At("HEAD"), cancellable = true)
    private void dctest$user(CallbackInfoReturnable<User> cir) {
        if (DCTEST_USER != null) cir.setReturnValue(DCTEST_USER);
    }

    @Inject(method = "getGameProfile", at = @At("HEAD"), cancellable = true)
    private void dctest$profile(CallbackInfoReturnable<GameProfile> cir) {
        if (DCTEST_USER != null) cir.setReturnValue(new GameProfile(DCTEST_ID, DCTEST_NAME));
    }
}
