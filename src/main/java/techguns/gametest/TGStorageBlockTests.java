package techguns.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredBlock;
import techguns.TGIds;
import techguns.Techguns;
import techguns.radiation.ItemRadiation;
import techguns.registry.TGBlocks;
import techguns.registry.TGItems;
import techguns.registry.TGTags;

/**
 * Metal and raw metal storage blocks (vanilla iron_block / raw_iron_block): 9 items craft into the block and back, the
 * block drops itself with a good enough pickaxe and carries the common storage block tags.
 */
@GameTestHolder(Techguns.MODID)
@PrefixGameTestTemplate(false)
public class TGStorageBlockTests {
    private static final String ARENA = "empty_8x4x8";

    /** Storage block -> (item it stores, common tag material). */
    private record Stored(Item item, String material) {
        /** {@code c:raw_materials/<metal>} or {@code c:ingots/<metal>}. */
        TagKey<Item> itemTag() {
            return material.startsWith("raw_") ? TGTags.Items.rawMaterial(material.substring("raw_".length())) : TGTags.Items.ingot(material);
        }
    }

    private static Map<DeferredBlock<Block>, Stored> storage() {
        return Map.of(
                TGBlocks.URANIUM_BLOCK, new Stored(TGItems.URANIUM_INGOT.get(), "uranium"),
                TGBlocks.TIN_BLOCK, new Stored(TGItems.TIN_INGOT.get(), "tin"),
                TGBlocks.RAW_TIN_BLOCK, new Stored(TGItems.RAW_TIN.get(), "raw_tin"),
                TGBlocks.LEAD_BLOCK, new Stored(TGItems.LEAD_INGOT.get(), "lead"),
                TGBlocks.RAW_LEAD_BLOCK, new Stored(TGItems.RAW_LEAD.get(), "raw_lead"),
                TGBlocks.TITANIUM_BLOCK, new Stored(TGItems.TITANIUM_INGOT.get(), "titanium"),
                TGBlocks.RAW_TITANIUM_BLOCK, new Stored(TGItems.RAW_TITANIUM.get(), "raw_titanium"),
                TGBlocks.RAW_URANIUM_BLOCK, new Stored(TGItems.RAW_URANIUM.get(), "raw_uranium"));
    }

    private static ItemStack craft(GameTestHelper helper, CraftingInput input) {
        ServerLevel level = helper.getLevel();
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
    }

    /** The result of the Techguns recipe {@code name}, empty if it is missing or doesn't match. */
    private static ItemStack craftOwn(GameTestHelper helper, String name, CraftingInput input) {
        ServerLevel level = helper.getLevel();
        return level.getRecipeManager().byKey(TGIds.id(name))
                .filter(recipe -> recipe.value() instanceof CraftingRecipe crafting && crafting.matches(input, level))
                .map(recipe -> ((CraftingRecipe) recipe.value()).assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
    }

    @GameTest(template = ARENA)
    public static void everyStorageBlockIsListed(GameTestHelper helper) {
        helper.assertTrue(storage().size() == TGBlocks.storageBlocks().size(),
                "The test should cover all " + TGBlocks.storageBlocks().size() + " storage blocks");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void nineItemsCraftIntoTheBlockAndBack(GameTestHelper helper) {
        storage().forEach((block, stored) -> {
            String item = BuiltInRegistries.ITEM.getKey(stored.item()).getPath();
            String blockName = block.getId().getPath();
            CraftingInput items = CraftingInput.of(3, 3, Collections.nCopies(9, new ItemStack(stored.item())));
            ItemStack packed = craftOwn(helper, blockName, items);
            helper.assertTrue(packed.is(block.get().asItem()) && packed.getCount() == 1,
                    "9 " + stored.item() + " should craft into " + block.getId() + ", got " + packed);
            CraftingInput blocks = CraftingInput.of(1, 1, List.of(new ItemStack(block.get())));
            ItemStack unpacked = craftOwn(helper, item + "_from_" + blockName, blocks);
            helper.assertTrue(unpacked.is(stored.item()) && unpacked.getCount() == 9,
                    block.getId() + " should craft back into 9 " + stored.item() + ", got " + unpacked);

            // in the crafting grid a recipe of another mod for the common tags can win (Oritech: raw uranium), with its own item
            ItemStack gridPacked = craft(helper, items);
            helper.assertTrue(gridPacked.is(TGTags.Items.storageBlock(stored.material())) && gridPacked.getCount() == 1,
                    "9 " + stored.item() + " should craft into a c:storage_blocks/" + stored.material() + ", got " + gridPacked);
            ItemStack gridUnpacked = craft(helper, blocks);
            helper.assertTrue(gridUnpacked.is(stored.itemTag()) && gridUnpacked.getCount() == 9,
                    block.getId() + " should craft back into 9 " + stored.itemTag().location() + ", got " + gridUnpacked);
        });
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void storageBlocksDropThemselvesAndAreTagged(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        storage().forEach((block, stored) -> {
            BlockState state = block.get().defaultBlockState();
            List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, pickaxe);
            helper.assertTrue(drops.size() == 1 && drops.get(0).is(block.get().asItem()) && drops.get(0).getCount() == 1,
                    block.getId() + " should drop itself, got " + drops);
            helper.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE) && state.requiresCorrectToolForDrops(),
                    block.getId() + " should need a pickaxe");
            helper.assertTrue(state.is(TGTags.Blocks.storageBlock(stored.material())) && state.is(Tags.Blocks.STORAGE_BLOCKS),
                    block.getId() + " should be in c:storage_blocks/" + stored.material());
            helper.assertTrue(new ItemStack(block.get()).is(TGTags.Items.storageBlock(stored.material())),
                    block.getId() + " item should be in c:storage_blocks/" + stored.material());
        });
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void toolTiersFollowTheOres(GameTestHelper helper) {
        BlockState titanium = TGBlocks.TITANIUM_BLOCK.get().defaultBlockState();
        helper.assertTrue(new ItemStack(Items.DIAMOND_PICKAXE).isCorrectToolForDrops(titanium), "A diamond pickaxe mines titanium blocks");
        helper.assertFalse(new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(titanium), "An iron pickaxe should not mine titanium blocks");
        BlockState lead = TGBlocks.LEAD_BLOCK.get().defaultBlockState();
        helper.assertTrue(new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(lead), "An iron pickaxe mines lead blocks");
        helper.assertFalse(new ItemStack(Items.STONE_PICKAXE).isCorrectToolForDrops(lead), "A stone pickaxe should not mine lead blocks");
        helper.assertTrue(new ItemStack(Items.STONE_PICKAXE).isCorrectToolForDrops(TGBlocks.TIN_BLOCK.get().defaultBlockState()),
                "A stone pickaxe mines tin blocks");
        helper.assertTrue(TGBlocks.LEAD_BLOCK.get().defaultBlockState().is(BlockTags.BEACON_BASE_BLOCKS), "Metal blocks are beacon bases");
        helper.assertFalse(TGBlocks.RAW_LEAD_BLOCK.get().defaultBlockState().is(BlockTags.BEACON_BASE_BLOCKS), "Raw blocks are no beacon bases");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void uraniumBlocksGlowAndRadiate(GameTestHelper helper) {
        int ore = TGBlocks.URANIUM_ORE.get().defaultBlockState().getLightEmission();
        int raw = ItemRadiation.of(new ItemStack(TGItems.RAW_URANIUM.get()));
        for (DeferredBlock<Block> block : List.of(TGBlocks.URANIUM_BLOCK, TGBlocks.RAW_URANIUM_BLOCK)) {
            helper.assertTrue(block.get().defaultBlockState().getLightEmission() == ore, block.getId() + " glows like the ore");
            int radiation = ItemRadiation.of(new ItemStack(block.get()));
            helper.assertTrue(radiation > raw, block.getId() + " should radiate more than raw uranium, was " + radiation);
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void rawUraniumSmeltsIntoRadioactiveIngots(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Item> rawUranium = new ArrayList<>(List.of(TGItems.RAW_URANIUM.get()));
        // with -Pcompat_mods=true: what Oritech's recipe turns our raw uranium block into
        BuiltInRegistries.ITEM.getOptional(TGIds.parse("oritech:raw_uranium")).ifPresent(rawUranium::add);
        for (RecipeType<? extends AbstractCookingRecipe> type : List.of(RecipeType.SMELTING, RecipeType.BLASTING)) {
            for (Item raw : rawUranium) {
                SingleRecipeInput input = new SingleRecipeInput(new ItemStack(raw));
                ItemStack result = level.getRecipeManager().getRecipeFor(type, input, level)
                        .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
                helper.assertTrue(result.is(TGItems.URANIUM_INGOT.get()), type + " of " + raw + " should give a uranium ingot, got " + result);
            }
        }
        ItemStack ingot = new ItemStack(TGItems.URANIUM_INGOT.get());
        helper.assertTrue(ingot.is(TGTags.Items.ingot("uranium")), "The uranium ingot should be in c:ingots/uranium");
        helper.assertTrue(ItemRadiation.of(ingot) > 0, "The uranium ingot should be radioactive");
        helper.succeed();
    }
}
