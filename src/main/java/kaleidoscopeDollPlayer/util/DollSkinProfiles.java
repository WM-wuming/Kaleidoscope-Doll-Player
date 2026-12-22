package kaleidoscopeDollPlayer.util;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.util.concurrent.ThreadFactoryBuilder;
import com.mojang.authlib.GameProfile;
import kaleidoscopeDollPlayer.item.DollItem;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public final class DollSkinProfiles {
    public static final int CHECK_INTERVAL_TICKS = 40;
    public static final int REFRESH_INTERVAL_TICKS = 1200;
    private static final int MAX_RETRIES = 3;
    private static final ThreadPoolExecutor PROFILE_IO = new ThreadPoolExecutor(
            4, 4, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(128),
            new ThreadFactoryBuilder().setDaemon(true).setNameFormat("doll-profile-%d").build());
    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final CompletableFuture<Lookup> EMPTY = CompletableFuture.completedFuture(null);
    private static final Cache<MinecraftServer, Cache<String, CompletableFuture<Lookup>>> SERVERS =
            CacheBuilder.newBuilder().weakKeys().build();

    private record Lookup(ResolvableProfile profile, boolean fresh) {}

    private DollSkinProfiles() {}

    public static boolean hasTextures(@Nullable ResolvableProfile profile) {
        return profile != null && profile.partialProfile().properties().containsKey("textures");
    }

    public static boolean isPlayerName(@Nullable String name) {
        return name != null && PLAYER_NAME.matcher(name).matches();
    }

    public static int checkInterval(@Nullable GameProfile profile) {
        if (profile == null || !isPlayerName(profile.name())) {
            return 0;
        }
        SkinSnapshot.Skin skin = SkinSnapshot.skin(profile);
        if (skin == null) {
            return CHECK_INTERVAL_TICKS;
        }
        return skin instanceof SkinSnapshot.Embedded embedded && embedded.locked() ? 0 : REFRESH_INTERVAL_TICKS;
    }

    public static @Nullable GameProfile updatedProfile(MinecraftServer server, @Nullable GameProfile current) {
        if (current == null || SkinSnapshot.isLocked(current) || !isPlayerName(current.name())) {
            return null;
        }
        Lookup resolved = lookup(server, current.name()).getNow(null);
        if (resolved == null || (!resolved.fresh() && SkinSnapshot.skin(current) != null)) {
            return null;
        }
        GameProfile updated = resolved.profile().partialProfile();
        return sameSkinProfile(updated, current) ? null : updated;
    }

    public static boolean sameSkinProfile(GameProfile first, GameProfile second) {
        // Compare texture values rather than Authlib's version-dependent Property equality.
        return Objects.equals(first.id(), second.id()) && Objects.equals(first.name(), second.name())
                && Objects.equals(SkinSnapshot.textureValue(first), SkinSnapshot.textureValue(second));
    }

    public static CompletableFuture<ResolvableProfile> resolve(MinecraftServer server, String name) {
        return lookup(server, name).thenApply(result -> result == null ? null : result.profile());
    }

    private static CompletableFuture<Lookup> lookup(MinecraftServer server, String name) {
        if (!isPlayerName(name)) {
            return EMPTY;
        }
        var profiles = profiles(server);
        String key = name.toLowerCase(Locale.ROOT);
        var cached = profiles.get(key);
        return cached != null ? cached : profiles.computeIfAbsent(key,
                ignored -> fetch(server, name, MAX_RETRIES).exceptionally(error -> null));
    }

    // Cache the lookup, not a reference to the slot that originally held the doll.
    private static ConcurrentMap<String, CompletableFuture<Lookup>> profiles(MinecraftServer server) {
        var cache = SERVERS.getIfPresent(server);
        if (cache == null) {
            cache = SERVERS.asMap().computeIfAbsent(server, key -> CacheBuilder.newBuilder()
                    .maximumSize(1024).expireAfterWrite(3, TimeUnit.MINUTES).build());
        }
        return cache.asMap();
    }

    private static CompletableFuture<Lookup> fetch(MinecraftServer server, String name, int retries) {
        // Prefer a fresh session response over the vanilla profile resolver's cached skin.
        CompletableFuture<GameProfile> request;
        try {
            request = CompletableFuture.supplyAsync(() -> {
                if (server.isStopped()) return null;
                try {
                    return PlayerProfileFetcher.fetchByName(name);
                } catch (Exception ignored) {
                    return null;
                }
            }, PROFILE_IO);
        } catch (RejectedExecutionException full) {
            // Never run blocking HTTP on the caller, even during a large chunk load.
            return retry(server, name, retries);
        }
        return request.thenCompose(profile -> {
            if (server.isStopped()) {
                return EMPTY;
            }
            if (SkinSnapshot.skin(profile) != null) {
                return CompletableFuture.completedFuture(new Lookup(resolved(profile), true));
            }
            return ResolvableProfile.createUnresolved(name).resolveProfile(server.services().profileResolver())
                    .handle((fallback, error) -> SkinSnapshot.skin(fallback) instanceof SkinSnapshot.Remote
                            ? new Lookup(resolved(fallback), false) : null);
        }).thenCompose(profile -> profile != null ? CompletableFuture.completedFuture(profile)
                : retry(server, name, retries));
    }

    private static CompletableFuture<Lookup> retry(MinecraftServer server, String name, int retries) {
        if (retries == 0 || server.isStopped()) {
            return EMPTY;
        }
        return EMPTY.thenComposeAsync(ignored -> server.isStopped() ? EMPTY : fetch(server, name, retries - 1),
                CompletableFuture.delayedExecutor(5L << (MAX_RETRIES - retries), TimeUnit.SECONDS));
    }

    private static ResolvableProfile resolved(GameProfile profile) {
        return ResolvableProfile.createResolved(DollItem.normalizeProfile(profile));
    }
}
