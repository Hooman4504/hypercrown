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

    private record Edge(int x,int y,int dx,int dy) {}
    private record Mesh(int width,int height,List<Strip> strips,List<Edge> edges) {}
    private final Map<ResourceLocation,Mesh> models=new HashMap<>();
    private static final int N=64;

    private Mesh outline(ResourceLocation texture) {
        try(var source=resources.open(texture); NativeImage image=NativeImage.read(source)) {
            int w=image.getWidth(),h=image.getHeight();
            boolean alpha=image.getPixelRGBA(0,0)>>>24==0;
            boolean dark=(image.getPixelRGBA(0,0)&255)<32;
            boolean[][] solid=new boolean[N+2][N+2];
            var strips=new ArrayList<Strip>();
            var edges=new ArrayList<Edge>();
            for(int y=0;y<N;y++) {
                int left=N,right=-1;
                for(int x=0;x<N;x++) {
                    int pixel=image.getPixelRGBA((2*x+1)*w/(2*N),(2*y+1)*h/(2*N));
                    if(alpha ? pixel>>>24>=128 : !background(pixel,dark)) {
                        solid[y+1][x+1]=true;
                        left=Math.min(left,x);
                        right=x;
                    }
                }
                if(!alpha && right>=left) java.util.Arrays.fill(solid[y+1],left+1,right+2,true);
            }
            // Keep full resolution on the two faces. Use sampled texels to wrap the perimeter.
            if(alpha) strips.add(new Strip(0,w,0,h));
            else for(int y=0;y<h;y++) {
                int l=0,r=w;
                while(l<r && background(image.getPixelRGBA(l,y),dark)) l++;
                while(r>l && background(image.getPixelRGBA(r-1,y),dark)) r--;
                if(l==r) continue;
                int top=y;
                if(!strips.isEmpty()) {
                    var prev=strips.getLast();
                    if(prev.left==l && prev.right==r && prev.bottom==y) top=strips.removeLast().top;
                }
                strips.add(new Strip(l,r,top,y+1));
            }
            for(int y=1;y<=N;y++) for(int x=1;x<=N;x++) if(solid[y][x]) {
                if(!solid[y][x-1]) edges.add(new Edge(x-1,y-1,-1,0));
                if(!solid[y][x+1]) edges.add(new Edge(x-1,y-1,1,0));
                if(!solid[y-1][x]) edges.add(new Edge(x-1,y-1,0,-1));
                if(!solid[y+1][x]) edges.add(new Edge(x-1,y-1,0,1));
            }
            return new Mesh(w,h,strips,edges);
        } catch(IOException e) {
            WinterSmp.LOGGER.warn("Could not read gem {}",texture,e);
            return new Mesh(1,1,List.of(new Strip(0,1,0,1)),List.of());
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
        boolean gui=display==ItemDisplayContext.GUI;
        var out=buffers.getBuffer(gui?RenderType.entityTranslucentEmissive(file):RenderType.entityCutoutNoCull(file));
        int brightness=gui?LightTexture.FULL_BRIGHT:light;
        float w=mesh.width/(float)Math.max(mesh.width,mesh.height);
        float h=mesh.height/(float)Math.max(mesh.width,mesh.height);
        for(Strip strip:mesh.strips) {
            for(int side=1;side>=(gui?1:-1);side-=2) for(int i=0;i<4;i++) {
                float u=(i<2?strip.left:strip.right)/(float)mesh.width;
                float v=(i==0||i==3?strip.top:strip.bottom)/(float)mesh.height;
                point(out,pose,(u-.5f)*w,(.5f-v)*h,gui?0:side*.0625f,u,v,brightness,0,0,side);
            }
        }
        if(gui) return;
        for(Edge e:mesh.edges) {
            float u=(e.x+.5f)/N,v=(e.y+.5f)/N;
            for(int i=0;i<4;i++) {
                float along=(i<2?-1f:1f)/(2*N);
                float x=u-.5f+e.dx/(2f*N)+along*e.dy;
                float y=.5f-v-e.dy/(2f*N)+along*e.dx;
                point(out,pose,x*w,y*h,i==0||i==3?.0625f:-.0625f,u,v,brightness,e.dx,-e.dy,0);
            }
        }
    }

    private static void point(VertexConsumer out,PoseStack pose,float x,float y,float z,float u,float v,
                              int light,int nx,int ny,int nz) {
        out.addVertex(pose.last().pose(),.5f+x,.5f+y,.5f+z)
                .setColor(nz==0?0xffd5d5d5:-1).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(),nx,ny,nz);
    }
}
