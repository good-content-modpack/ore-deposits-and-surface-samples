package com.goodcontent.oredeposits;

import com.goodcontent.oredeposits.registry.ModBlocks;
import com.goodcontent.oredeposits.compat.ExcavatedVariantSupport;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import com.goodcontent.oredeposits.client.ClientSetup;
import com.goodcontent.oredeposits.client.ClientProcessingMode;
import com.goodcontent.oredeposits.registry.ModFeatures;
import com.goodcontent.oredeposits.registry.ModItems;
import com.goodcontent.oredeposits.registry.ModRecipeSerializers;
import com.goodcontent.oredeposits.registry.ModFluids;
import com.goodcontent.oredeposits.salience.ModSounds;
import com.mojang.logging.LogUtils;
import com.goodcontent.oredeposits.worldgen.DisabledFeatureBiomeModifier;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(RealisticOresMod.MOD_ID)
public final class RealisticOresMod {
    public static final String MOD_ID = "ore_deposits";
    public static final Logger LOGGER = LogUtils.getLogger();

    public RealisticOresMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModFluids.bootstrap();
        ModBlocks.register(modBus);
        ModItems.register(modBus);
        ModFluids.register(modBus);
        ModFeatures.register(modBus);
        ModRecipeSerializers.register(modBus);
        ModSounds.register(modBus);
        DisabledFeatureBiomeModifier.register(modBus);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> modBus.addListener(ClientSetup::onClientSetup));
        modBus.addListener(this::addCreativeTabContents);
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(ExcavatedVariantSupport::reserveMarginRecipes));
    }

    private void addCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            ModItems.getAllBlockItems().forEach(event::accept);
        }
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            ModItems.getAllOreChunkItems().forEach(event::accept);
            ModItems.getAllCrushedOreItems().forEach(event::accept);
            boolean packRecipes = DistExecutor.unsafeRunForDist(() -> ClientProcessingMode::usesPackNuggets, () -> () -> false);
            ModItems.getAllProcessingItems(packRecipes).forEach(event::accept);
            event.accept(ModFluids.TITANIUM.bucket().get());
            event.accept(ModFluids.THORIUM.bucket().get());
            event.accept(ModFluids.MOLYBDENUM.bucket().get());
        }
    }

}
