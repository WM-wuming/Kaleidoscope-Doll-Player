package kaleidoscopeDollPlayer.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Minecraft 26.4 GPU texture-backed replacement for the removed DynamicTexture. */
final class DynamicTexture implements TextureHandle, AutoCloseable {
    private final NativeImage image;
    private final TextureResources resources;

    DynamicTexture(Supplier<String> name, NativeImage image) {
        this.image = image;
        this.resources = TextureResources.from2dImage(name, image);
    }

    @Override
    public GpuTextureView textureView() {
        return this.resources.textureView();
    }

    @Override
    public GpuSampler sampler() {
        return this.resources.sampler();
    }

    @Override
    public void close() {
        this.resources.close();
        this.image.close();
    }

    /** Owns the dynamic skin handles and keeps them alive across texture reloads. */
    static final class Registry {
        private final Map<Identifier, DynamicTexture> owned = new HashMap<>();

        void register(Identifier id, DynamicTexture texture) {
            Minecraft.getInstance().getTextureManager().registerProvider(id,
                    new ExternalTextureProvider(texture, texture.resources::dumpContents));
            DynamicTexture previous = this.owned.put(id, texture);
            if (previous != null) {
                previous.close();
            }
        }

        void release(Identifier id) {
            // ExternalTextureProvider does not close handles owned by the mod.
            Minecraft.getInstance().getTextureManager().release(id);
            DynamicTexture texture = this.owned.remove(id);
            if (texture != null) {
                texture.close();
            }
        }
    }
}
