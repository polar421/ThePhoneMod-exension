package dev.thephonemod.compat;

import com.mojang.blaze3d.platform.NativeImage;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.games.hd.Mc;
import dev.thephonemod.games.hd.Scene3D;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class GamePictures implements Mc.Source {
    private static List<PackResources> packs;
    private static long looked;

    private GamePictures() {
    }

    public static void check() {
        long now = System.currentTimeMillis();
        if (packs == null || now - looked > 1000L) {
            looked = now;
            List<PackResources> in = Minecraft.getInstance().getResourceManager().listPacks().toList();
            if (!same(in, packs)) {
                packs = in;
                Mc.source(new GamePictures());
            }
        }
    }

    private static boolean same(List<PackResources> a, List<PackResources> b) {
        if (b == null || a.size() != b.size()) {
            return false;
        }

        for (int i = 0; i < a.size(); i++) {
            if (a.get(i) != b.get(i)) {
                return false;
            }
        }

        return true;
    }

    @Override
    public Scene3D.Tex read(String path) {
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        Optional<Resource> r = rm.getResource(Identifier.fromNamespaceAndPath("minecraft", "textures/" + path + ".png"));
        if (r.isEmpty()) {
            return null;
        }

        try (InputStream in = r.get().open(); NativeImage img = NativeImage.read(in)) {
            return new Scene3D.Tex(Compat.argbPixels(img), img.getWidth(), img.getHeight());
        } catch (Exception e) {
            ThePhoneMod.LOG.debug("No picture {}", path, e);
            return null;
        }
    }
}
