package com.goodcontent.oredeposits.block;

import org.jetbrains.annotations.Nullable;
import com.goodcontent.oredeposits.visual.ExposureState;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** Ordinary ore mechanics with a compact, automatically persisted visual style. */
public class GeologicalOreBlock extends Block {
    private final String family;
    private final @Nullable Block substrate;
    public GeologicalOreBlock(String family, @Nullable Block substrate, Properties properties) {
        super(properties);
        this.family = family;
        this.substrate = substrate;
        registerDefaultState(defaultBlockState().setValue(ExposureState.STYLE, 0));
    }
    public final String family() { return family; }

    public final boolean isCore() { return substrate == null; }
    public final @Nullable Block substrate() { return substrate; }

    @Override public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return dropsWithHost(state, params, substrate);
    }

    /** The native loot table decides whether the ore stays intact. Only a harvested chunk releases its host. */
    public final List<ItemStack> dropsWithHost(BlockState state, LootParams.Builder params, @Nullable Block host) {
        var drops = super.getDrops(state, params);
        if (isCore() || host == null || !(params.getOptionalParameter(LootContextParams.THIS_ENTITY) instanceof Player)) return drops;
        var chunkId = ResourceLocation.fromNamespaceAndPath("ore_deposits", "ore_chunk_" + family);
        if (!ForgeRegistries.ITEMS.containsKey(chunkId)) return drops;
        return releaseHost(drops, ForgeRegistries.ITEMS.getValue(chunkId), state.getBlock().asItem(), host.asItem());
    }

    static List<ItemStack> releaseHost(List<ItemStack> drops, Item chunk, Item intact, Item host) {
        if (chunk == null || chunk == Items.AIR || host == Items.AIR) return drops;
        return OreDropRefund.add(drops, stack -> !stack.isEmpty() && stack.is(chunk),
                stack -> stack.is(intact) || stack.is(host), () -> new ItemStack(host));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ExposureState.STYLE);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(ExposureState.STYLE, ExposureState.placedStyle(family, context.getClickedPos()));
    }
}
