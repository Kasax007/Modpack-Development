package net.kasax.dctest;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The film player's skin from local PNG files: -Ddc.skin (64x64, wide arms; -Ddc.slim=true for slim arms) and
 * optionally -Ddc.cape (64x32). The offline client has no skin textures for its profile, so without this the
 * player wears a default skin. Built once on the render thread (SkinMixin), the textures live in the texture manager.
 */
public final class FilmSkin {
    private FilmSkin() {}

    private static PlayerSkin skin;
    private static boolean tried;

    /** The skin, or null without -Ddc.skin (call on the render thread). */
    public static PlayerSkin get() {
        if (tried) return skin;
        tried = true;
        String body = System.getProperty("dc.skin");
        if (body == null || body.isEmpty()) return null;
        try {
            ClientAsset.Texture b = texture("skin", body);
            String capePath = System.getProperty("dc.cape");
            ClientAsset.Texture c = capePath == null || capePath.isEmpty() ? null : texture("cape", capePath);
            PlayerModelType model = Boolean.getBoolean("dc.slim") ? PlayerModelType.SLIM : PlayerModelType.WIDE;
            skin = new PlayerSkin(b, c, null, model, true);
            PackTest.LOG.info("[dctest] film skin {} (cape {}, {})", body, capePath, model);
        } catch (IOException | RuntimeException e) {
            PackTest.LOG.warn("[dctest] film skin {} not loaded: {}", body, e.toString());
        }
        return skin;
    }

    private static ClientAsset.Texture texture(String name, String path) throws IOException {
        Identifier id = Identifier.fromNamespaceAndPath("dctest", "film/" + name);
        NativeImage img = NativeImage.read(Files.readAllBytes(Path.of(path)));
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "dctest film " + name, img));
        return new ClientAsset.ResourceTexture(id, id);
    }
}
