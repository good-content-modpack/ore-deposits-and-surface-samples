package com.goodcontent.oredeposits.client;

import com.goodcontent.oredeposits.RealisticOresMod;
import com.goodcontent.oredeposits.ore.ProcessingMode;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Vanilla distributes these actual loaded recipes on join and after recipe reload. */
@Mod.EventBusSubscriber(modid = RealisticOresMod.MOD_ID, value = Dist.CLIENT)
public final class ClientProcessingMode {
    private static boolean packRecipes;
    private ClientProcessingMode() {}

    @SubscribeEvent public static void recipesUpdated(RecipesUpdatedEvent event) {
        var minecraft = Minecraft.getInstance();
        var connection = minecraft.getConnection();
        if (connection == null) return;
        boolean updated = ProcessingMode.usesPackNuggets(event.getRecipeManager(), connection.registryAccess());
        if (packRecipes == updated) return;
        packRecipes = updated;
        if (minecraft.player == null) return;
        // Recipes are not among vanilla's cached creative-tab parameters. Rebuild
        // the affected inputs/search if the normal flag/permission cache hits.
        var features = connection.enabledFeatures();
        boolean operator = minecraft.player.canUseGameMasterBlocks();
        var lookups = connection.registryAccess();
        if (!CreativeModeTabs.tryRebuildTabContents(features, operator, lookups)) {
            var params = new CreativeModeTab.ItemDisplayParameters(features, operator, lookups);
            var ingredients = BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.INGREDIENTS);
            if (ingredients != null) ingredients.buildContents(params);
            for (var tab : CreativeModeTabs.allTabs()) {
                if (tab.getType() == CreativeModeTab.Type.SEARCH) tab.buildContents(params);
            }
        }
    }

    @SubscribeEvent public static void disconnected(ClientPlayerNetworkEvent.LoggingOut event) {
        packRecipes = false;
    }

    public static boolean usesPackNuggets() {
        return packRecipes && Minecraft.getInstance().getConnection() != null;
    }
}
