package com.shadowstatic.mod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ShadowStaticMod.MODID);

    public static final RegistryObject<EntityType<WanderingStaticEntity>> WANDERING_STATIC =
            ENTITIES.register("wandering_static", () -> EntityType.Builder.of(WanderingStaticEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.95f)
                    .build(new ResourceLocation(ShadowStaticMod.MODID, "wandering_static").toString()));

    public static final RegistryObject<EntityType<TvGuardianEntity>> TV_GUARDIAN =
            ENTITIES.register("tv_guardian", () -> EntityType.Builder.of(TvGuardianEntity::new, MobCategory.MONSTER)
                    .sized(1.4f, 2.9f)
                    .build(new ResourceLocation(ShadowStaticMod.MODID, "tv_guardian").toString()));

    public static void onRegisterAttributes(EntityAttributeCreationEvent event) {
        event.put(WANDERING_STATIC.get(), WanderingStaticEntity.createAttributes().build());
        event.put(TV_GUARDIAN.get(), TvGuardianEntity.createAttributes().build());
    }
}
