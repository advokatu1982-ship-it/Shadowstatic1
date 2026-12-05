package com.shadowstatic.mod;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class WanderingStaticRenderer extends GeoEntityRenderer<WanderingStaticEntity> {

    public WanderingStaticRenderer(EntityRendererProvider.Context context) {
        super(context, new WanderingStaticModel());
        this.shadowRadius = 0.5f;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    protected float getDeathMaxRotation(WanderingStaticEntity animatable) {
        return 0.0F;
    }
}
