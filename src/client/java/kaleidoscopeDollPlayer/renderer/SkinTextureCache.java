package kaleidoscopeDollPlayer.renderer;

import com.geckolib.constant.dataticket.DataTicket;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import kaleidoscopeDollPlayer.KaleidoscopeDollPlayer;
import kaleidoscopeDollPlayer.util.DollSkinProfiles;
import kaleidoscopeDollPlayer.util.PlayerProfileFetcher;
import kaleidoscopeDollPlayer.util.SkinImages;
import kaleidoscopeDollPlayer.util.SkinSnapshot;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 直接从物品/方块数据组件里的 {@code textures} 属性解析并托管玩偶皮肤纹理。
 *
 * <p>刻意不经过原版皮肤加载路径：皮肤补丁类模组会接管那条路径，并且对
 * 同一个 {@link GameProfile} 可能返回空纹理，导致玩偶退化成默认皮肤。
 * 玩偶的皮肤数据本来就完整地存在档案属性里，直接用它即可。
 *
 * <p>同一会话中的玩偶共享纹理，长时间不用的纹理会被回收。
 */
public final class SkinTextureCache {

    /** 渲染状态中传递玩偶档案的 DataTicket（GeckoLib 5 两阶段渲染）。 */
    public static final DataTicket<GameProfile> PROFILE_TICKET = DataTicket.create("doll_profile", GameProfile.class);

    private static final Identifier DEFAULT_TEXTURE =
            Identifier.fromNamespaceAndPath(KaleidoscopeDollPlayer.MOD_ID, "textures/doll_default_steve.png");

    private static final int RETRY_DELAY_SECONDS = 30;
    private static final ThreadPoolExecutor SKIN_IO = new ThreadPoolExecutor(
            4, 4, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(128),
            Thread.ofPlatform().daemon().name("kaleidoscope-doll-player-skin-", 0).factory());

    private static final int TEXTURE_BUDGET = 1024;
    private static final long IDLE_NANOS = TimeUnit.MINUTES.toNanos(5);
    private static final long VISIBLE_GRACE_NANOS = TimeUnit.SECONDS.toNanos(5);
    private static volatile SkinTextureCache active = new SkinTextureCache();

    private static final class Texture {
        final Identifier id;
        long lastUsed = System.nanoTime();

        Texture(Identifier id) {
            this.id = id;
        }
    }

    private final Map<String, Texture> textures = new LinkedHashMap<>(128, 0.75f, true);
    private int ticks;

    /** 正在下载中的 URL，避免每帧重复发起请求。 */
    private final Set<String> pendingTextures = ConcurrentHashMap.newKeySet();
    private final Cache<String, Boolean> failedDownloads = retryCache();

    /** 客户端兜底解析结果（服务端没抓到 textures 时按名字直接查 Mojang 公共 API）。 */
    private final Cache<String, SkinSnapshot.Skin> clientProfiles = CacheBuilder.newBuilder()
            .maximumSize(2048).expireAfterWrite(10, TimeUnit.MINUTES).build();
    private final Set<String> pendingNames = ConcurrentHashMap.newKeySet();
    private final Cache<String, Boolean> failedLookups = retryCache();

    private SkinTextureCache() {
    }

    public static void registerEvents() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++active.ticks % 20 == 0) {
                active.prune(client, System.nanoTime(), false);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear(client));
        ClientLifecycleEvents.CLIENT_STOPPING.register(SkinTextureCache::clear);
    }

    public static void clear(Minecraft client) {
        SkinTextureCache previous = active;
        active = new SkinTextureCache();
        previous.prune(client, System.nanoTime(), true);
    }

    // Soft limit: don't evict currently visible skins even in a very large display.
    private synchronized void prune(Minecraft minecraft, long now, boolean all) {
        var iterator = textures.values().iterator();
        while (iterator.hasNext()) {
            Texture texture = iterator.next();
            long timeout = textures.size() > TEXTURE_BUDGET ? VISIBLE_GRACE_NANOS : IDLE_NANOS;
            if (!all && now - texture.lastUsed < timeout) {
                break;
            }
            iterator.remove();
            minecraft.getTextureManager().release(texture.id);
        }
    }

    private static Cache<String, Boolean> retryCache() {
        return CacheBuilder.newBuilder().maximumSize(2048)
                .expireAfterWrite(RETRY_DELAY_SECONDS, TimeUnit.SECONDS).build();
    }

    /**
     * 取该档案对应的皮肤纹理。
     *
     * <p>数据缺失或尚未下载完成时返回默认皮肤；下载完成后会自动切换到真实皮肤。
     */
    public static Identifier get(GameProfile profile) {
        SkinTextureCache cache = active;
        SkinSnapshot.Skin data = cache.skinData(profile);
        if (data == null) {
            return DEFAULT_TEXTURE;
        }
        return cache.texture(data);
    }

    private synchronized Identifier texture(SkinSnapshot.Skin data) {
        String key = data.textureKey();
        Texture cached = textures.get(key);
        if (cached != null) {
            cached.lastUsed = System.nanoTime();
            return cached.id;
        }

        requestTexture(key, data);
        return DEFAULT_TEXTURE;
    }

    /** 判断该档案是否使用瘦模型（slim）。 */
    public static boolean isSlim(GameProfile profile) {
        SkinSnapshot.Skin data = active.skinData(profile);
        return data != null && data.slim();
    }

    private SkinSnapshot.Skin skinData(GameProfile profile) {
        if (profile == null) {
            return null;
        }
        SkinSnapshot.Skin data = SkinSnapshot.skin(profile);
        if (data != null) {
            return data;
        }
        String name = profile.name();
        return DollSkinProfiles.isPlayerName(name) ? clientResolved(name) : null;
    }

    private SkinSnapshot.Skin clientResolved(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        SkinSnapshot.Skin cached = clientProfiles.getIfPresent(key);
        if (cached != null) {
            return cached;
        }
        if (failedLookups.getIfPresent(key) == null && pendingNames.add(key)) {
            enqueue(key, pendingNames, failedLookups, () -> {
                try {
                    if (this != active) return;
                    SkinSnapshot.Skin data = SkinSnapshot.skin(PlayerProfileFetcher.fetchByName(name));
                    if (data == null) {
                        failedLookups.put(key, true);
                    } else {
                        clientProfiles.put(key, data);
                    }
                } catch (Exception e) {
                    failedLookups.put(key, true);
                } finally {
                    pendingNames.remove(key);
                }
            });
        }
        return null;
    }

    private void requestTexture(String key, SkinSnapshot.Skin skin) {
        if (failedDownloads.getIfPresent(key) != null || !pendingTextures.add(key)) {
            return;
        }
        if (skin instanceof SkinSnapshot.Embedded embedded) {
            enqueue(key, pendingTextures, failedDownloads, () -> loadTexture(key, embedded.png()));
        } else if (skin instanceof SkinSnapshot.Remote remote) {
            SkinImages.download(remote.url()).whenComplete((png, error) -> {
                if (error == null) {
                    loadTexture(key, png);
                } else {
                    failTexture(key);
                }
            });
        }
    }

    private void loadTexture(String key, byte[] png) {
        if (this != active) return;
        try {
            NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
            Minecraft minecraft = Minecraft.getInstance();
            try {
                minecraft.execute(() -> registerTexture(minecraft, key, skinIdentifier(key), image));
            } catch (RuntimeException e) {
                image.close();
                throw e;
            }
        } catch (Exception e) {
            failTexture(key);
        }
    }

    private void failTexture(String key) {
        failedDownloads.put(key, true);
        pendingTextures.remove(key);
    }

    private synchronized void registerTexture(Minecraft minecraft, String url, Identifier id, NativeImage image) {
        if (this != active) {
            image.close();
            return;
        }
        DynamicTexture texture = null;
        try {
            texture = new DynamicTexture(() -> "doll_skin", image);
            minecraft.getTextureManager().register(id, texture);
            textures.put(url, new Texture(id));
        } catch (RuntimeException e) {
            failedDownloads.put(url, true);
            if (texture == null) {
                image.close();
            } else {
                texture.close();
            }
            KaleidoscopeDollPlayer.LOGGER.debug("Could not register doll skin {}", id, e);
        } finally {
            pendingTextures.remove(url);
        }
    }

    private static void enqueue(String key, Set<String> pending, Cache<String, Boolean> failures, Runnable task) {
        try {
            SKIN_IO.execute(task);
        } catch (RejectedExecutionException e) {
            // Back off instead of retrying the same submission on every rendered frame.
            failures.put(key, true);
            pending.remove(key);
        }
    }

    private static Identifier skinIdentifier(String url) {
        return Identifier.fromNamespaceAndPath(KaleidoscopeDollPlayer.MOD_ID, "doll_skin/" + digest(url));
    }

    /**
     * 用 SHA-1 前 16 位作为纹理 ID 的后缀。
     *
     * <p>不用 {@code String.hashCode()}：它只有 32 位，皮肤一多就可能碰撞，
     * 而碰撞的两个 URL 会共用同一个已注册纹理（纹理注册对已存在的 ID 不会覆盖），
     * 表现为「不同玩偶显示同一张皮」。
     */
    private static String digest(String url) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(url.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(url.hashCode()); // 理论上不会发生
        }
    }

}
