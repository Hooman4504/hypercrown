package com.hooman.wintersmp.client;

import com.hooman.wintersmp.WinterSmp;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The original files include a non-square render and two opaque, white-backed sprites.
 * Sample them directly, outside the item atlas. Only the mesh follows the artwork's outer
 * contour. The original pixels, including light highlights inside the gems, stay untouched.
 */
final class DivineGemRenderer extends BlockEntityWithoutLevelRenderer {
    private static DivineGemRenderer renderer;
    private ResourceManager resources;

    private DivineGemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());
    }

    static DivineGemRenderer get() {
        if (renderer == null) renderer = new DivineGemRenderer();
        return renderer;
    }

    private record Strip(int left, int right, int top, int bottom) {}

    private static boolean background(int rgba, boolean dark) {
        if (rgba >>> 24 == 0) return true;
        if (!dark) return (rgba & 0xffffff) == 0xffffff;
        return (rgba & 255) < 32 && ((rgba >> 8) & 255) < 32 && ((rgba >> 16) & 255) < 32;
    }

    private record Mesh(int width, int height, List<Strip> strips) {}
    private final Map<ResourceLocation, Mesh> models = new HashMap<>();

    private Mesh outline(ResourceLocation texture) {
        try (var source = resources.open(texture); NativeImage image = NativeImage.read(source)) {
            int w = image.getWidth(), h = image.getHeight();
            if (image.getPixelRGBA(0,0) >>> 24 == 0)
                return new Mesh(w,h,List.of(new Strip(0,w,0,h)));
            boolean dark = (image.getPixelRGBA(0,0) & 255) < 32;
            List<Strip> result = new ArrayList<>();
            for (int y=0; y<h; y++) {
                int x0=0, x1=w;
                while (x0<x1 && background(image.getPixelRGBA(x0,y),dark)) x0++;
                if (x0==x1) continue;
                while (x1>x0 && background(image.getPixelRGBA(x1-1,y),dark)) x1--;
                int top=y;
                if (!result.isEmpty()) {
                    Strip last=result.getLast();
                    if (last.left==x0 && last.right==x1 && last.bottom==y) top=result.removeLast().top;
                }
                result.add(new Strip(x0,x1,top,y+1));
            }
            return new Mesh(w,h,result);
        } catch (IOException error) {
            WinterSmp.LOGGER.warn("Could not read gem {}",texture,error);
            return new Mesh(1,1,List.of(new Strip(0,1,0,1)));
        }
    }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext display, PoseStack pose, MultiBufferSource buffers,
                                       int light, int overlay) {
        if (resources != Minecraft.getInstance().getResourceManager()) {
            resources = Minecraft.getInstance().getResourceManager();
            models.clear();
        }
        String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        ResourceLocation file = WinterSmp.id("textures/divine/gems/" + name + ".png");
        Mesh mesh = models.computeIfAbsent(file,this::outline);
        var vertex = buffers.getBuffer(RenderType.entityTranslucentEmissive(file));
        for (Strip strip : mesh.strips) {
            point(vertex,pose,mesh,strip.left,strip.top);
            point(vertex,pose,mesh,strip.left,strip.bottom);
            point(vertex,pose,mesh,strip.right,strip.bottom);
            point(vertex,pose,mesh,strip.right,strip.top);
        }
    }

    private static void point(VertexConsumer out,PoseStack pose,Mesh mesh,int x,int y) {
        float scale = 1f/Math.max(mesh.width,mesh.height);
        out.addVertex(pose.last().pose(),.5f+(x-mesh.width*.5f)*scale,.5f-(y-mesh.height*.5f)*scale,.5f)
                .setColor(-1).setUv(x/(float)mesh.width,y/(float)mesh.height)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(),0,0,1);
    }
}
