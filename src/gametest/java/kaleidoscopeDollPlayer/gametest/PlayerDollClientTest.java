package kaleidoscopeDollPlayer.gametest;

import com.geckolib.renderer.internal.GeckolibItemSpecialRenderer;
import com.kaleidoscopedoll.client.gui.ComputerMenuScreen;
import com.kaleidoscopedoll.render.DollEntityItemModel;
import com.kaleidoscopedoll.render.DollEntityRender;
import kaleidoscopeDollPlayer.renderer.SkinTextureCache;
import kaleidoscopeDollPlayer.util.SkinSnapshot;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;

import java.io.IOException;
import java.io.UncheckedIOException;

public class PlayerDollClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.runOnClient(client -> {
            ComputerMenuScreen.class.getDeclaredMethods();
            DollEntityItemModel.class.getDeclaredMethods();
            DollEntityRender.class.getDeclaredMethods();
            GeckolibItemSpecialRenderer.class.getDeclaredMethods();
            LivingEntityRenderer.class.getDeclaredMethods();
        });
        try {
            var profile = SkinSnapshot.create(null, PlayerDollTests.dollSkinPng(), true);
            var fallback = SkinTextureCache.get(null);
            context.waitFor(client -> !SkinTextureCache.get(profile).equals(fallback));
            var handle = context.computeOnClient(client -> client.getTextureManager().getTexture(SkinTextureCache.get(profile)));
            context.runOnClient(client -> {
                SkinTextureCache.clear(client);
                if (!SkinTextureCache.get(profile).equals(fallback)) {
                    throw new AssertionError("Previous session's skin was retained");
                }
                if (!SkinTextureCache.isSlim(profile)) throw new AssertionError("Lost slim arms");
            });
            context.waitFor(client -> !SkinTextureCache.get(profile).equals(fallback));
            context.runOnClient(client -> {
                if (client.getTextureManager().getTexture(SkinTextureCache.get(profile)) == handle) {
                    throw new AssertionError("Reloaded skin still uses the previous texture handle");
                }
                SkinTextureCache.clear(client);
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
