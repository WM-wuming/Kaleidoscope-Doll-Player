package kaleidoscopeDollPlayer.gametest;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.kaleidoscopedoll.inventory.ComputerMenu;
import com.kaleidoscopedoll.init.ModDataComponent;
import com.kaleidoscopedoll.item.DollEntityItem;
import com.kaleidoscopedoll.item.crafting.DollFunctionRecipe;
import kaleidoscopeDollPlayer.block.DollBlock;
import kaleidoscopeDollPlayer.block.entity.DollBlockEntity;
import kaleidoscopeDollPlayer.duck.PlayerDollEntity;
import kaleidoscopeDollPlayer.item.DollItem;
import kaleidoscopeDollPlayer.menu.ComputerDollSlot;
import kaleidoscopeDollPlayer.registry.ModBlocks;
import kaleidoscopeDollPlayer.registry.ModItems;
import kaleidoscopeDollPlayer.util.DollSkinProfiles;
import kaleidoscopeDollPlayer.util.SkinImages;
import kaleidoscopeDollPlayer.util.SkinSnapshot;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

public final class PlayerDollTests {
    @GameTest
    public void skinRefreshAndCache(GameTestHelper test) throws IOException {
        GameProfile unresolved = new GameProfile(UUID.randomUUID(), "Player");
        check(DollSkinProfiles.checkInterval(null) == 0, "Empty dolls should not poll");
        check(DollSkinProfiles.checkInterval(unresolved) == 40, "Missing skins should resolve quickly");
        var locked = SkinSnapshot.create(unresolved, dollSkinPng(), true);
        check(DollSkinProfiles.checkInterval(locked) == 0, "Snapshots should not refresh");
        var json = JsonParser.parseString(PlayerDollEntity.encodeProfile(locked)).getAsJsonObject();
        var textures = JsonParser.parseString(new String(Base64.getDecoder().decode(json.get("textures").getAsString()),
                StandardCharsets.UTF_8)).getAsJsonObject();
        textures.getAsJsonObject("textures").getAsJsonObject("SKIN").addProperty("doll_live", true);
        json.addProperty("textures", Base64.getEncoder().encodeToString(textures.toString().getBytes(StandardCharsets.UTF_8)));
        var live = PlayerDollEntity.decodeProfile(json.toString());
        check(DollSkinProfiles.checkInterval(live) == 1200, "Live skins should refresh at the slower interval");
        check(SkinSnapshot.skin(live).textureKey().equals(SkinSnapshot.skin(locked).textureKey()),
                "Locking an unchanged skin should reuse its texture");

        // A working set larger than the previous 512-entry cap should stay warm.
        String[] payloads = new String[640];
        SkinSnapshot.Skin[] skins = new SkinSnapshot.Skin[payloads.length];
        for (int i = 0; i < payloads.length; i++) {
            textures.addProperty("timestamp", i);
            payloads[i] = Base64.getEncoder().encodeToString(textures.toString().getBytes(StandardCharsets.UTF_8));
            skins[i] = SkinSnapshot.parse(payloads[i]);
        }
        for (int i = 0; i < payloads.length; i++) {
            check(skins[i] != null && skins[i] == SkinSnapshot.parse(payloads[i]), "Cached skin was decoded twice");
        }
        test.succeed();
    }

    @GameTest
    public void computerKeepsPaidDolls(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = new ComputerMenu(1, player.getInventory());
        var input = menu.getSlot(0);
        var output = menu.getSlot(1);
        check(input instanceof ComputerDollSlot && output instanceof ComputerDollSlot, "Computer slots were not patched");
        var paid = new ItemStack(ModItems.PLAYER_DOLL, 6);
        paid.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved("Player"));
        input.set(new ItemStack(BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.WOOL).iterator().next().value(), 3));
        output.set(paid);
        check(output.getItem().getCount() == 6, "Paid batch was truncated");
        check(menu.quickMoveStack(player, 1).getCount() == 6, "Paid batch was not moved");
        check(input.getItem().getCount() == 3, "Paid batch charged wool a second time");
        test.succeed();
    }

    @GameTest
    public void placedDollKeepsWaterSource(GameTestHelper test) {
        var relative = new BlockPos(1, 1, 1);
        test.setBlock(relative.below(), Blocks.STONE);
        test.setBlock(relative, Blocks.WATER);
        var level = test.getLevel();
        var pos = test.absolutePos(relative);

        placeDoll(test, pos, new ItemStack(ModItems.PLAYER_DOLL));

        var state = level.getBlockState(pos);
        check(state.is(ModBlocks.DOLL_BLOCK) && state.getValue(DollBlock.WATERLOGGED), "Doll was not waterlogged");
        var fluid = level.getFluidState(pos);
        check(fluid.is(Fluids.WATER) && fluid.isSource(), "Waterlogged doll lost its water source");
        test.succeed();
    }

    @GameTest
    public void dollPlacementRespectsEntityCollision(GameTestHelper test) {
        var relative = new BlockPos(1, 1, 1);
        test.setBlock(relative.below(), Blocks.STONE);
        var pigType = BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("minecraft", "pig")).orElseThrow();
        var pig = test.spawn(pigType, relative);
        var level = test.getLevel();
        var pos = test.absolutePos(relative);
        var stack = new ItemStack(ModItems.PLAYER_DOLL);

        placeDoll(test, pos, stack);
        check(level.getBlockState(pos).isAir() && stack.getCount() == 1, "Blocked placement changed the block or consumed the doll");
        pig.discard();
        placeDoll(test, pos, stack);
        check(level.getBlockState(pos).is(ModBlocks.DOLL_BLOCK) && stack.isEmpty(), "Unobstructed placement did not consume the doll");
        test.succeed();
    }

    private static void placeDoll(GameTestHelper test, BlockPos pos, ItemStack stack) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.getAbilities().instabuild = false;
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        ModItems.PLAYER_DOLL.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    @GameTest
    public void snapshotLocksEntityDolls(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var player = test.makeMockServerPlayerInLevel();
        var hand = InteractionHand.MAIN_HAND;
        var lock = new ItemStack(ModItems.SKIN_LOCK, 2);
        var carriedLock = new ItemStack(ModItems.SKIN_LOCK, 2);
        var blank = DollEntityItem.createItemWithBlockState(ModBlocks.DOLL_BLOCK.defaultBlockState());
        var entity = DollEntityItem.getDollEntity(level, blank);
        var owner = (PlayerDollEntity) entity;
        var png = dollSkinPng();
        // Use an embedded, unlocked skin so the test does not need a skin service.
        var json = JsonParser.parseString(PlayerDollEntity.encodeProfile(SkinSnapshot.create(null, png, true))).getAsJsonObject();
        var textures = JsonParser.parseString(new String(Base64.getDecoder().decode(json.get("textures").getAsString()),
                StandardCharsets.UTF_8)).getAsJsonObject();
        textures.getAsJsonObject("textures").getAsJsonObject("SKIN").addProperty("doll_live", true);
        json.addProperty("textures", Base64.getEncoder().encodeToString(textures.toString().getBytes(StandardCharsets.UTF_8)));
        owner.kaleidoscopeDollPlayer$setOwnerProfile(PlayerDollEntity.decodeProfile(json.toString()));
        check(SkinSnapshot.skin(owner.kaleidoscopeDollPlayer$getOwnerProfile()) instanceof SkinSnapshot.Embedded
                && !SkinSnapshot.isLocked(owner.kaleidoscopeDollPlayer$getOwnerProfile()), "Doll did not start with a live skin");

        entity.setHoldItem(new ItemStack(Items.FEATHER));
        var inventoryDoll = DollEntityItem.createItemWithEntity(entity);
        entity.setHoldItem(ItemStack.EMPTY);
        var slot = new Slot(player.getInventory(), 9, 0, 0);
        slot.set(inventoryDoll);
        var pos = test.absolutePos(new BlockPos(1, 1, 1));
        entity.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        check(level.addFreshEntity(entity), "Entity doll did not spawn");
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        player.getAbilities().instabuild = false;
        player.setShiftKeyDown(true);
        player.setItemInHand(hand, lock);

        entity.interact(player, hand, Vec3.ZERO);
        test.startSequence()
                .thenWaitUntil(() -> assertReady(test, SkinSnapshot.isLocked(owner.kaleidoscopeDollPlayer$getOwnerProfile()),
                        "Right-click did not lock the placed entity doll"))
                .thenExecute(() -> {
                    check(lock.getCount() == 1 && entity.getHoldItem().isEmpty(),
                            "Placed entity doll did not consume exactly one snapshot or took it as a held item");
                    entity.interact(player, hand, Vec3.ZERO);
                    check(lock.getCount() == 1 && entity.getHoldItem().isEmpty(), "A locked entity doll took another snapshot");
                    var restored = (PlayerDollEntity) DollEntityItem.getDollEntity(level, DollEntityItem.createItemWithEntity(entity));
                    check(SkinSnapshot.isLocked(restored.kaleidoscopeDollPlayer$getOwnerProfile()), "Picked-up entity doll lost its lock");
                    player.containerMenu.setCarried(carriedLock);
                    check(ModItems.SKIN_LOCK.overrideStackedOnOther(carriedLock, slot, ClickAction.SECONDARY, player),
                            "Snapshot did not handle the entity doll in inventory");
                })
                .thenWaitUntil(() -> assertReady(test, carriedLock.getCount() == 1, "Inventory snapshot was not consumed"))
                .thenExecute(() -> {
                    var restored = DollEntityItem.getDollEntity(level, slot.getItem());
                    var profile = ((PlayerDollEntity) restored).kaleidoscopeDollPlayer$getOwnerProfile();
                    check(SkinSnapshot.skin(profile) instanceof SkinSnapshot.Embedded skin && skin.locked() && skin.slim()
                                    && java.util.Arrays.equals(skin.png(), png),
                            "Inventory snapshot did not preserve the skin and arm model");
                    check(restored.getHoldItem().is(Items.FEATHER), "Inventory snapshot cleared the doll's held item");
                }).thenSucceed();
    }

    @GameTest
    public void skinAndRecipesSurviveWorldLoad(GameTestHelper test) throws IOException {
        var relative = new BlockPos(1, 1, 1);
        test.setBlock(relative, ModBlocks.DOLL_BLOCK);
        var level = test.getLevel();
        var pos = test.absolutePos(relative);
        var doll = (DollBlockEntity) level.getBlockEntity(pos);
        var png = dollSkinPng();
        var profile = SkinSnapshot.create(null, png, false);
        var restored = PlayerDollEntity.decodeProfile(PlayerDollEntity.encodeProfile(profile));
        check(restored != null && DollSkinProfiles.sameSkinProfile(profile, restored), "Reloaded skin was incorrectly treated as changed");
        check(!DollSkinProfiles.sameSkinProfile(profile, SkinSnapshot.create(profile, png, true)), "A changed skin model was ignored");
        doll.setOwnerProfile(profile);
        var drops = Block.getDrops(level.getBlockState(pos), level, pos, doll);
        check(drops.size() == 1 && drops.getFirst().is(ModItems.PLAYER_DOLL), "Block did not drop a player doll");
        check(SkinSnapshot.isLocked(DollItem.getGameProfile(drops.getFirst())), "Block drop lost the skin");

        var totem = DollFunctionRecipe.assembleResult(drops.getFirst(), new ItemStack(Items.TOTEM_OF_UNDYING));
        check(DollFunctionRecipe.isDollTotem(totem) && SkinSnapshot.isLocked(DollItem.getGameProfile(totem)),
                "Totem lost its doll model or skin");

        var recipes = level.getServer().getRecipeManager();
        var lockRecipe = CraftingInput.of(2, 1, List.of(new ItemStack(Items.PAPER), new ItemStack(Items.AMETHYST_SHARD)));
        var lock = recipes.getRecipeFor(RecipeType.CRAFTING, lockRecipe, level).orElseThrow().value().assemble(lockRecipe);
        check(lock.is(ModItems.SKIN_LOCK), "Snapshot recipe did not load");
        var rideRecipe = CraftingInput.of(2, 1, List.of(drops.getFirst(), new ItemStack(Items.SLIME_BALL)));
        var ride = recipes.getRecipeFor(RecipeType.CRAFTING, rideRecipe, level).orElseThrow().value().assemble(rideRecipe);
        check(DollEntityItem.getBlockFromItemStack(ride) == ModBlocks.DOLL_BLOCK, "Rideable recipe lost its doll");
        var riderData = ride.get(ModDataComponent.TAG_DOLL_ENTITY);
        check(riderData != null && StringTag.valueOf(PlayerDollEntity.encodeProfile(profile)).equals(riderData.get(PlayerDollEntity.OWNER_TAG)),
                "Rideable recipe lost its skin");
        test.succeed();
    }

    static byte[] dollSkinPng() throws IOException {
        try (var stream = PlayerDollTests.class.getResourceAsStream("/assets/kaleidoscope_doll_player/textures/doll_default_steve.png")) {
            return SkinImages.normalize(java.util.Objects.requireNonNull(stream).readAllBytes());
        }
    }

    private static void assertReady(GameTestHelper test, boolean condition, String message) {
        test.assertTrue(condition, message);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
