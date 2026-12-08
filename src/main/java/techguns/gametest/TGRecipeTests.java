package techguns.gametest;

import java.util.List;

import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import techguns.Techguns;
import techguns.gun.GunAmmo;
import techguns.gun.GunData;
import techguns.gun.MeleeToolItem;
import techguns.gun.ammo.AmmoType;
import techguns.TGIds;
import techguns.recipe.AmmoChangeRecipe;
import techguns.recipe.MetalPressRecipe;
import techguns.recipe.MiningHeadUpgradeRecipe;
import techguns.recipe.ReactionChamberRecipe;
import techguns.recipe.TransferAmmoRecipe;
import techguns.registry.TGAmmo;
import techguns.registry.TGGuns;
import techguns.registry.TGItems;

/**
 * Crafting recipe serializers (Phase 3 batch 3g): ammo variant change, mining head swap, guns made from guns keeping
 * their rounds.
 */
@GameTestHolder(Techguns.MODID)
@PrefixGameTestTemplate(false)
public class TGRecipeTests {
    private static final String ARENA = "empty_8x4x8";

    private static ItemStack gun(net.minecraft.world.item.Item item, int loaded, String variant) {
        ItemStack stack = new ItemStack(item);
        GunData.setAmmo(stack, new GunAmmo(loaded, variant));
        return stack;
    }

    @GameTest(template = ARENA)
    public static void ammoChangeLoadsNewVariant(GameTestHelper helper) {
        AmmoChangeRecipe recipe = new AmmoChangeRecipe(CraftingBookCategory.EQUIPMENT);
        CraftingInput input = CraftingInput.of(2, 1, List.of(gun(TGGuns.M4.get(), 15, AmmoType.DEFAULT),
                new ItemStack(TGAmmo.ASSAULT_RIFLE_MAGAZINE_INCENDIARY.get())));

        helper.assertTrue(recipe.matches(input, helper.getLevel()), "M4 + incendiary magazine should match");
        ItemStack result = recipe.assemble(input, helper.getLevel().registryAccess());
        NonNullList<ItemStack> remaining = recipe.getRemainingItems(input);

        helper.assertTrue(GunData.loaded(result) == 30 && AmmoType.INCENDIARY.equals(GunData.variant(result)),
                "The M4 should be loaded with 30 incendiary rounds, was " + GunData.ammo(result));
        // 15 of 30 shots = 1 of the magazine's 3 rifle rounds, plus the empty magazine
        helper.assertTrue(remaining.get(0).is(TGAmmo.RIFLE_ROUNDS.get()) && remaining.get(0).getCount() == 1,
                "The gun slot should give back 1 rifle round, was " + remaining.get(0));
        helper.assertTrue(remaining.get(1).is(TGAmmo.ASSAULT_RIFLE_MAGAZINE_EMPTY.get()), "The ammo slot should give back the empty magazine");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void ammoChangeReturnsFullMagazine(GameTestHelper helper) {
        AmmoChangeRecipe recipe = new AmmoChangeRecipe(CraftingBookCategory.EQUIPMENT);
        CraftingInput full = CraftingInput.of(2, 1, List.of(gun(TGGuns.M4.get(), 30, AmmoType.DEFAULT),
                new ItemStack(TGAmmo.ASSAULT_RIFLE_MAGAZINE_INCENDIARY.get())));
        CraftingInput same = CraftingInput.of(2, 1, List.of(gun(TGGuns.M4.get(), 30, AmmoType.DEFAULT),
                new ItemStack(TGAmmo.ASSAULT_RIFLE_MAGAZINE.get())));

        NonNullList<ItemStack> remaining = recipe.getRemainingItems(full);

        helper.assertTrue(remaining.get(0).is(TGAmmo.ASSAULT_RIFLE_MAGAZINE.get()), "A full M4 should give back a full magazine, was " + remaining.get(0));
        helper.assertFalse(recipe.matches(same, helper.getLevel()), "The variant the gun already has should not match");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void miningHeadSwapReturnsOldHead(GameTestHelper helper) {
        MiningHeadUpgradeRecipe recipe = new MiningHeadUpgradeRecipe(CraftingBookCategory.EQUIPMENT);
        MeleeToolItem chainsaw = (MeleeToolItem) TGGuns.CHAINSAW.get();
        CraftingInput input = CraftingInput.of(2, 1, List.of(gun(chainsaw, 100, AmmoType.DEFAULT),
                new ItemStack(TGItems.CHAINSAW_BLADES_CARBON.get())));

        helper.assertTrue(recipe.matches(input, helper.getLevel()), "Chainsaw + carbon blades should match");
        ItemStack result = recipe.assemble(input, helper.getLevel().registryAccess());
        NonNullList<ItemStack> remaining = recipe.getRemainingItems(input);

        helper.assertTrue(chainsaw.headLevel(result) == 2, "The chainsaw should get head level 2, was " + chainsaw.headLevel(result));
        helper.assertTrue(GunData.loaded(result) == 100, "The swap should keep the fuel");
        helper.assertTrue(remaining.get(0).is(TGItems.CHAINSAW_BLADES_STEEL.get()), "The steel blades should come back, was " + remaining.get(0));
        helper.assertFalse(recipe.matches(CraftingInput.of(2, 1, List.of(result, new ItemStack(TGItems.CHAINSAW_BLADES_CARBON.get()))),
                helper.getLevel()), "The installed head should not match");
        helper.assertFalse(recipe.matches(CraftingInput.of(2, 1, List.of(gun(chainsaw, 0, AmmoType.DEFAULT),
                new ItemStack(TGItems.POWER_HAMMER_HEAD_CARBON.get()))), helper.getLevel()), "Another tool's head should not match");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void goldenRevolverKeepsRounds(GameTestHelper helper) {
        RecipeHolder<CraftingRecipe> holder = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(r -> r.value() instanceof TransferAmmoRecipe && r.value().getResultItem(null).is(TGGuns.GOLDEN_REVOLVER.get()))
                .findFirst().orElseThrow();
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        CraftingInput input = CraftingInput.of(3, 3, List.of(gold, gold, gold, gold, gun(TGGuns.REVOLVER.get(), 4, AmmoType.DEFAULT),
                gold, gold, gold, gold));

        helper.assertTrue(holder.value().matches(input, helper.getLevel()), "Revolver in gold should match");
        ItemStack result = holder.value().assemble(input, helper.getLevel().registryAccess());

        helper.assertTrue(result.is(TGGuns.GOLDEN_REVOLVER.get()) && GunData.loaded(result) == 4,
                "The golden revolver should keep the 4 rounds, was " + GunData.ammo(result));
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void netheriteMechanicalPartsChain(GameTestHelper helper) {
        var recipes = helper.getLevel().getRecipeManager();
        // ghast tear -> ghast powder in the Reaction Chamber
        var reaction = (ReactionChamberRecipe) recipes.byKey(TGIds.id("reaction_chamber/ghast_powder")).orElseThrow().value();
        helper.assertTrue(reaction.input().test(new ItemStack(Items.GHAST_TEAR)) && reaction.focus().test(new ItemStack(TGItems.HEAT_RAY_FOCUS.get())),
                "Ghast powder should take a ghast tear with the heat ray focus");
        helper.assertTrue(reaction.liquidLevel() == 4 && reaction.liquidConsumption() == 1000,
                "Ghast powder should react in 4 buckets of acid and use 1, was " + reaction.liquidLevel() + " / " + reaction.liquidConsumption());
        helper.assertTrue(reaction.outputs().getFirst().is(TGItems.GHAST_POWDER.get()), "The reaction should make ghast powder");
        // netherite plate + ghast powder -> netherite mechanical parts in the Metal Press
        var press = (MetalPressRecipe) recipes.byKey(TGIds.id("metal_press/mechanical_parts_netherite")).orElseThrow().value();
        helper.assertTrue(press.first().test(new ItemStack(TGItems.NETHERITE_PLATE.get())) && press.second().test(new ItemStack(TGItems.GHAST_POWDER.get())),
                "Netherite mechanical parts should take a netherite plate and ghast powder");
        helper.assertTrue(press.result().is(TGItems.MECHANICAL_PARTS_NETHERITE.get()), "The press should make netherite mechanical parts");
        helper.succeed();
    }

    /** T4 armor: shaped like the T3 power armor (Mk2 plating) and the HEV suit (nether armor plating, nano fibers). */
    @GameTest(template = ARENA)
    public static void t4ArmorRecipesUseTheirPlating(GameTestHelper helper) {
        var recipes = helper.getLevel().getRecipeManager();
        java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.Item> plating = java.util.Map.of(
                techguns.registry.TGArmors.T4_POWER_CHESTPLATE.get(), TGItems.POWER_PLATING_MK2.get(),
                techguns.registry.TGArmors.T4_PRAETOR_CHESTPLATE.get(), TGItems.NETHER_ARMOR_PLATING.get(),
                techguns.registry.TGArmors.T4_NANO_CHESTPLATE.get(), TGItems.NANO_FIBERS.get());
        plating.forEach((armor, material) -> {
            var id = TGIds.id(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(armor).getPath());
            var recipe = recipes.byKey(id).orElseThrow(() -> new net.minecraft.gametest.framework.GameTestAssertException("Missing recipe " + id));
            var ingredients = recipe.value().getIngredients().stream().filter(i -> !i.isEmpty()).toList();
            long plates = ingredients.stream().filter(i -> i.test(new ItemStack(material))).count();
            helper.assertTrue(recipe.value() instanceof net.minecraft.world.item.crafting.ShapedRecipe && plates >= 5,
                    id + " should be shaped with at least 5 " + material + ", has " + plates);
            helper.assertTrue(ingredients.stream().noneMatch(i -> i.getItems().length > 0 && i.getItems()[0].getItem() instanceof net.minecraft.world.item.ArmorItem),
                    id + " should not upgrade another armor piece");
        });
        helper.succeed();
    }

    /** Techguns 2 smelting: the Chem Lab's raw rubber and raw plastic become rubber bars and plastic sheets. */
    @GameTest(template = ARENA)
    public static void rawRubberAndPlasticSmelt(GameTestHelper helper) {
        var recipes = helper.getLevel().getRecipeManager();
        java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.Item> smelting = java.util.Map.of(
                TGItems.RAW_RUBBER.get(), TGItems.RUBBER_BAR.get(), TGItems.RAW_PLASTIC.get(), TGItems.PLASTIC_SHEET.get());
        smelting.forEach((raw, result) -> {
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(new ItemStack(raw));
            for (var type : List.of(RecipeType.SMELTING, RecipeType.BLASTING)) {
                ItemStack smelted = recipes.getRecipeFor(type, input, helper.getLevel())
                        .map(holder -> holder.value().assemble(input, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
                helper.assertTrue(smelted.is(result), raw + " should " + type + " into " + result + ", was " + smelted);
            }
        });
        helper.succeed();
    }

    /** Techguns 2 smelting gives plates, barrels and turret armor back as the ingots they cost. */
    @GameTest(template = ARENA)
    public static void partsSmeltBackIntoIngots(GameTestHelper helper) {
        var recipes = helper.getLevel().getRecipeManager();
        List<ItemStack[]> parts = List.of(
                new ItemStack[]{new ItemStack(TGItems.STEEL_PLATE.get()), new ItemStack(TGItems.STEEL_INGOT.get())},
                new ItemStack[]{new ItemStack(TGItems.COPPER_PLATE.get()), new ItemStack(Items.COPPER_INGOT)},
                new ItemStack[]{new ItemStack(TGItems.TITANIUM_PLATE.get()), new ItemStack(TGItems.TITANIUM_INGOT.get())},
                new ItemStack[]{new ItemStack(TGItems.NETHERITE_PLATE.get()), new ItemStack(Items.NETHERITE_INGOT)},
                new ItemStack[]{new ItemStack(TGItems.OBSIDIAN_STEEL_BARREL.get()), new ItemStack(TGItems.OBSIDIAN_STEEL_INGOT.get(), 6)},
                new ItemStack[]{new ItemStack(TGItems.TURRET_ARMOR_STEEL.get()), new ItemStack(TGItems.STEEL_INGOT.get(), 5)});
        for (ItemStack[] part : parts) {
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(part[0]);
            ItemStack smelted = recipes.getRecipeFor(RecipeType.SMELTING, input, helper.getLevel())
                    .map(holder -> holder.value().assemble(input, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
            helper.assertTrue(ItemStack.matches(smelted, part[1]), part[0] + " should smelt into " + part[1] + ", was " + smelted);
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void ammoBoxCrafts(GameTestHelper helper) {
        ItemStack result = craft(helper, java.util.Map.of('n', new ItemStack(Items.IRON_NUGGET), 'c', new ItemStack(Items.CHEST), 'i', new ItemStack(Items.IRON_INGOT)),
                "nnn", "ncn", "iii");
        helper.assertTrue(result.is(TGItems.AMMO_BOX.get()) && result.getCount() == 1, "Ammo box recipe gave " + result);
        ItemStack large = craft(helper, java.util.Map.of('i', new ItemStack(Items.IRON_INGOT), 'b', new ItemStack(TGItems.AMMO_BOX.get()),
                'p', new ItemStack(TGItems.IRON_PLATE.get())), "iii", "ibi", "ppp");
        helper.assertTrue(large.is(TGItems.AMMO_BOX_LARGE.get()) && large.getCount() == 1, "Large ammo box recipe gave " + large);
        helper.succeed();
    }

    /** Crafts a 3x3 grid; rows use the keys of {@code key}, a space is an empty slot. */
    private static ItemStack craft(GameTestHelper helper, java.util.Map<Character, ItemStack> key, String... rows) {
        List<ItemStack> items = new java.util.ArrayList<>();
        for (String row : rows) {
            for (char c : row.toCharArray()) {
                items.add(c == ' ' ? ItemStack.EMPTY : key.get(c).copy());
            }
        }
        CraftingInput input = CraftingInput.of(3, 3, items);
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(holder -> holder.value().assemble(input, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
    }

    /** Techguns 2 recipes of the parts the gauss rifle, TFG, hazmat armor and Reaction Chamber blaze rod need. */
    @GameTest(template = ARENA)
    public static void techguns2PartRecipesCraft(GameTestHelper helper) {
        java.util.Map<Character, ItemStack> key = java.util.Map.ofEntries(
                java.util.Map.entry('t', new ItemStack(TGItems.TITANIUM_PLATE.get())),
                java.util.Map.entry('l', new ItemStack(TGItems.LEAD_PLATE.get())),
                java.util.Map.entry('w', new ItemStack(TGItems.GOLD_WIRE.get())),
                java.util.Map.entry('b', new ItemStack(TGItems.CARBON_BARREL.get())),
                java.util.Map.entry('c', new ItemStack(TGItems.CIRCUIT_BOARD_ELITE.get())),
                java.util.Map.entry('r', new ItemStack(TGItems.CARBON_RECEIVER.get())),
                java.util.Map.entry('o', new ItemStack(TGItems.COIL.get())),
                java.util.Map.entry('e', new ItemStack(TGItems.ENRICHED_URANIUM.get())),
                java.util.Map.entry('a', new ItemStack(TGItems.ANTIGRAV_CORE.get())),
                java.util.Map.entry('h', new ItemStack(TGItems.HEAVY_CLOTH.get())),
                java.util.Map.entry('u', new ItemStack(TGItems.RUBBER_BAR.get())),
                java.util.Map.entry('q', new ItemStack(Items.QUARTZ)));
        List<Object[]> cases = List.of(
                new Object[]{new ItemStack(TGItems.GAUSS_BARREL.get()), new String[]{"tww", "bbc", "tww"}},
                new Object[]{new ItemStack(TGItems.SHIELDED_TITANIUM_BARREL.get()), new String[]{"tct", "lbl", "tct"}},
                new Object[]{new ItemStack(TGItems.TITANIUM_RECEIVER.get()), new String[]{"ttt", " rc", "  t"}},
                new Object[]{new ItemStack(TGItems.PLASMA_GENERATOR.get()), new String[]{"lol", "eae", "lol"}},
                new Object[]{new ItemStack(TGItems.PROTECTIVE_FIBER.get(), 3), new String[]{"h  ", " u ", "  l"}},
                new Object[]{new ItemStack(TGItems.QUARTZ_ROD.get()), new String[]{"q  ", " q ", "  q"}},
                // Techguns 2 also had the other diagonal; the mirrored match covers it
                new Object[]{new ItemStack(TGItems.QUARTZ_ROD.get()), new String[]{"  q", " q ", "q  "}});
        for (Object[] c : cases) {
            ItemStack expected = (ItemStack) c[0];
            ItemStack result = craft(helper, key, (String[]) c[1]);
            helper.assertTrue(ItemStack.matches(result, expected), "Expected " + expected + " from " + String.join("/", (String[]) c[1]) + ", got " + result);
        }
        helper.succeed();
    }
}
