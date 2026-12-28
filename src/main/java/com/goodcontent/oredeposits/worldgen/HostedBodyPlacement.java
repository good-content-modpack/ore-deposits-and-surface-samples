package com.goodcontent.oredeposits.worldgen;

import com.goodcontent.oredeposits.RealisticOresMod;
import com.goodcontent.oredeposits.compat.ExcavatedVariantSupport;
import com.goodcontent.oredeposits.registry.ModBlocks;
import com.goodcontent.oredeposits.visual.ExposureState;
import com.goodcontent.oredeposits.visual.ExposureField;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Both generators use the same replaceability snapshot. No neighbor chunk is requested or deferred. */
public final class HostedBodyPlacement {
    static final int SKARN_MIN_Y = 121;
    static final int SKARN_MAX_BUDGET = 40;
    private static final TagKey<Block> EMBERCROWN_SEDIMENTS =
            TagKey.create(Registries.BLOCK, new ResourceLocation("ore_deposits", "embercrown_sediments"));
    private static final Set<String> MISSING = ConcurrentHashMap.newKeySet();
    private HostedBodyPlacement() {}
    public record Result(int candidates,int unavailable,int placements,int changed) {}
    public static Result place(WorldGenLevel level, DepositSampleContext context, DepositMorphology morphology, String family,
                               BiPredicate<BlockPos,BlockState> eligible) {
        BlockPos origin = context.origin();
        boolean skarn = family.equals("highland_skarn");
        var bounds = switch (family) {
            case "ghostpitch" -> DepositPlacementBounds.GHOSTPITCH;
            case "embercrown" -> DepositPlacementBounds.EMBERCROWN;
            default -> null;
        };
        if (bounds != null && (!bounds.allowsCenter(level, context)
                || (level instanceof WorldGenRegion region
                    && (region.getCenter().getChessboardDistance(new ChunkPos(origin)) > 1
                        || !level.ensureCanWrite(origin))))) {
            return new Result(0, 0, 0, 0);
        }
        if (skarn && (context.depositClass() != DepositClass.HOME || origin.getY() < SKARN_MIN_Y
                || !level.getLevel().dimension().equals(Level.OVERWORLD))) {
            return new Result(0, 0, 0, 0);
        }
        if (skarn && context.blockBudget() > SKARN_MAX_BUDGET) {
            context = new DepositSampleContext(context.worldSeed(), origin, context.occurrenceSalt(),
                    SKARN_MAX_BUDGET, context.depositClass());
        }
        List<BlockPos> offsets = morphology.sample(context);
        Map<BlockPos,BlockState> footprint = new LinkedHashMap<>();
        int unavailable=0;
        // Fit across internal seams where possible; for a larger occurrence retain only
        // the cells within the writable decoration window. Never re-anchor a remote start.
        BlockPos anchor=origin;
        HostedDecorationWindow window = null;
        if (!offsets.isEmpty() && level instanceof WorldGenRegion region) {
            window = new HostedDecorationWindow(region.getCenter());
            if (!window.contains(origin)) return new Result(offsets.size(), offsets.size(), 0, 0);
            anchor = window.anchor(origin, offsets);
        }
        for (BlockPos offset : offsets) {
            BlockPos p=anchor.offset(offset);
            if (window != null && !window.contains(p)) { unavailable++; continue; }
            if (skarn && p.getY() < SKARN_MIN_Y) continue;
            if (bounds != null && !bounds.allowsBlockY(p.getY())) continue;
            if (level.isOutsideBuildHeight(p) || !level.ensureCanWrite(p)) { unavailable++; continue; }
            BlockState rock=level.getBlockState(p);
            if (!eligible.test(p,rock)) continue;
            BlockState hosted;
            if (rock.is(Blocks.STONE) || rock.is(Blocks.DEEPSLATE)) {
                hosted=ModBlocks.getBlock(family,rock.is(Blocks.STONE)?"stone":"deepslate").get().withPropertiesOf(rock);
            } else {
                var v=ExcavatedVariantSupport.find(family,rock.getBlock());
                if (v != null && rock.is(v.substrate())) {
                    hosted = v.hostedOre().withPropertiesOf(rock);
                } else if (bounds == DepositPlacementBounds.EMBERCROWN && rock.is(EMBERCROWN_SEDIMENTS)) {
                    hosted = ModBlocks.getBlock(family, "stone").get().defaultBlockState();
                } else {
                    String pair=family+"/"+rock.getBlock();
                    if (MISSING.add(pair)) RealisticOresMod.LOGGER.warn("No hosted ore for {}; leaving substrate unchanged",pair);
                    continue;
                }
            }
            footprint.put(p,hosted);
        }
        int changed=0;
        BlockState core = ModBlocks.core(family).defaultBlockState();
        for (var e:footprint.entrySet()) {
            var p = e.getKey();
            BlockState ore = OreBody.interior(footprint.keySet(), p) ? core : e.getValue();
            if (level.setBlock(p, ore.setValue(ExposureState.STYLE, ExposureField.slot(family, p)), 2)) changed++;
        }
        return new Result(offsets.size(),unavailable,footprint.size(),changed);
    }
}
