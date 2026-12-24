package com.goodcontent.oredeposits.client;

import com.goodcontent.oredeposits.registry.ModBlocks;
import com.goodcontent.oredeposits.compat.ExcavatedVariantSupport;
import com.goodcontent.oredeposits.compat.exposure.ExcavatedExposureModels;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = "ore_deposits", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    private static Block[] grassyMargins() {
        return ForgeRegistries.BLOCKS.getValues().stream().filter(block -> {
            var margin = ExcavatedVariantSupport.identifyBlock(block);
            if (margin == null) return false;
            var id = ForgeRegistries.BLOCKS.getKey(margin.substrate());
            return ExcavatedExposureModels.grassy(id.getNamespace() + "_" + id.getPath());
        }).toArray(Block[]::new);
    }

    @SubscribeEvent public static void grassBlocks(RegisterColorHandlersEvent.Block event) {
        Block[] margins = grassyMargins();
        if (net.minecraftforge.fml.ModList.get().isLoaded("bettergrass")) GrassConnections.configure(margins);
        event.register((state, level, pos, tint) -> level == null || pos == null ? GrassColor.getDefaultColor()
                : BiomeColors.getAverageGrassColor(level, pos), margins);
    }

    @SubscribeEvent public static void grassItems(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> GrassColor.getDefaultColor(), grassyMargins());
    }

    @SuppressWarnings("deprecation")
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ModBlocks.surfaceSampleEntries().forEach(entry ->
                    ItemBlockRenderTypes.setRenderLayer(entry.getValue().get(), RenderType.cutout()));
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.OIL_SEEP.get(), RenderType.cutout());
        });
    }
}
