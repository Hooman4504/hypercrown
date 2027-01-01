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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Preserve the original gold artwork, cutting only the outer white margin from its two faces. */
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

    private static boolean background(int rgba) {
        return rgba >>> 24 == 0 || (rgba & 0xffffff) == 0xffffff;
    }

    private record Edge(int x,int y,int dx,int dy) {}
    private record Mesh(List<Strip> strips,List<Edge> edges) {}
    private static final ResourceLocation GOLD=WinterSmp.id("textures/divine/gems/divinitas.png");
    private Mesh goldMesh, redMesh;
    // The supplied 250px image is a 22 by 22 pixel sprite with three cells of margin.
    // Align faces and edges on the same grid so the white backing cannot bleed through.
    private static final int N=22;

    private Mesh outline(ResourceLocation texture) {
        try(var source=resources.open(texture); NativeImage image=NativeImage.read(source)) {
            int w=image.getWidth(),h=image.getHeight();
            boolean[][] solid=new boolean[N+2][N+2];
            var strips=new ArrayList<Strip>();
            var edges=new ArrayList<Edge>();
            for(int y=0;y<N;y++) {
                int left=N,right=-1;
                for(int x=0;x<N;x++) {
                    int pixel=image.getPixelRGBA((2*x+1)*w/(2*N),(2*y+1)*h/(2*N));
                    if(!background(pixel)) {
                        left=Math.min(left,x);
                        right=x;
                    }
                }
                if(right<left) continue;
                java.util.Arrays.fill(solid[y+1],left+1,right+2,true);
                strips.add(new Strip(left,right+1,y,y+1));
            }
            for(int y=1;y<=N;y++) for(int x=1;x<=N;x++) if(solid[y][x]) {
                if(!solid[y][x-1]) edges.add(new Edge(x-1,y-1,-1,0));
                if(!solid[y][x+1]) edges.add(new Edge(x-1,y-1,1,0));
                if(!solid[y-1][x]) edges.add(new Edge(x-1,y-1,0,-1));
                if(!solid[y+1][x]) edges.add(new Edge(x-1,y-1,0,1));
            }
            return new Mesh(strips,edges);
        } catch(IOException e) {
            WinterSmp.LOGGER.warn("Could not read gem {}",texture,e);
            return new Mesh(List.of(new Strip(0,N,0,N)),List.of());
        }
    }

    // The long axis runs along the diagonal. Cut the four ends and the two
    // long shoulders toward a raised table, mirrored on the reverse face.
    private static float depth(int x,int y) {
        int end=Math.min(Math.min(x-3,19-x),Math.min(y-3,19-y));
        float flank=(8-Math.abs(x+y-22))*.7071f;
        return .065f+.004f*Math.clamp(Math.min(end,flank),0f,3f);
    }

    private static void facet(VertexConsumer out,PoseStack pose,int x,int y,int side,int light) {
        float a=depth(x,y),b=depth(x+1,y),c=depth(x,y+1),d=depth(x+1,y+1);
        float nx=(a+c-b-d)*N*.5f,ny=(c+d-a-b)*N*.5f;
        float length=(float)Math.sqrt(nx*nx+ny*ny+1);
        for(int i=0;i<4;i++) {
            float u=(x+(i<2?0:1))/(float)N,v=(y+(i==0||i==3?0:1))/(float)N;
            float h=switch(i){case 0->a; case 1->c; case 2->d; default->b;};
            point(out,pose,u-.5f,.5f-v,side*h,(x+.5f)/N,(y+.5f)/N,light,nx/length,ny/length,side/length);
        }
    }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext display, PoseStack pose, MultiBufferSource buffers,
                                       int light, int overlay) {
        if (resources != Minecraft.getInstance().getResourceManager()) {
            resources = Minecraft.getInstance().getResourceManager();
            goldMesh=redMesh=null;
        }
        boolean red=stack.is(com.hooman.wintersmp.WinterRegistries.ARATIX.get());
        var file=red?WinterSmp.id("textures/divine/gems/aratix.png"):GOLD;
        if(red && redMesh==null) redMesh=outline(file);
        if(!red && goldMesh==null) goldMesh=outline(file);
        Mesh mesh=red?redMesh:goldMesh;
        boolean gui=display==ItemDisplayContext.GUI;
        var out=buffers.getBuffer(gui?RenderType.entityTranslucentEmissive(file):RenderType.entityCutoutNoCull(file));
        int brightness=gui?LightTexture.FULL_BRIGHT:LightTexture.pack(Math.max(13,LightTexture.block(light)),LightTexture.sky(light));
        for(Strip strip:mesh.strips) {
            if(!gui) {
                for(int x=strip.left;x<strip.right;x++) {
                    facet(out,pose,x,strip.top,1,brightness);
                    facet(out,pose,x,strip.top,-1,brightness);
                }
                continue;
            }
            for(int i=0;i<4;i++) {
                float u=(i<2?strip.left:strip.right)/(float)N;
                float v=(i==0||i==3?strip.top:strip.bottom)/(float)N;
                float texU=u+(i<2?1:-1)/250f;
                float texV=v+(i==0||i==3?1:-1)/250f;
                point(out,pose,u-.5f,.5f-v,0,texU,texV,brightness,0,0,1);
            }
        }
        if(gui) return;
        for(Edge e:mesh.edges) {
            float u=(e.x+.5f)/N,v=(e.y+.5f)/N;
            for(int i=0;i<4;i++) {
                float along=(i<2?-1f:1f)/(2*N);
                float x=u-.5f+e.dx/(2f*N)+along*e.dy;
                float y=.5f-v-e.dy/(2f*N)+along*e.dx;
                float z=depth(Math.round((x+.5f)*N),Math.round((.5f-y)*N));
                point(out,pose,x,y,i==0||i==3?z:-z,u,v,brightness,e.dx,-e.dy,0);
            }
        }
    }

    private static void point(VertexConsumer out,PoseStack pose,float x,float y,float z,float u,float v,
                              int light,float nx,float ny,float nz) {
        out.addVertex(pose.last().pose(),.5f+x,.5f+y,.5f+z)
                .setColor(nz==0?0xffb9aba2:-1).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(),nx,ny,nz);
    }
}
