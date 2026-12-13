package dev.willow.multiversionlib.render;

import java.nio.ByteBuffer;
import java.util.Collections;

/**
 * Opt-in LDR bloom and emissive compositing. Render on the client thread after
 * world lighting and before the hand/HUD. Uses only WML-owned GPU resources.
 */
public final class Bloom implements AutoCloseable {
    private final Renderer renderer=Renderer.get();
    private Renderer.Mesh triangle;
    private Renderer.Pipeline opaque, additive;
    private Renderer.Image scene, a, b;
    private boolean closed;

    /**
     * Capture scene color and bloom pixels above threshold. No effect if capture
     * is unavailable. threshold is in [0,1], strength is nonnegative, radius is
     * in half-resolution pixels. flipY describes texture vs clip orientation.
     */
    public boolean render(int width,int height,float threshold,float strength,float radius,boolean flipY) {
        check(width,height,threshold,strength,radius);
        if(strength==0) return true;
        if(!renderer.supportsSceneColorCapture()) return false;
        if(scene==null || scene.width!=width || scene.height!=height) {
            if(scene!=null) { scene.close(); scene=null; }
            scene=renderer.createTarget(width,height,false);
        }
        if(!renderer.captureSceneColor(scene)) return false;
        apply(scene,width,height,threshold,strength,radius,flipY,false);
        return true;
    }

    /**
     * Composite an independently rendered, black-background emissive texture
     * and bloom it. The caller owns the texture and is responsible for masking
     * invisible geometry (using scene depth or another appropriate technique).
     * Use a zero emission strength for bloom alone.
     */
    public void renderEmissive(Renderer.Image emission,int width,int height,float emissionStrength,
                               float bloomStrength,float radius,boolean flipY) {
        check(width,height,0,bloomStrength,radius);
        if(emission==null || emission.depth && !emission.target ||
                emission.width!=width || emission.height!=height ||
                !Float.isFinite(emissionStrength) || emissionStrength<0)
            throw new IllegalArgumentException("Invalid emissive texture or strength");
        emission.verify(renderer);
        if(emissionStrength>0) {
            prepare();
            draw(null,emission,additive,3,0,emissionStrength,0,0,flipY);
        }
        if(bloomStrength>0) apply(emission,width,height,0,bloomStrength,radius,flipY,true);
    }

    private void check(int width,int height,float threshold,float strength,float radius) {
        if(closed) throw new IllegalStateException("Bloom is closed");
        renderer.supportsSceneColorCapture(); // checks render thread and idle state
        if(width<1 || height<1 || !Float.isFinite(threshold) || threshold<0 || threshold>1
                || !Float.isFinite(strength) || strength<0 || !Float.isFinite(radius) || radius<0 || radius>32)
            throw new IllegalArgumentException("Invalid bloom parameters");
    }

    private void apply(Renderer.Image source,int width,int height,float threshold,float strength,
                       float radius,boolean flipY,boolean emission) {
        prepare();
        int w=width/2+width%2,h=height/2+height%2;
        if(a==null || b==null || a.width!=w || a.height!=h) {
            if(a!=null) { a.close(); a=null; }
            if(b!=null) { b.close(); b=null; }
            a=renderer.createTarget(w,h,false);
            b=renderer.createTarget(w,h,false);
        }
        draw(a,source,opaque,emission?3:0,threshold,1,0,0,flipY);
        draw(b,a,opaque,1,0,1,radius/w,0,flipY);
        draw(a,b,opaque,1,0,1,0,radius/h,flipY);
        draw(null,a,additive,3,0,strength,0,0,flipY);
    }

    private void draw(Renderer.Image target,Renderer.Image source,Renderer.Pipeline pipeline,
                      int mode,float threshold,float strength,float dx,float dy,boolean flipY) {
        float[] data={mode,threshold,strength,flipY?1:0,dx,dy,0,0};
        renderer.renderPass(target,Renderer.Clear.LOAD,pass -> pass.draw(pipeline,triangle,
                Collections.singletonMap("BloomParams",data),Collections.singletonMap("InputImage",source)));
    }

    private void prepare() {
        if(triangle!=null) return;
        Renderer.Layout layout=new Renderer.Layout(Collections.singletonMap("Position",Renderer.Attribute.FLOAT2));
        ByteBuffer vertices=Renderer.allocate(24);
        vertices.putFloat(-1).putFloat(-1).putFloat(3).putFloat(-1).putFloat(-1).putFloat(3).flip();
        Renderer.Mesh mesh=renderer.createMesh(layout,vertices,null);
        try {
            opaque=renderer.createPipeline(spec(layout,"wml:bloom_filter",Renderer.Blend.OPAQUE));
            additive=renderer.createPipeline(spec(layout,"wml:bloom_composite",Renderer.Blend.ADDITIVE));
            triangle=mesh;
        } catch(RuntimeException | Error failure) {
            if(opaque!=null) { opaque.close(); opaque=null; }
            mesh.close();
            throw failure;
        }
    }

    private static Renderer.PipelineSpec spec(Renderer.Layout layout,String id,Renderer.Blend blend) {
        return new Renderer.PipelineSpec(id,new Renderer.Shaders(VolumetricShaders.MODERN_VERTEX,
                BloomShaders.MODERN,VolumetricShaders.LEGACY_VERTEX,BloomShaders.LEGACY),
                layout,Renderer.Topology.TRIANGLES,blend,Renderer.Depth.OFF,false,
                Collections.singletonMap("BloomParams",2),Collections.singletonMap("InputImage",Renderer.Filter.LINEAR));
    }

    @Override public void close() {
        if(closed) return;
        renderer.supportsSceneColorCapture();
        closed=true;
        Renderer.Resource[] resources={scene,a,b,opaque,additive,triangle};
        RuntimeException failure=null;
        for(Renderer.Resource resource:resources) if(resource!=null) {
            try { resource.close(); } catch(RuntimeException e) {
                if(failure==null) failure=e; else failure.addSuppressed(e);
            }
        }
        if(failure!=null) throw failure;
    }
}
