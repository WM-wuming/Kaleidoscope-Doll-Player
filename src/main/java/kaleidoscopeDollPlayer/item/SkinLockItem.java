package kaleidoscopeDollPlayer.item;

import com.kaleidoscopedoll.compat.DollInventory;
import com.kaleidoscopedoll.entity.DollEntity;
import com.kaleidoscopedoll.init.ModDataComponent;
import com.kaleidoscopedoll.item.DollEntityItem;
import com.mojang.authlib.GameProfile;
import kaleidoscopeDollPlayer.block.entity.DollBlockEntity;
import kaleidoscopeDollPlayer.duck.PlayerDollEntity;
import kaleidoscopeDollPlayer.registry.ModBlocks;
import kaleidoscopeDollPlayer.registry.ModItems;
import kaleidoscopeDollPlayer.util.DollSkinProfiles;
import kaleidoscopeDollPlayer.util.SkinSnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class SkinLockItem extends Item {
    private static final Set<ServerPlayer> PENDING = ConcurrentHashMap.newKeySet();

    public SkinLockItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack lock, Slot slot, ClickAction action, Player player) {
        ItemStack doll = slot.getItem();
        if (action != ClickAction.SECONDARY
                || slot.container != player.getInventory() || !slot.allowModification(player)) {
            return false;
        }
        boolean entityDoll = doll.getItem() instanceof DollEntityItem
                && DollEntityItem.getBlockFromItemStack(doll) == ModBlocks.DOLL_BLOCK;
        if (!entityDoll && !doll.is(ModItems.PLAYER_DOLL)) {
            return false;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            var menu = player.containerMenu;
            GameProfile original = inventoryDollProfile(doll, entityDoll);
            lockSkin(serverPlayer, lock, original, entityDoll, () -> player.containerMenu == menu && menu.getCarried() == lock
                    && slot.getItem() == doll && !doll.isEmpty() && slot.allowModification(player)
                    && sameProfile(inventoryDollProfile(doll, entityDoll), original), frozen -> {
                if (doll.getCount() == 1) {
                    writeInventoryDollProfile(doll, frozen, entityDoll);
                } else {
                    ItemStack single = doll.split(1);
                    writeInventoryDollProfile(single, frozen, entityDoll);
                    DollInventory.returnToInventory(player, single);
                }
                slot.setChanged();
            });
        }
        return true;
    }

    private static @Nullable GameProfile inventoryDollProfile(ItemStack stack, boolean entityDoll) {
        if (!entityDoll) {
            return DollItem.getGameProfile(stack);
        }
        if (DollEntityItem.getBlockFromItemStack(stack) != ModBlocks.DOLL_BLOCK) {
            return null;
        }
        CompoundTag entityTag = stack.get(ModDataComponent.TAG_DOLL_ENTITY);
        return entityTag == null ? null : entityTag.getString(PlayerDollEntity.OWNER_TAG)
                .map(PlayerDollEntity::decodeProfile).orElse(null);
    }

    private static void writeInventoryDollProfile(ItemStack stack, GameProfile frozen, boolean entityDoll) {
        if (entityDoll) {
            CompoundTag entityTag = Objects.requireNonNull(stack.get(ModDataComponent.TAG_DOLL_ENTITY)).copy();
            entityTag.putString(PlayerDollEntity.OWNER_TAG, PlayerDollEntity.encodeProfile(frozen));
            stack.set(ModDataComponent.TAG_DOLL_ENTITY, entityTag);
        } else {
            stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(frozen));
        }
    }

    private static boolean sameProfile(@Nullable GameProfile current, @Nullable GameProfile original) {
        return current == original || (current != null && original != null && DollSkinProfiles.sameSkinProfile(current, original));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        return player == null ? InteractionResult.PASS
                : useOnDoll(context.getLevel(), context.getClickedPos(), player, context.getHand());
    }

    public static InteractionResult useOnDoll(Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (!(level.getBlockEntity(pos) instanceof DollBlockEntity doll)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            ItemStack lock = player.getItemInHand(hand);
            GameProfile original = doll.getOwnerProfile();
            lockSkin(serverPlayer, lock, original, false, () -> player.level() == level && player.getItemInHand(hand) == lock
                    && level.hasChunkAt(pos) && level.getBlockEntity(pos) == doll
                    && player.isWithinBlockInteractionRange(pos, 0.0)
                    && level.mayInteract(player, pos) && Objects.equals(doll.getOwnerProfile(), original), doll::setOwnerProfile);
        }
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult useOnEntityDoll(DollEntity doll, Player player, InteractionHand hand) {
        ItemStack lock = player.getItemInHand(hand);
        if (!lock.is(ModItems.SKIN_LOCK) || player.isSpectator() || !doll.getDisplayBlockState().is(ModBlocks.DOLL_BLOCK)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            Level level = doll.level();
            PlayerDollEntity owner = (PlayerDollEntity) doll;
            GameProfile original = owner.kaleidoscopeDollPlayer$getOwnerProfile();
            lockSkin(serverPlayer, lock, original, true, () -> player.level() == level && doll.level() == level
                    && doll.isAlive() && doll.getDisplayBlockState().is(ModBlocks.DOLL_BLOCK)
                    && player.getItemInHand(hand) == lock && player.isWithinEntityInteractionRange(doll, 0.0)
                    && sameProfile(owner.kaleidoscopeDollPlayer$getOwnerProfile(), original),
                    owner::kaleidoscopeDollPlayer$setOwnerProfile);
        }
        return InteractionResult.SUCCESS;
    }

    private static void lockSkin(ServerPlayer player, ItemStack lock, @Nullable GameProfile profile, boolean resolveMissingSkin,
                                 BooleanSupplier stillValid, Consumer<GameProfile> save) {
        if (player.isSpectator() || !lock.is(ModItems.SKIN_LOCK) || !stillValid.getAsBoolean()) {
            return;
        }
        if (SkinSnapshot.isLocked(profile)) {
            message(player, "already_locked");
            return;
        }
        boolean hasSkin = SkinSnapshot.skin(profile) != null;
        String unresolvedName = !hasSkin && resolveMissingSkin && profile != null && DollSkinProfiles.isPlayerName(profile.name())
                ? profile.name() : null;
        if (!hasSkin && unresolvedName == null) {
            message(player, "unavailable");
            return;
        }
        if (!PENDING.add(player)) {
            message(player, "pending");
            return;
        }
        message(player, "pending");
        var server = player.level().getServer();
        var work = unresolvedName == null ? SkinSnapshot.lock(profile)
                : DollSkinProfiles.resolve(server, unresolvedName).thenCompose(resolved -> resolved == null
                        ? CompletableFuture.failedFuture(new IllegalArgumentException("No available skin"))
                        : SkinSnapshot.lock(resolved.partialProfile()));
        work.whenComplete((frozen, error) -> server.execute(() -> {
            PENDING.remove(player);
            if (server.getPlayerList().getPlayer(player.getUUID()) != player || !player.isAlive()) {
                return;
            }
            if (error != null) {
                message(player, "unavailable");
            } else if (player.isSpectator() || !lock.is(ModItems.SKIN_LOCK) || !stillValid.getAsBoolean()) {
                message(player, "cancelled");
            } else {
                save.accept(frozen);
                if (!player.getAbilities().instabuild) {
                    lock.shrink(1);
                }
                player.getInventory().setChanged();
                player.containerMenu.broadcastChanges();
                message(player, "success");
            }
        }));
    }

    private static void message(Player player, String status) {
        player.sendOverlayMessage(Component.translatable("message.kaleidoscope_doll_player.skin_lock." + status));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.kaleidoscope_doll_player.skin_lock"));
    }
}
