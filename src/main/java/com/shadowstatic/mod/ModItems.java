package com.shadowstatic.mod;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ShadowStaticMod.MODID);

    public static final RegistryObject<Item> TV_REMOTE = ITEMS.register("tv_remote",
            () -> new TvRemoteItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final RegistryObject<Item> VOID_MIRROR = ITEMS.register("void_mirror",
            () -> new VoidMirrorItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final RegistryObject<Item> TV_ACCESS_KEY = ITEMS.register("tv_access_key",
            () -> new GeoSimpleItem("tv_access_key", new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> LORE_CHIP = ITEMS.register("lore_chip",
            () -> new Item(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)));
}
