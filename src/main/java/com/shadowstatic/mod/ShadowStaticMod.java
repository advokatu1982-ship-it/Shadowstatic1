package com.shadowstatic.mod;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import software.bernie.geckolib.GeckoLib;

@Mod(ShadowStaticMod.MODID)
public class ShadowStaticMod {
    public static final String MODID = "shadowstatic";
    public static final ResourceKey<Level> TV_VOID_DIM = ResourceKey.create(
            Registries.DIMENSION, new ResourceLocation(MODID, "tv_void"));

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<Item> STATIC_EGG = ModItems.ITEMS.register("wandering_static_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.WANDERING_STATIC, 0x1A1A24, 0x9B30FF, new Item.Properties()));

    public static final RegistryObject<Item> GUARDIAN_EGG = ModItems.ITEMS.register("tv_guardian_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.TV_GUARDIAN, 0x0D0D12, 0x6A0DAD, new Item.Properties()));

    public static final RegistryObject<CreativeModeTab> MAIN_TAB = TABS.register("main", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.shadowstatic"))
                    .icon(() -> new ItemStack(ModItems.TV_REMOTE.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.TV_REMOTE.get());
                        output.accept(ModItems.VOID_MIRROR.get());
                        output.accept(ModItems.TV_ACCESS_KEY.get());
                        output.accept(ModItems.LORE_CHIP.get());
                        output.accept(ModBlocks.EMBEDDED_MONITOR_ITEM.get());
                        output.accept(ModBlocks.VOID_TERMINAL_ITEM.get());
                        output.accept(ModBlocks.COMMAND_LECTERN_ITEM.get());
                        output.accept(ModBlocks.FLICKERING_TV_ITEM.get());
                        output.accept(ModBlocks.MEGA_SCREEN_ITEM.get());
                        output.accept(STATIC_EGG.get());
                        output.accept(GUARDIAN_EGG.get());
                    }).build());

    public ShadowStaticMod() {
        GeckoLib.initialize();
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        TABS.register(modBus);

        modBus.addListener(ModEntities::onRegisterAttributes);
        MinecraftForge.EVENT_BUS.register(new VoidTeleporterHandler());
        MinecraftForge.EVENT_BUS.register(new VoidSpawnerHandler());
        MinecraftForge.EVENT_BUS.register(new VoidOutpostGenerator());
        MinecraftForge.EVENT_BUS.register(new TvBaseBuilder());
        MinecraftForge.EVENT_BUS.register(new MonsterChatHandler());
        MinecraftForge.EVENT_BUS.register(new StaticSimulationHandler());
        MinecraftForge.EVENT_BUS.register(new StaticAiBrain());

        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            modBus.addListener(ClientVoidEffects::onRegisterDimEffects);
            modBus.addListener(ClientVoidEffects::onRegisterOverlays);
            modBus.addListener(ShadowStaticMod::onRegisterRenderers);
            MinecraftForge.EVENT_BUS.register(new ClientVoidEffects());
        });
    }

    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.WANDERING_STATIC.get(), WanderingStaticRenderer::new);
        event.registerEntityRenderer(ModEntities.TV_GUARDIAN.get(), TvGuardianRenderer::new);
    }
}
