package dev.willow.multiversionlib.render;

import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Depth-clipped heterogeneous atmospheric extinction and in-scattering. Client render thread. */
public final class VolumetricFog implements AutoCloseable {
    private final Renderer renderer=Renderer.get();
    private Renderer.Pipeline pipeline;
    private Renderer.Mesh triangle;
    private Renderer.Image scene,depth;
    private boolean closed;

    /**
     * density: inverse blocks at the camera; verticalGradient: additional inverse-block
     * density per block downwards; cloudiness [0,1]; color: linear scattering radiance.
     * timeSeconds is a bounded world clock. World-anchored noise is evaluated along each ray.
     */
    public boolean render(VolumetricLighting.Frame frame,float density,float verticalGradient,
                          float cloudiness,float red,float green,float blue,float timeSeconds) {
        if(closed) throw new IllegalStateException("Volumetric fog is closed");
        Objects.requireNonNull(frame);
        renderer.supportsSceneDepthCapture();
        if(!nonnegative(density)||!nonnegative(verticalGradient)||!nonnegative(cloudiness)||cloudiness>1
                ||!nonnegative(red)||!nonnegative(green)||!nonnegative(blue)||!Float.isFinite(timeSeconds))
            throw new IllegalArgumentException("Invalid fog settings");
        if(density==0) return true;
        if(!renderer.supportsSceneDepthCapture()||!renderer.supportsSceneColorCapture())return false;
        if(scene==null||depth==null||scene.width!=frame.width||scene.height!=frame.height) {
            releaseImages();
            scene=renderer.createTarget(frame.width,frame.height,false);
            try { depth=renderer.createDepthSnapshot(frame.width,frame.height); }
            catch(RuntimeException|Error failure) { releaseImages(); throw failure; }
        }
        if(!renderer.captureSceneColor(scene)||!renderer.captureSceneDepth(depth)) return false;
        prepare();
        float[] data=new float[32];
        System.arraycopy(frame.inverse,0,data,0,16);
        data[16]=density; data[17]=verticalGradient; data[18]=cloudiness; data[19]=frame.maxDistance;
        data[20]=red; data[21]=green; data[22]=blue; data[23]=timeSeconds;
        data[24]=(float)(frame.cameraX%4096); data[25]=(float)(frame.cameraY%4096); data[26]=(float)(frame.cameraZ%4096);
        data[27]=frame.quality.samples;
        data[28]=frame.zeroToOne?1:0; data[29]=frame.reversedDepth?1:0; data[30]=frame.flipDepthY?1:0;
        Map<String,Renderer.Image> images=new LinkedHashMap<>();
        images.put("SceneColor",scene); images.put("SceneDepth",depth);
        renderer.renderPass(null,Renderer.Clear.LOAD,pass->pass.draw(pipeline,triangle,
                Collections.singletonMap("FogParams",data),images));
        return true;
    }
    private static boolean nonnegative(float v){return Float.isFinite(v)&&v>=0;}
    private void prepare(){
        if(pipeline!=null)return;
        Renderer.Layout layout=new Renderer.Layout(Collections.singletonMap("Position",Renderer.Attribute.FLOAT2));
        Map<String,Renderer.Filter> samplers=new LinkedHashMap<>();
        samplers.put("SceneColor",Renderer.Filter.NEAREST); samplers.put("SceneDepth",Renderer.Filter.NEAREST);
        Renderer.PipelineSpec spec=new Renderer.PipelineSpec("wml:volumetric_fog",
                new Renderer.Shaders(VolumetricShaders.MODERN_VERTEX,FogShaders.MODERN,
                        VolumetricShaders.LEGACY_VERTEX,FogShaders.LEGACY),
                layout,Renderer.Topology.TRIANGLES,Renderer.Blend.OPAQUE,Renderer.Depth.OFF,false,
                Collections.singletonMap("FogParams",8),samplers);
        ByteBuffer data=Renderer.allocate(24);
        data.putFloat(-1).putFloat(-1).putFloat(3).putFloat(-1).putFloat(-1).putFloat(3).flip();
        Renderer.Mesh mesh=renderer.createMesh(layout,data,null);
        try { pipeline=renderer.createPipeline(spec); triangle=mesh; }
        catch(RuntimeException|Error failure){mesh.close();throw failure;}
    }
    private void releaseImages(){
        try {if(scene!=null)scene.close();}
        finally {scene=null;try {if(depth!=null)depth.close();}finally{depth=null;}}
    }
    @Override public void close(){
        if(closed)return;
        renderer.supportsSceneDepthCapture();closed=true;
        try{releaseImages();}finally{try{if(pipeline!=null)pipeline.close();}finally{if(triangle!=null)triangle.close();}}
    }
}
