package techguns.gametest;

import java.util.HashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.StairsShape;
import techguns.block.CamoNetBlock;
import techguns.world.structure.CampLevelPiece;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import techguns.registry.TGStructures;
import techguns.world.structure.AlienBugNest;
import techguns.world.structure.AvoidingSpreadPlacement;
import techguns.world.structure.CampLevel;
import techguns.world.structure.MilitaryBasePiece;
import techguns.world.structure.MilitaryBaseStructure;
import techguns.world.structure.dungeon.DungeonPreset;
import techguns.world.structure.dungeon.MazeDungeonPath;
import techguns.world.structure.dungeon.SegmentType;
import techguns.world.structure.LegacyTemplatePiece;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import techguns.TGIds;
import techguns.Techguns;
import techguns.entity.spawn.TGSpawnerBlockEntity;
import techguns.registry.TGBlocks;
import techguns.world.LegacyPaletteProcessor;

/** Structures from Techguns 2 (Phase 7b/7c): templates, the legacy palette processor, chest loot, structures and sets. */
@GameTestHolder(Techguns.MODID)
@PrefixGameTestTemplate(false)
public class TGStructureTests {
    private static final String ARENA = "empty_8x10x8";

    /** Template name and the Techguns 2 scan size. */
    private record Expected(String name, int x, int y, int z) {
    }

    private static final List<Expected> TEMPLATES = List.of(
            new Expected("factory_house_small", 9, 7, 11), new Expected("small_trainstation", 11, 7, 11), new Expected("small_mine", 17, 11, 11),
            new Expected("gas_station", 9, 7, 12), new Expected("police_station", 13, 8, 13), new Expected("survivor_hideout", 11, 11, 19),
            new Expected("ore_cluster_spike", 8, 7, 8), new Expected("ore_cluster_meteor_basis", 17, 12, 17),
            new Expected("desert_oil_cluster", 11, 10, 11), new Expected("aircraft_carrier", 54, 24, 21),
            new Expected("nether_altar_small", 11, 9, 11), new Expected("nether_altar_medium", 16, 8, 16),
            new Expected("nether_soul_platform", 13, 10, 13), new Expected("nether_loot_01", 6, 10, 6), new Expected("nether_acid_hole", 9, 6, 9),
            new Expected("nether_ore_cluster_small", 3, 3, 3), new Expected("nether_ore_cluster_castle", 11, 9, 11),
            new Expected("nether_ghast_spawner", 10, 14, 10), new Expected("nether_dungeon_entrance", 10, 6, 7));

    private static StructureTemplate template(GameTestHelper helper, String name) {
        return helper.getLevel().getStructureManager().get(TGIds.id(name))
                .orElseThrow(() -> new IllegalStateException("Missing structure template " + name));
    }

    @GameTest(template = ARENA)
    public static void convertedTemplatesLoad(GameTestHelper helper) {
        for (Expected expected : TEMPLATES) {
            Vec3i size = template(helper, expected.name()).getSize();
            helper.assertTrue(size.equals(new Vec3i(expected.x(), expected.y(), expected.z())), expected.name() + " has the Techguns 2 size, got " + size);
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void gasStationHasSpawnerAndLootChest(GameTestHelper helper) {
        StructureTemplate gasStation = template(helper, "gas_station");
        List<StructureTemplate.StructureBlockInfo> spawners = gasStation.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(),
                TGBlocks.MONSTER_HOLE.get());
        helper.assertTrue(spawners.size() == 1 && spawners.getFirst().nbt() != null
                && spawners.getFirst().nbt().getList("mobTypes", 10).size() == 3 && spawners.getFirst().nbt().getInt("mobsLeft") == 3,
                "Gas station: one monster hole with zombie soldier, farmer and miner, 3 mobs");
        List<StructureTemplate.StructureBlockInfo> chests = gasStation.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.CHEST);
        helper.assertTrue(!chests.isEmpty() && chests.stream().allMatch(c -> c.nbt() != null
                && c.nbt().getString("LootTable").equals("techguns:chests/gasstation")), "Gas station chests use the gas station loot table");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void processorResolvesLegacyPalette(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        StructureTemplate spike = template(helper, "ore_cluster_spike");
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        StructurePlaceSettings settings = new StructurePlaceSettings().addProcessor(LegacyPaletteProcessor.INSTANCE);
        spike.placeInWorld(level, origin, origin, settings, RandomSource.create(42), Block.UPDATE_CLIENTS);
        Set<Block> clusters = new HashSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(7, 6, 7))) {
            Block block = level.getBlockState(pos).getBlock();
            if (TGBlocks.ORE_CLUSTERS.stream().anyMatch(c -> c.get() == block)) {
                clusters.add(block);
            }
            if (level.getBlockEntity(pos) instanceof TGSpawnerBlockEntity spawner) {
                CompoundTag data = spawner.saveWithoutMetadata(level.registryAccess());
                helper.assertTrue(data.getList("mobTypes", 10).getCompound(0).getString("id").equals("techguns:alien_bug"),
                        "The spike's spawner spawns alien bugs");
                helper.assertFalse(data.contains(LegacyPaletteProcessor.KEY), "No processor data left in block entities");
            }
        }
        helper.assertTrue(clusters.size() == 1, "One ore cluster type per structure, got " + clusters);
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void convertedChestLootRolls(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (String name : List.of("gasstation", "policestation", "survivor_hideout", "aircraftcarrier", "castle", "factory_building",
                "small_trainstation", "militarybase_barracks", "militarybase_bunker")) {
            LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, TGIds.id("chests/" + name)));
            helper.assertTrue(table != LootTable.EMPTY, "Loot table chests/" + name + " exists");
            int items = 0;
            for (int i = 0; i < 10; i++) {
                LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(helper.absolutePos(BlockPos.ZERO)))
                        .create(LootContextParamSets.CHEST);
                items += table.getRandomItems(params).stream().mapToInt(ItemStack::getCount).sum();
            }
            helper.assertTrue(items > 0, "chests/" + name + " gives items");
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void overworldStructuresAndSetsAreRegistered(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var structures = registries.registryOrThrow(Registries.STRUCTURE);
        for (TGStructures.Template t : TGStructures.OVERWORLD) {
            helper.assertTrue(structures.containsKey(t.key()), t.name() + " is a structure");
        }
        helper.assertTrue(structures.containsKey(TGStructures.ALIEN_BUG_NEST_KEY), "The alien bug nest is a structure");
        helper.assertTrue(structures.containsKey(TGStructures.MILITARY_BASE_KEY), "The military base is a structure");
        helper.assertTrue(structures.containsKey(TGStructures.CASTLE_KEY), "The castle is a structure");
        helper.assertTrue(structures.containsKey(TGStructures.CITY_KEY), "The city is a structure");
        var sets = registries.registryOrThrow(Registries.STRUCTURE_SET);
        for (TGStructures.Size size : TGStructures.Size.values()) {
            StructureSet set = sets.getOrThrow(size.set);
            helper.assertTrue(set.placement() instanceof AvoidingSpreadPlacement spread && spread.spacing() == size.spacing,
                    size + " structures every " + size.spacing + " chunks");
        }
        helper.assertTrue(sets.getOrThrow(TGStructures.Size.SMALL.set).structures().size() == 4
                && sets.getOrThrow(TGStructures.Size.MEDIUM.set).structures().size() == 5
                && sets.getOrThrow(TGStructures.Size.BIG.set).structures().size() == 4
                && sets.getOrThrow(TGStructures.Size.NETHER_SMALL.set).structures().size() == 5
                && sets.getOrThrow(TGStructures.Size.NETHER_MEDIUM.set).structures().size() == 3
                && sets.getOrThrow(TGStructures.Size.NETHER_BIG.set).structures().size() == 1, "Techguns 2 small and medium tables, the fortress");
        helper.assertTrue(structures.containsKey(TGStructures.NETHER_FORTRESS_KEY), "The Nether fortress is a structure");
        for (TGStructures.Template t : TGStructures.NETHER) {
            helper.assertTrue(structures.containsKey(t.key()), t.name() + " is a structure");
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void templatePieceBuildsFoundation(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 4, 0));
        LegacyTemplatePiece piece = new LegacyTemplatePiece(level.getStructureManager(), TGIds.id("ore_cluster_spike"), origin, Rotation.NONE,
                new BlockPos(4, 0, 4), LegacyPaletteProcessor.BiomeColor.WOODLAND, 3, 7, false);
        BoundingBox box = new BoundingBox(origin.getX() - 1, origin.getY() - 4, origin.getZ() - 1, origin.getX() + 9, origin.getY() + 9, origin.getZ() + 9);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(1), box,
                new ChunkPos(origin), origin);
        int filled = 0;
        int baseBlocks = 0;
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                BlockPos base = origin.offset(x, 0, z);
                if (!level.getBlockState(base).isAir()) {
                    baseBlocks++;
                    if (!level.getBlockState(base.below(3)).isAir()) {
                        filled++;
                    }
                }
            }
        }
        helper.assertTrue(baseBlocks > 0 && filled == baseBlocks, "The foundation reaches 3 blocks under every base block: " + filled + "/" + baseBlocks);
        helper.succeed();
    }

    /** The clusters of a spike placed at {@code origin} into {@code ground}: position to block. */
    private static Map<BlockPos, Block> spikeClusters(ServerLevel level, BlockPos origin, Block ground) {
        BlockPos end = origin.offset(7, 6, 7);
        for (BlockPos pos : BlockPos.betweenClosed(origin, end)) {
            level.setBlock(pos, ground.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        LegacyTemplatePiece piece = new LegacyTemplatePiece(level.getStructureManager(), TGIds.id("ore_cluster_spike"), origin, Rotation.NONE,
                new BlockPos(4, 0, 4), LegacyPaletteProcessor.BiomeColor.WOODLAND, 0, 6, false);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(1),
                BoundingBox.fromCorners(origin, end), new ChunkPos(origin), origin);
        Map<BlockPos, Block> clusters = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(origin, end)) {
            if (level.getBlockState(pos).is(techguns.registry.TGTags.Blocks.ORE_CLUSTERS)) {
                clusters.put(pos.immutable(), level.getBlockState(pos).getBlock());
            }
        }
        return clusters;
    }

    @GameTest(template = ARENA)
    public static void clustersInDeepslateOrBedrockUseTheVariant(GameTestHelper helper) {
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        Map<BlockPos, Block> stone = spikeClusters(helper.getLevel(), origin, Blocks.STONE);
        Map<BlockPos, Block> deepslate = spikeClusters(helper.getLevel(), origin, Blocks.DEEPSLATE);
        Map<BlockPos, Block> bedrock = spikeClusters(helper.getLevel(), origin, Blocks.BEDROCK);
        helper.assertTrue(!stone.isEmpty() && stone.keySet().equals(deepslate.keySet()) && stone.keySet().equals(bedrock.keySet()), "The same number of clusters at the same places");
        stone.forEach((pos, block) -> {
            helper.assertTrue(TGBlocks.DEEPSLATE_ORE_CLUSTERS.keySet().stream().anyMatch(c -> c.get() == block), "Stone clusters in stone, got " + block);
            helper.assertTrue(deepslate.get(pos) == TGBlocks.deepslateOreCluster(block), "The deepslate variant of " + block + ", got " + deepslate.get(pos));
            helper.assertTrue(bedrock.get(pos) == TGBlocks.bedrockOreCluster(block) && bedrock.get(pos) != block,
                    "The bedrock variant of " + block + ", got " + bedrock.get(pos));
        });
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void alienBugNestGenerates(GameTestHelper helper) {
        for (long seed = 0; seed < 5; seed++) {
            AlienBugNest nest = new AlienBugNest(seed, 0, 64, 0, 16 + (int) seed, 20);
            int spawners = nest.spawners().size();
            helper.assertTrue(spawners >= 5 && spawners <= 10, "One spawner per side chamber, got " + spawners);
            helper.assertTrue(nest.blocks().containsValue(TGBlocks.BUGNEST_SAND.get().defaultBlockState())
                    && nest.blocks().values().stream().anyMatch(s -> s.is(TGBlocks.SLIMY_LADDER.get()))
                    && nest.blocks().containsValue(TGBlocks.BUGNEST_EGGS.get().defaultBlockState()), "Walls, slime ladders and eggs");
            BoundingBox bounds = nest.bounds();
            helper.assertTrue(bounds.getXSpan() < 128 && bounds.getZSpan() < 128 && bounds.maxY() <= 64 + 8, "Nest size " + bounds);
        }
        helper.succeed();
    }

    /** A camp on generated ground around (0, 0): flat at y 64, or hills of 6 blocks. */
    private static CampLevel camp(long seed, int sizeX, int sizeZ, boolean hilly) {
        int countX = (sizeX + 8) / 4 + 2;
        int countZ = (sizeZ + 8) / 4 + 2;
        int[] heights = new int[countX * countZ];
        for (int i = 0; i < countX; i++) {
            for (int j = 0; j < countZ; j++) {
                heights[i * countZ + j] = hilly ? 64 + (int) Math.round(3 + 3 * Math.sin(i * 0.7) * Math.cos(j * 0.5)) : 64;
            }
        }
        return MilitaryBasePiece.build(seed, 0, 0, sizeX, sizeZ, LegacyPaletteProcessor.BiomeColor.WOODLAND,
                new MilitaryBaseStructure.HeightGrid(-4, -4, countX, countZ, heights));
    }

    @GameTest(template = ARENA)
    public static void militaryCampGenerates(GameTestHelper helper) {
        int chests = 0;
        for (long seed = 0; seed < 6; seed++) {
            int sizeX = 32 + (int) seed * 9;
            int sizeZ = 79 - (int) seed * 8;
            boolean hilly = seed % 2 == 1;
            CampLevel camp = camp(seed, sizeX, sizeZ, hilly);
            String name = "Camp " + seed + " (" + sizeX + "x" + sizeZ + (hilly ? ", hills" : "") + ")";

            Map<BlockPos, CampLevel.Spawner> spawners = camp.spawners();
            helper.assertTrue(spawners.values().stream().filter(t -> t == CampLevel.Spawner.HELICOPTER).count() == 1,
                    name + ": one helicopter spawner on the flag segment");
            helper.assertTrue(spawners.containsValue(CampLevel.Spawner.SOLDIERS), name + ": soldier spawners on the roads");
            for (BlockPos pos : spawners.keySet()) {
                helper.assertTrue(camp.get(pos.getX(), pos.getY(), pos.getZ()).is(TGBlocks.MILITARY_SPAWN_POINT.get()), name + ": spawner block at " + pos);
            }
            helper.assertTrue(camp.get(0, camp.groundY(0, 0) + 1, 0).is(Blocks.IRON_BARS)
                    && camp.get(sizeX - 1, camp.groundY(sizeX - 1, sizeZ - 1) + 2, sizeZ - 1).is(Blocks.IRON_BARS), name + ": fence corners");
            helper.assertTrue(camp.blocks().containsValue(Blocks.GRAVEL.defaultBlockState()), name + ": gravel roads");

            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (int x = 0; x < sizeX; x++) {
                for (int z = 0; z < sizeZ; z++) {
                    min = Math.min(min, camp.groundY(x, z));
                    max = Math.max(max, camp.groundY(x, z));
                }
            }
            helper.assertTrue(max - min <= 4, name + ": ground flattened to 4 blocks, got " + min + ".." + max);

            CampLevel again = camp(seed, sizeX, sizeZ, hilly);
            helper.assertTrue(again.blocks().equals(camp.blocks()) && again.spawners().equals(camp.spawners()), name + ": rebuilt the same from its seed");

            for (ResourceKey<LootTable> table : camp.chests().values()) {
                helper.assertTrue(helper.getLevel().getServer().reloadableRegistries().getLootTable(table) != LootTable.EMPTY, table + " exists");
                chests++;
            }
        }
        helper.assertTrue(chests > 0, "Bunkers and barracks have loot chests");
        helper.succeed();
    }

    /** Techguns 2 city on flat or hilly ground: concrete roads, buildings with doors, windows and lamps, rebuilt the same. */
    @GameTest(template = ARENA)
    public static void cityGenerates(GameTestHelper helper) {
        for (long seed = 0; seed < 6; seed++) {
            int sizeX = 32 + (int) seed * 9;
            int sizeZ = 79 - (int) seed * 8;
            boolean hilly = seed % 2 == 1;
            int countX = (sizeX + 8) / 4 + 2;
            int countZ = (sizeZ + 8) / 4 + 2;
            int[] heights = new int[countX * countZ];
            for (int i = 0; i < countX; i++) {
                for (int j = 0; j < countZ; j++) {
                    heights[i * countZ + j] = hilly ? 64 + (int) Math.round(2 + 2 * Math.sin(i * 0.7) * Math.cos(j * 0.5)) : 64;
                }
            }
            var grid = new MilitaryBaseStructure.HeightGrid(-4, -4, countX, countZ, heights);
            CampLevel city = techguns.world.structure.CityPiece.build(seed, 0, 0, sizeX, sizeZ, 65, grid);
            String name = "City " + seed + " (" + sizeX + "x" + sizeZ + (hilly ? ", hills" : "") + ")";
            var blocks = city.blocks().values();
            helper.assertTrue(blocks.stream().anyMatch(b -> b.is(TGBlocks.CONCRETE_GREY.get())), name + ": concrete roads");
            helper.assertTrue(blocks.stream().anyMatch(b -> b.is(Blocks.OAK_DOOR)), name + ": building doors");
            helper.assertTrue(blocks.stream().anyMatch(b -> b.is(TGBlocks.LAMP_WHITE.get())), name + ": ceiling lamps");
            helper.assertTrue(blocks.stream().anyMatch(b -> b.is(Blocks.OAK_TRAPDOOR)), name + ": roof hatches");
            long buildings = blocks.stream().filter(b -> b.is(Blocks.OAK_TRAPDOOR)).count();
            helper.assertTrue(buildings >= 2, name + ": several buildings, got " + buildings);
            int maxY = city.blocks().keySet().stream().mapToInt(BlockPos::getY).max().orElse(0);
            helper.assertTrue(maxY <= 65 + 16 + 2, name + ": at most 16 blocks high, got " + (maxY - 65));
            CampLevel again = techguns.world.structure.CityPiece.build(seed, 0, 0, sizeX, sizeZ, 65, grid);
            helper.assertTrue(again.blocks().equals(city.blocks()), name + ": rebuilt the same from its seed");
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void castleSegmentTemplatesLoad(GameTestHelper helper) {
        var manager = helper.getLevel().getStructureManager();
        for (int level = -1; level < 6; level++) {
            for (SegmentType type : SegmentType.values()) {
                var id = DungeonPreset.CASTLE.template(type, level, 6);
                var template = manager.get(id);
                helper.assertTrue(template.isPresent(), id + " exists");
                Vec3i size = template.get().getSize();
                helper.assertTrue(size.equals(new Vec3i(5, 5 * type.height, 5)), id + " is one cell, got " + size);
            }
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void netherSegmentTemplatesLoad(GameTestHelper helper) {
        var manager = helper.getLevel().getStructureManager();
        for (int level = 0; level < 5; level++) {
            for (SegmentType type : SegmentType.values()) {
                var id = DungeonPreset.NETHER.template(type, level, 8);
                var template = manager.get(id);
                helper.assertTrue(template.isPresent(), id + " exists");
                Vec3i size = template.get().getSize();
                helper.assertTrue(size.equals(new Vec3i(5, 5 * type.height, 5)), id + " is one cell, got " + size);
            }
        }
        helper.succeed();
    }

    /** The fortress: entered from the top level, where only the entrance is, down a ramp; bottom layer, no roof. */
    @GameTest(template = ARENA)
    public static void netherFortressMazeGenerates(GameTestHelper helper) {
        for (long seed = 0; seed < 20; seed++) {
            int x = 6 + (int) (seed % 4);
            int y = 5 + (int) (seed % 5);
            MazeDungeonPath path = new MazeDungeonPath(x, y, x, RandomSource.create(seed));
            DungeonPreset.NETHER.init(path);
            path.generatePath();
            List<String> top = new java.util.ArrayList<>();
            boolean[] bottomLayer = {false};
            boolean[] roof = {false};
            path.generateDungeon((type, level, cx, cy, cz, rotation) -> {
                if (cy == y - 1) {
                    top.add(type.name());
                }
                bottomLayer[0] |= cy == 0 && type != SegmentType.FOUNDATION;
                roof[0] |= level == -1;
            });
            String name = "Fortress " + seed + " (" + x + "x" + y + "x" + x + ")";
            helper.assertTrue(path.unmatched() == 0 && path.numSegments() > 3, name + ": every cell gets a segment, unmatched " + path.unmatched() + " of " + path.numSegments());
            helper.assertTrue(path.startPos()[1] == y - 1, name + ": the entrance is on the top level");
            helper.assertTrue(top.equals(List.of(SegmentType.ENTRANCE.name())) || top.stream().allMatch(t -> t.equals("ENTRANCE") || t.equals("RAMP")),
                    name + ": only the entrance (and its ramp) on the top level, got " + top);
            helper.assertTrue(bottomLayer[0] && !roof[0], name + ": a bottom layer, no roof");
        }
        helper.succeed();
    }

    /** All segments a castle path places: type, level, cell and rotation. */
    private static List<String> castlePlacements(long seed, int x, int y, int z, int[] counts) {
        MazeDungeonPath path = new MazeDungeonPath(x, y, z, RandomSource.create(seed));
        DungeonPreset.CASTLE.init(path);
        path.generatePath();
        List<String> placed = new java.util.ArrayList<>();
        path.generateDungeon((type, level, cx, cy, cz, rotation) -> {
            placed.add(type + "@" + level + ":" + cx + "," + cy + "," + cz + "r" + rotation);
            if (type == SegmentType.ENTRANCE) {
                counts[0]++;
            }
        });
        counts[1] = path.numSegments();
        counts[2] = path.unmatched();
        return placed;
    }

    @GameTest(template = ARENA)
    public static void castleMazeGenerates(GameTestHelper helper) {
        for (long seed = 0; seed < 20; seed++) {
            int x = 6 + (int) (seed % 4);
            int y = 4 + (int) (seed % 4);
            int[] counts = new int[3];
            List<String> placed = castlePlacements(seed, x, y, x, counts);
            String name = "Castle " + seed + " (" + x + "x" + y + "x" + x + ")";
            helper.assertTrue(counts[1] > 0 && counts[2] == 0, name + ": every cell gets a segment, " + counts[2] + " of " + counts[1] + " unmatched");
            helper.assertTrue(counts[0] >= 1, name + ": an entrance");
            helper.assertTrue(placed.stream().anyMatch(p -> p.contains("@-1:")), name + ": a roof");
            helper.assertTrue(placed.equals(castlePlacements(seed, x, y, x, new int[3])), name + ": the same path from the same seed");
        }
        helper.succeed();
    }

    /**
     * 9d: the template ground check reads the liquid on top from two heightmaps instead of the whole noise column; on
     * the overworld noise generator both give the same answer, over land and sea.
     */
    @GameTest(template = ARENA)
    public static void liquidCheckMatchesNoiseColumn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var registries = level.registryAccess();
        var settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(
                net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD);
        var biomes = net.minecraft.world.level.biome.MultiNoiseBiomeSource.createFromPreset(registries
                .registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getHolderOrThrow(net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        var generator = new net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator(biomes, settings);
        long seed = 9_000_009L;
        var randomState = net.minecraft.world.level.levelgen.RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), seed);
        var context = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(registries, generator, biomes, randomState,
                level.getStructureManager(), seed, ChunkPos.ZERO, level, biome -> true);
        int liquid = 0;
        int dry = 0;
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                int x = i * 401 - 3200;
                int z = j * 401 - 3200;
                int surface = generator.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
                boolean column = !generator.getBaseColumn(x, z, level, randomState).getBlock(surface - 1).getFluidState().isEmpty();
                helper.assertTrue(column == techguns.world.structure.LegacyTemplateStructure.liquidOnTop(context, x, z, surface),
                        "liquid on top at " + x + ", " + z + ": column " + column);
                if (column) {
                    liquid++;
                } else {
                    dry++;
                }
            }
        }
        helper.assertTrue(liquid > 0 && dry > 0, "samples over land and sea: " + dry + " dry, " + liquid + " liquid");
        helper.succeed();
    }
    /**
     * 1.12 chests side by side were one double chest: the converted templates pair them, and every pair stays whole
     * under each rotation and mirror the template piece can place it with.
     */
    @GameTest(template = ARENA)
    public static void templateChestsArePaired(GameTestHelper helper) {
        int pairs = 0;
        for (ResourceLocation id : convertedTemplates()) {
            StructureTemplate template = helper.getLevel().getStructureManager().get(id).orElseThrow();
            List<StructureTemplate.StructureBlockInfo> infos = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.CHEST, false);
            for (Mirror mirror : Mirror.values()) {
                for (Rotation rotation : Rotation.values()) {
                    // as placeInWorld transforms them
                    StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setMirror(mirror);
                    Map<BlockPos, BlockState> chests = new HashMap<>();
                    for (StructureTemplate.StructureBlockInfo info : infos) {
                        chests.put(StructureTemplate.calculateRelativePosition(settings, info.pos()), info.state().mirror(mirror).rotate(rotation));
                    }
                    int found = assertChestPairs(helper, id + " " + rotation + " " + mirror, chests);
                    if (mirror == Mirror.NONE && rotation == Rotation.NONE) {
                        pairs += found;
                    }
                }
            }
        }
        // Techguns 2: aircraft carrier 5, gas station 3, survivor hideout 2, factory house and police station 1, Nether dungeon 2
        helper.assertTrue(pairs == 14, "14 double chests in the converted templates, got " + pairs);
        helper.succeed();
    }

    /** The converted Techguns 2 templates: the structures and every maze dungeon segment. */
    private static List<ResourceLocation> convertedTemplates() {
        List<ResourceLocation> ids = new ArrayList<>();
        TEMPLATES.forEach(t -> ids.add(TGIds.id(t.name())));
        for (DungeonPreset preset : DungeonPreset.values()) {
            for (String name : preset.templates) {
                for (SegmentType type : SegmentType.values()) {
                    ids.add(TGIds.id("dungeon/" + name + "/" + type.fileName()));
                }
            }
        }
        return ids;
    }

    /**
     * 1.12 doors split their state between the halves (facing and open below, hinge above); the converted templates
     * store the joined state in both, since placing a template copies one half into the other.
     */
    @GameTest(template = ARENA)
    public static void templateDoorsAreWhole(GameTestHelper helper) {
        List<Block> doors = BuiltInRegistries.BLOCK.stream().filter(b -> b instanceof DoorBlock).toList();
        int pairs = 0;
        for (ResourceLocation id : convertedTemplates()) {
            StructureTemplate template = helper.getLevel().getStructureManager().get(id).orElseThrow();
            Map<BlockPos, BlockState> halves = new HashMap<>();
            for (Block door : doors) {
                template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), door, false).forEach(info -> halves.put(info.pos(), info.state()));
            }
            for (Map.Entry<BlockPos, BlockState> half : halves.entrySet()) {
                if (half.getValue().getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) {
                    continue;
                }
                BlockState upper = halves.get(half.getKey().above());
                helper.assertTrue(upper != null && upper.equals(half.getValue().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER)),
                        id + ": door halves disagree at " + half.getKey() + ": " + half.getValue() + " / " + upper);
                pairs++;
            }
        }
        helper.assertTrue(pairs > 0, "The Nether dungeon has doors");
        helper.succeed();
    }

    /** Camp stairs take their corner shape from their neighbours, as 1.12 drew them. */
    @GameTest(template = ARENA)
    public static void campStairsFormCorners(GameTestHelper helper) {
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState();
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        // the stair in front of the north-facing one faces east: an outer corner
        blocks.put(origin, stairs.setValue(StairBlock.FACING, Direction.NORTH));
        blocks.put(origin.north(), stairs.setValue(StairBlock.FACING, Direction.EAST));
        CampLevelPiece.placeBlocks(helper.getLevel(), blocks, new BoundingBox(origin).inflatedBy(2));
        BlockState corner = helper.getLevel().getBlockState(origin);
        helper.assertTrue(corner.getValue(StairBlock.SHAPE) == StairsShape.OUTER_LEFT || corner.getValue(StairBlock.SHAPE) == StairsShape.OUTER_RIGHT,
                "The camp stair should form an outer corner, got " + corner);
        helper.succeed();
    }

    /** Military camp loot chests standing side by side are double chests, like 1.12 joined them. */
    @GameTest(template = ARENA)
    public static void campChestsArePaired(GameTestHelper helper) {
        int pairs = 0;
        for (long seed = 0; seed < 12; seed++) {
            CampLevel camp = camp(seed, 48, 48, false);
            Map<BlockPos, BlockState> chests = new HashMap<>();
            camp.chests().keySet().forEach(pos -> chests.put(pos, camp.blocks().get(pos)));
            pairs += assertChestPairs(helper, "Camp " + seed, chests);
        }
        helper.assertTrue(pairs > 0, "Some camp has a double chest");
        helper.succeed();
    }

    /** Every double chest half has its other half; no two single chests stand side by side. Returns the pairs. */
    private static int assertChestPairs(GameTestHelper helper, String name, Map<BlockPos, BlockState> chests) {
        int halves = 0;
        for (Map.Entry<BlockPos, BlockState> chest : chests.entrySet()) {
            BlockState state = chest.getValue();
            if (state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockState other = chests.get(chest.getKey().relative(side));
                    helper.assertTrue(other == null || other.getValue(ChestBlock.TYPE) != ChestType.SINGLE,
                            name + ": single chests side by side at " + chest.getKey());
                }
                continue;
            }
            halves++;
            BlockState other = chests.get(chest.getKey().relative(ChestBlock.getConnectedDirection(state)));
            helper.assertTrue(other != null && other.getValue(ChestBlock.FACING) == state.getValue(ChestBlock.FACING)
                    && other.getValue(ChestBlock.TYPE) == state.getValue(ChestBlock.TYPE).getOpposite(), name + ": broken double chest at " + chest.getKey());
        }
        return halves / 2;
    }

    /**
     * Camp roofs of top camouflage nets join up like the standing nets, also across a chunk edge. World generation never
     * updates neighbour shapes, so the piece connects them itself.
     */
    @GameTest(template = ARENA)
    public static void campCamoNetsConnect(GameTestHelper helper) {
        BlockPos origin = helper.absolutePos(new BlockPos(1, 2, 1));
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        BlockState top = TGBlocks.CAMO_NET_TOP_WOOD.get().defaultBlockState();
        BlockState wall = TGBlocks.CAMO_NET_WOOD.get().defaultBlockState();
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 3; z++) {
                blocks.put(origin.offset(x, 2, z), top);
            }
            blocks.put(origin.offset(x, 0, 0), wall);
            blocks.put(origin.offset(x, 1, 0), wall);
        }
        // two "chunks": x 0..1 placed first, x 2..3 later
        BoundingBox first = new BoundingBox(origin.getX(), origin.getY(), origin.getZ(), origin.getX() + 1, origin.getY() + 2, origin.getZ() + 2);
        CampLevelPiece.placeBlocks(helper.getLevel(), blocks, first);
        CampLevelPiece.placeBlocks(helper.getLevel(), blocks, first.moved(2, 0, 0));
        ServerLevel level = helper.getLevel();
        BlockState middle = level.getBlockState(origin.offset(1, 2, 1));
        helper.assertTrue(middle.getValue(CamoNetBlock.NORTH) && middle.getValue(CamoNetBlock.EAST) && middle.getValue(CamoNetBlock.SOUTH)
                && middle.getValue(CamoNetBlock.WEST), "An inner top net connects on all sides, got " + middle);
        BlockState edge = level.getBlockState(origin.offset(1, 2, 0));
        helper.assertTrue(!edge.getValue(CamoNetBlock.NORTH) && edge.getValue(CamoNetBlock.EAST) && edge.getValue(CamoNetBlock.WEST),
                "An edge top net connects along the edge and across the chunk edge, got " + edge);
        BlockState corner = level.getBlockState(origin.offset(3, 2, 2));
        helper.assertTrue(corner.getValue(CamoNetBlock.NORTH) && corner.getValue(CamoNetBlock.WEST) && !corner.getValue(CamoNetBlock.EAST)
                && !corner.getValue(CamoNetBlock.SOUTH), "A corner top net connects inwards, got " + corner);
        BlockState wallState = level.getBlockState(origin.offset(1, 1, 0));
        helper.assertTrue(wallState.getValue(CamoNetBlock.EAST) && wallState.getValue(CamoNetBlock.WEST), "A net wall connects, got " + wallState);
        helper.succeed();
    }
}
