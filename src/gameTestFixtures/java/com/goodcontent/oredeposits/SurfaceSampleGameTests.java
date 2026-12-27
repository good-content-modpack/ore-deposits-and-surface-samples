package com.goodcontent.oredeposits;

import com.goodcontent.oredeposits.api.event.DepositSurveyEvent;
import com.goodcontent.oredeposits.block.SurfaceSampleBlock;
import com.goodcontent.oredeposits.registry.ModBlocks;
import com.goodcontent.oredeposits.worldgen.DepositClass;
import com.goodcontent.oredeposits.worldgen.DepositMorphology;
import com.goodcontent.oredeposits.worldgen.DepositSampleContext;
import com.goodcontent.oredeposits.worldgen.HostedBodyPlacement;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

@GameTestHolder("ore_deposits")
@PrefixGameTestTemplate(false)
public final class SurfaceSampleGameTests {
    public static final class Recorder {
        final ArrayList<DepositSurveyEvent> events = new ArrayList<>();
        @SubscribeEvent public void survey(DepositSurveyEvent event) { events.add(event); }
    }

    public static final class Veto {
        private final ServerPlayer player;
        private final BlockPos pos;
        boolean deny = true;

        Veto(ServerPlayer player, BlockPos pos) { this.player = player; this.pos = pos; }

        @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
        public void breakBlock(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
            if (deny && event.getPlayer() == player && event.getPos().equals(pos)) event.setCanceled(true);
        }
    }

    @GameTest(templateNamespace = "ore_deposits", template = "sample", timeoutTicks = 40)
    public static void highlandSkarnClipsTheActualBodyFloor(GameTestHelper helper) {
        var level = helper.getLevel();
        var fixture = helper.absolutePos(new BlockPos(1, 0, 1));
        var origin = new BlockPos(fixture.getX(), 121, fixture.getZ());
        var morphology = DepositMorphology.STACKED_REPLACEMENT_LENSES;
        long salt = 0;
        List<BlockPos> offsets;
        do {
            offsets = morphology.sample(new DepositSampleContext(level.getSeed(), origin, salt++, 40, DepositClass.HOME));
        } while (salt < 64 && offsets.stream().noneMatch(offset -> offset.getY() < 0));
        helper.assertTrue(offsets.stream().anyMatch(offset -> offset.getY() < 0), "fixture must cross the placement floor");
        long occurrenceSalt = salt - 1;
        var stone = Blocks.STONE.defaultBlockState();
        var skarn = ModBlocks.getBlock("highland_skarn", "stone").get();
        var originals = new LinkedHashMap<BlockPos, BlockState>();
        try {
            for (var offset : offsets) {
                var pos = origin.offset(offset);
                originals.put(pos, level.getBlockState(pos));
                level.setBlock(pos, stone, 2);
            }
            var home = new DepositSampleContext(level.getSeed(), origin, occurrenceSalt, 120, DepositClass.HOME);
            var echo = new DepositSampleContext(level.getSeed(), origin, occurrenceSalt, 40, DepositClass.ECHO);
            var below = new DepositSampleContext(level.getSeed(), origin.below(), occurrenceSalt, 40, DepositClass.HOME);
            var wrongDimension = level.getServer().getLevel(Level.NETHER);
            helper.assertTrue(wrongDimension != null, "fixture must have a non-Overworld dimension");
            helper.assertTrue(HostedBodyPlacement.place(wrongDimension, home, morphology, "highland_skarn",
                    (pos, rock) -> rock.is(Blocks.STONE)).candidates() == 0, "Skarn must reject the Nether");
            helper.assertTrue(HostedBodyPlacement.place(level, echo, morphology, "highland_skarn",
                    (pos, rock) -> rock.is(Blocks.STONE)).candidates() == 0, "Skarn must reject echo bodies");
            helper.assertTrue(HostedBodyPlacement.place(level, below, morphology, "highland_skarn",
                    (pos, rock) -> rock.is(Blocks.STONE)).candidates() == 0, "Skarn must reject centers at Y120");
            var result = HostedBodyPlacement.place(level, home, morphology, "highland_skarn",
                    (pos, rock) -> rock.is(Blocks.STONE));
            helper.assertTrue(result.candidates() == 40, "Skarn budget must be capped before sampling");
            helper.assertTrue(result.changed() == offsets.stream().filter(offset -> offset.getY() >= 0).count(),
                    "all eligible blocks above the floor must change");
            var eligible = originals.keySet().stream().filter(p -> p.getY() > 120).collect(java.util.stream.Collectors.toSet());
            for (var pos : originals.keySet()) {
                var expected = com.goodcontent.oredeposits.worldgen.OreBody.interior(eligible, pos)
                        ? ModBlocks.core("highland_skarn") : skarn;
                helper.assertTrue(level.getBlockState(pos).is(pos.getY() > 120 ? expected : Blocks.STONE),
                        "unexpected Skarn floor result at " + pos);
            }
            helper.succeed();
        } finally {
            originals.forEach((pos, state) -> level.setBlock(pos, state, 2));
        }
    }

    @GameTest(templateNamespace = "ore_deposits", template = "sample", timeoutTicks = 40)
    public static void ordinaryPlacementClosesMoltenCells(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var original = level.getBlockState(pos);
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "liquid-placer"));
        player.setPos(pos.getX() + 3, pos.getY(), pos.getZ());
        try {
            for (var molten : List.of(com.goodcontent.oredeposits.registry.ModFluids.TITANIUM,
                    com.goodcontent.oredeposits.registry.ModFluids.THORIUM, com.goodcontent.oredeposits.registry.ModFluids.MOLYBDENUM)) {
                for (var fluid : List.of(molten.source().get().getSource(false), molten.flowing().get().getFlowing(4, false))) {
                    level.setBlockAndUpdate(pos, fluid.createLegacyBlock());
                    helper.assertTrue(level.getFluidState(pos).isSource() == fluid.isSource(), "test must start with its authored fluid shape");
                    var stack = new ItemStack(Blocks.COBBLESTONE);
                    var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                    var context = new net.minecraft.world.item.context.BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
                    helper.assertTrue(((net.minecraft.world.item.BlockItem) stack.getItem()).place(context).consumesAction()
                                    && level.getBlockState(pos).is(Blocks.COBBLESTONE),
                            "ordinary placement must replace molten source and flowing cells");
                }
            }
            helper.succeed();
        } finally {
            level.setBlockAndUpdate(pos, original);
        }
    }

    @GameTest(templateNamespace = "ore_deposits", template = "sample", timeoutTicks = 40)
    public static void extractionWaitsForNativeRemoval(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var original = level.getBlockState(pos);
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "sample-miner"));
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        var packets = new ArrayList<net.minecraft.network.protocol.Packet<?>>();
        var local = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), local, player) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) { packets.add(packet); }
        };
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
        var recorder = new Recorder();
        var veto = new Veto(player, pos);
        MinecraftForge.EVENT_BUS.register(recorder);
        MinecraftForge.EVENT_BUS.register(veto);
        try {
            var ore = ModBlocks.getBlock("copper_bloom", "stone").get();
            level.setBlockAndUpdate(pos, ore.defaultBlockState());
            com.goodcontent.oredeposits.salience.DepositSurveyEpisodes.sampleRead(player, "copper_bloom");
            helper.assertTrue(recorder.events.size() == 1, "sample should establish one live survey");
            String survey = recorder.events.get(0).episodeId();
            helper.assertTrue(!player.gameMode.destroyBlock(pos) && level.getBlockState(pos).is(ore), "native veto must preserve ore");
            helper.assertTrue(recorder.events.size() == 1 && packets.stream().noneMatch(net.minecraft.network.protocol.game.ClientboundSoundPacket.class::isInstance),
                    "canceled break must not complete survey or consume the cue");
            veto.deny = false;
            helper.assertTrue(player.gameMode.destroyBlock(pos) && !level.getBlockState(pos).is(ore), "allowed retry must remove ore");
            helper.assertTrue(recorder.events.size() == 2 && recorder.events.get(1).kind() == DepositSurveyEvent.Kind.DEPOSIT_EXTRACTED
                    && survey.equals(recorder.events.get(1).episodeId()), "native removal must complete the original survey once");
            helper.assertTrue(packets.stream().filter(net.minecraft.network.protocol.game.ClientboundSoundPacket.class::isInstance).count() == 1,
                    "native removal must dispatch exactly one private cue");
            helper.succeed();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto);
            MinecraftForge.EVENT_BUS.unregister(recorder);
            level.setBlockAndUpdate(pos, original);
        }
    }

    @GameTest(templateNamespace = "ore_deposits", template = "sample", timeoutTicks = 40)
    public static void collectionHonorsPermissionAndDoesNotLoadChunks(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "sample-reader"));
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(pos.getX(), pos.getY(), pos.getZ());
        var recorder = new Recorder();
        MinecraftForge.EVENT_BUS.register(recorder);
        try {
            // Exercise the actual filtered runtime family set. Ironstone remains excluded.
            var expectedFamilies = java.util.Set.of("brassroot", "copper_bloom", "tin_quartz", "coal_measures",
                    "highland_skarn", "ghostpitch", "embercrown", "black_shale");
            var registered = ModBlocks.oreDefinitions().stream().map(definition -> definition.id())
                    .collect(java.util.stream.Collectors.toSet());
            helper.assertTrue(registered.equals(expectedFamilies), "native sample families differ: " + registered);
            for (var definition : ModBlocks.oreDefinitions()) {
                var sample = ModBlocks.surfaceSampleEntries().stream()
                        .filter(e -> e.getKey().equals(definition.surfaceSampleBlockId()))
                        .findFirst().orElseThrow().getValue().get();
                var expectedItem = ForgeRegistries.ITEMS.getValue(
                        new ResourceLocation("ore_deposits", definition.smallOreChunkItemId()));
                for (boolean wet : new boolean[]{false, true}) {
                    level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(pos, (wet ? Blocks.WATER : Blocks.AIR).defaultBlockState());
                    var stack = new ItemStack(sample);
                    var item = (net.minecraft.world.item.BlockItem) stack.getItem();
                    player.getAbilities().mayBuild = true;
                    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    var placementHit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false);
                    var context = new net.minecraft.world.item.context.BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, placementHit);
                    helper.assertTrue(item.place(context).consumesAction(), "native sample placement failed");
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    var state = level.getBlockState(pos);
                    helper.assertTrue(state.is(sample) && state.getValue(SurfaceSampleBlock.WATERLOGGED) == wet,
                            "native placement must preserve water source only when placed wet");
                    var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                    player.getAbilities().mayBuild = false;
                    helper.assertTrue(sample.use(state, level, pos, player, InteractionHand.MAIN_HAND, hit) == InteractionResult.PASS,
                            "without build permission collection must pass");
                    helper.assertTrue(level.getBlockState(pos).equals(state) && recorder.events.isEmpty(), "denied use must preserve sample and emit no event");
                    player.getAbilities().mayBuild = true;
                    var beforeChunks = level.getChunkSource().getLoadedChunksCount();
                    helper.assertTrue(sample.use(state, level, pos, player, InteractionHand.MAIN_HAND, hit) == InteractionResult.CONSUME, "authorized collection consumes interaction");
                    helper.assertTrue(level.getBlockState(pos).is(wet ? Blocks.WATER : Blocks.AIR), "sample must become water or air");
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2));
                    helper.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(expectedItem) && drops.get(0).getItem().getCount() == 1,
                            "one matching small ore chunk must pop into the world");
                    drops.forEach(ItemEntity::discard);
                    helper.assertTrue(player.getInventory().isEmpty(), "collection does not silently fill inventory");
                    helper.assertTrue(level.getChunkSource().getLoadedChunksCount() == beforeChunks, "collection must not load chunks to search for a deposit");
                    helper.assertTrue(recorder.events.size() == 1 && recorder.events.get(0).player() == player
                            && recorder.events.get(0).kind() == DepositSurveyEvent.Kind.SAMPLE_READ
                            && recorder.events.get(0).family().equals(definition.id()), "collection only reports the sampled family, not deposit extraction");
                    recorder.events.clear();
                    player.getPersistentData().remove(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
                }
            }
            helper.succeed();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(recorder);
        }
    }
}
