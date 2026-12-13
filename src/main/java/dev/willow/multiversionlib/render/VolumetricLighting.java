package dev.willow.multiversionlib.render;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Opt-in, depth-aware single-scattering point and spot lights.
 * Client render thread only. No loader or Minecraft classes are required by this API.
 * Invoke after world rendering and before the hand/HUD, outside any active render pass.
 */
public final class VolumetricLighting implements AutoCloseable {
    private final Renderer renderer;
    private Renderer.Pipeline pipeline, surfacePipeline;
    private Renderer.Mesh triangle;
    private Renderer.Image depth, color;
    private boolean closed;

    public VolumetricLighting() { renderer = Renderer.get(); }

    public enum Quality {
        LOW(8), MEDIUM(16), HIGH(32), ULTRA(64);
        final int samples;
        Quality(int samples) { this.samples = samples; }
    }

    /** Coordinates must be world-space, in blocks. Color is linear RGB. */
    public static final class Light {
        final double x, y, z;
        final float radius, red, green, blue, intensity, density;
        final float dx, dy, dz, inner, outer;

        private Light(double x, double y, double z, float radius,
                      float red, float green, float blue, float intensity, float density,
                      float dx, float dy, float dz, float inner, float outer) {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || !Float.isFinite(radius) || radius <= 0
                    || !nonnegative(red) || !nonnegative(green) || !nonnegative(blue)
                    || !nonnegative(intensity) || !nonnegative(density)) {
                throw new IllegalArgumentException("Invalid volumetric light");
            }
            this.x=x; this.y=y; this.z=z; this.radius=radius;
            this.red=red; this.green=green; this.blue=blue;
            this.intensity=intensity; this.density=density;
            this.dx=dx; this.dy=dy; this.dz=dz; this.inner=inner; this.outer=outer;
        }

        public static Light point(double x, double y, double z, float radius,
                                  float red, float green, float blue, float intensity, float density) {
            return new Light(x,y,z,radius,red,green,blue,intensity,density,0,0,0,-1,-2);
        }

        /** Cone half angles are in degrees; direction points away from the light. */
        public static Light spot(double x, double y, double z, float radius,
                                 float red, float green, float blue, float intensity, float density,
                                 float dx, float dy, float dz, float innerDegrees, float outerDegrees) {
            double length = Math.sqrt((double)dx*dx + (double)dy*dy + (double)dz*dz);
            if (!Double.isFinite(length) || length == 0 || !Float.isFinite(innerDegrees)
                    || !Float.isFinite(outerDegrees) || innerDegrees < 0
                    || outerDegrees <= innerDegrees || outerDegrees >= 90) {
                throw new IllegalArgumentException("Invalid spotlight cone");
            }
            float inner = (float)Math.cos(Math.toRadians(innerDegrees));
            float outer = (float)Math.cos(Math.toRadians(outerDegrees));
            if (inner <= outer) throw new IllegalArgumentException("Spotlight cone angles are too close");
            return new Light(x,y,z,radius,red,green,blue,intensity,density,
                    (float)(dx/length),(float)(dy/length),(float)(dz/length),inner,outer);
        }

        private static boolean nonnegative(float v) { return Float.isFinite(v) && v >= 0; }
    }

    /** Opaque world-space box used to cast a shadow. Coordinates are in blocks. */
    public static final class Occluder {
        final double minX,minY,minZ,maxX,maxY,maxZ;
        public Occluder(double minX,double minY,double minZ,double maxX,double maxY,double maxZ) {
            if (!Double.isFinite(minX) || !Double.isFinite(minY) || !Double.isFinite(minZ)
                    || !Double.isFinite(maxX) || !Double.isFinite(maxY) || !Double.isFinite(maxZ)
                    || !(minX<maxX && minY<maxY && minZ<maxZ)) {
                throw new IllegalArgumentException("Invalid shadow occluder bounds");
            }
            this.minX=minX; this.minY=minY; this.minZ=minZ;
            this.maxX=maxX; this.maxY=maxY; this.maxZ=maxZ;
        }
    }

    /** Supply a separate set of shadow casters for each light. */
    @FunctionalInterface
    public interface OcclusionSource {
        Iterable<Occluder> forLight(Light light);
    }

    /** At most this many relevant occluders may be supplied per light. */
    public static final int MAX_OCCLUDERS = 16;

    /**
     * Camera information from the exact world pass whose depth will be copied.
     * inverseViewProjection is a column-major inverse of projection * camera rotation,
     * with camera translation removed (camera-relative world axes). Perspective only.
     * zeroToOne describes NDC Z; reversedDepth describes window depth; flipDepthY
     * describes whether the depth texture's Y axis is opposite the clip-space Y axis.
     */
    public static final class Frame {
        final int width, height;
        final double cameraX, cameraY, cameraZ;
        final float[] inverse;
        final boolean zeroToOne, reversedDepth, flipDepthY;
        final float maxDistance;
        final Quality quality;

        /** Build a frame from Minecraft camera yaw/pitch and its exact perspective projection. */
        public static Frame fromCamera(int width,int height,double x,double y,double z,
                                       float yaw,float pitch,float[] projection,
                                       boolean zeroToOne,boolean reversedDepth,boolean flipDepthY,
                                       float maxDistance,Quality quality) {
            Objects.requireNonNull(projection);
            if(projection.length!=16 || !Float.isFinite(yaw) || !Float.isFinite(pitch))
                throw new IllegalArgumentException("Invalid camera projection or angles");
            double a=Math.toRadians(yaw), b=Math.toRadians(pitch);
            float sy=(float)Math.sin(a),cy=(float)Math.cos(a),sp=(float)Math.sin(b),cp=(float)Math.cos(b);
            // Inverse view rotation: right, up, backward, matching the game's camera axes.
            float[] camera={-cy,0,-sy,0, -sy*sp,cp,cy*sp,0, sy*cp,sp,-cy*cp,0, 0,0,0,1};
            float[] inv=CameraMatrices.inverse(projection);
            if(inv==null) throw new IllegalArgumentException("Singular camera projection");
            return new Frame(width,height,x,y,z,CameraMatrices.multiply(camera,inv),
                    zeroToOne,reversedDepth,flipDepthY,maxDistance,quality);
        }

        public Frame(int width, int height, double cameraX, double cameraY, double cameraZ,
                     float[] inverseViewProjection, boolean zeroToOne, boolean reversedDepth,
                     boolean flipDepthY, float maxDistance, Quality quality) {
            if (width <= 0 || height <= 0 || !Double.isFinite(cameraX)
                    || !Double.isFinite(cameraY) || !Double.isFinite(cameraZ)
                    || !Float.isFinite(maxDistance) || maxDistance <= 0
                    || inverseViewProjection == null || inverseViewProjection.length != 16) {
                throw new IllegalArgumentException("Invalid volumetric frame");
            }
            for (float v : inverseViewProjection)
                if (!Float.isFinite(v)) throw new IllegalArgumentException("Non-finite camera matrix");
            this.width=width; this.height=height; this.cameraX=cameraX; this.cameraY=cameraY; this.cameraZ=cameraZ;
            this.inverse=inverseViewProjection.clone();
            this.zeroToOne=zeroToOne; this.reversedDepth=reversedDepth; this.flipDepthY=flipDepthY;
            this.maxDistance=maxDistance; this.quality=Objects.requireNonNull(quality);
        }
    }

    /**
     * Draw lights into the game framebuffer. Returns false if scene depth cannot be captured.
     * Empty, zero-density and out-of-range lights cost no GPU draw. Light lists are not retained.
     * This overload only adds volumetric scattering, without shadow casters.
     */
    public boolean render(Frame frame, Iterable<Light> lights) {
        return render(frame, lights, Collections.emptyList(), false);
    }

    /**
     * Render optional diffuse surface lighting and volumetric shadows together.
     * Occluders must be supplied by the caller, e.g. block collision/render bounds.
     * If surface lighting is enabled, both scene color and depth must be capturable.
     * A light with density zero can still illuminate surfaces.
     */
    public boolean render(Frame frame, Iterable<Light> lights, Iterable<Occluder> occluders,
                          boolean surfaceLighting) {
        List<Occluder> boxes = new ArrayList<>();
        for (Occluder box : Objects.requireNonNull(occluders)) boxes.add(Objects.requireNonNull(box));
        return renderWithOcclusion(frame,lights,light -> boxes,surfaceLighting);
    }

    /** Query shadow casters independently for each visible, active light. */
    public boolean renderWithOcclusion(Frame frame, Iterable<Light> lights, OcclusionSource occlusion,
                                       boolean surfaceLighting) {
        if (closed) throw new IllegalStateException("Volumetric lighting is closed");
        Objects.requireNonNull(occlusion);
        Objects.requireNonNull(frame);
        Objects.requireNonNull(lights);
        // Also checks render-thread ownership and that no pass is active.
        if (!renderer.supportsSceneDepthCapture()) return false;
        if (surfaceLighting && !renderer.supportsSceneColorCapture()) return false;
        List<float[]> draws = new ArrayList<>();
        for (Light light : lights) {
            Objects.requireNonNull(light);
            if (light.intensity == 0 || (!surfaceLighting && light.density == 0) ||
                    (light.red == 0 && light.green == 0 && light.blue == 0)) continue;
            double x=light.x-frame.cameraX, y=light.y-frame.cameraY, z=light.z-frame.cameraZ;
            double range = (double)frame.maxDistance + light.radius;
            if (x*x+y*y+z*z > range*range) continue;
            if (!Float.isFinite((float)x) || !Float.isFinite((float)y) || !Float.isFinite((float)z)) continue;
            float[] data = new float[168];
            System.arraycopy(frame.inverse,0,data,0,16);
            data[16]=(float)x; data[17]=(float)y; data[18]=(float)z; data[19]=light.radius;
            data[20]=light.red; data[21]=light.green; data[22]=light.blue; data[23]=light.intensity;
            data[24]=light.dx; data[25]=light.dy; data[26]=light.dz; data[27]=light.outer;
            data[28]=light.density; data[29]=light.inner; data[30]=frame.quality.samples; data[31]=frame.maxDistance;
            data[32]=frame.zeroToOne?1:0; data[33]=frame.reversedDepth?1:0; data[34]=frame.flipDepthY?1:0;
            data[35]=0;
            data[36]=1f/frame.width; data[37]=1f/frame.height;
            int n=0;
            for (Occluder box : Objects.requireNonNull(occlusion.forLight(light))) {
                Objects.requireNonNull(box);
                double bx=Math.max(box.minX,Math.min(light.x,box.maxX))-light.x;
                double by=Math.max(box.minY,Math.min(light.y,box.maxY))-light.y;
                double bz=Math.max(box.minZ,Math.min(light.z,box.maxZ))-light.z;
                if (bx*bx+by*by+bz*bz > (double)light.radius*light.radius) continue;
                if (n==MAX_OCCLUDERS) throw new IllegalArgumentException("Too many shadow occluders intersect a light; maximum is "+MAX_OCCLUDERS);
                int offset=40+n*8;
                double radius=light.radius;
                // Clip boxes to a light's bounding cube to keep shader coordinates finite.
                data[offset]=(float)(Math.max(box.minX,light.x-radius)-frame.cameraX);
                data[offset+1]=(float)(Math.max(box.minY,light.y-radius)-frame.cameraY);
                data[offset+2]=(float)(Math.max(box.minZ,light.z-radius)-frame.cameraZ);
                data[offset+4]=(float)(Math.min(box.maxX,light.x+radius)-frame.cameraX);
                data[offset+5]=(float)(Math.min(box.maxY,light.y+radius)-frame.cameraY);
                data[offset+6]=(float)(Math.min(box.maxZ,light.z+radius)-frame.cameraZ);
                n++;
            }
            data[35]=n;
            draws.add(data);
        }
        if (draws.isEmpty()) return true;
        if (depth == null || depth.width != frame.width || depth.height != frame.height) {
            if (depth != null) { depth.close(); depth=null; }
            depth=renderer.createDepthSnapshot(frame.width,frame.height);
        }
        if (!renderer.captureSceneDepth(depth)) return false;
        if (surfaceLighting) {
            if (color == null || color.width != frame.width || color.height != frame.height) {
                if (color != null) { color.close(); color=null; }
                color=renderer.createTarget(frame.width,frame.height,false);
            }
            if (!renderer.captureSceneColor(color)) return false;
        }
        prepare();
        if (surfaceLighting && surfacePipeline == null) prepareSurface();
        renderer.renderPass(null,Renderer.Clear.LOAD,pass -> {
            for (float[] data : draws) {
                if (surfaceLighting) {
                    java.util.Map<String, Renderer.Image> images = new java.util.LinkedHashMap<>();
                    images.put("SceneDepth",depth);
                    images.put("SceneColor",color);
                    pass.draw(surfacePipeline,triangle,Collections.singletonMap("Lighting",data),images);
                }
                if (data[28]==0) continue;
                pass.draw(pipeline,triangle,Collections.singletonMap("Lighting",data),
                        Collections.singletonMap("SceneDepth",depth));
            }
        });
        return true;
    }

    private void prepare() {
        if (pipeline != null) return;
        Renderer.Layout layout = new Renderer.Layout(Collections.singletonMap("Position",Renderer.Attribute.FLOAT2));
        Renderer.PipelineSpec spec = new Renderer.PipelineSpec("wml:volumetric_lighting",
                new Renderer.Shaders(VolumetricShaders.MODERN_VERTEX,VolumetricShaders.MODERN_FRAGMENT,
                        VolumetricShaders.LEGACY_VERTEX,VolumetricShaders.LEGACY_FRAGMENT),
                layout,Renderer.Topology.TRIANGLES,Renderer.Blend.ADDITIVE,Renderer.Depth.OFF,false,
                Collections.singletonMap("Lighting",42),Collections.singletonMap("SceneDepth",Renderer.Filter.NEAREST));
        ByteBuffer vertices = Renderer.allocate(6*Float.BYTES);
        vertices.putFloat(-1).putFloat(-1).putFloat(3).putFloat(-1).putFloat(-1).putFloat(3);
        vertices.flip();
        Renderer.Mesh mesh = renderer.createMesh(layout,vertices,null);
        try {
            pipeline=renderer.createPipeline(spec);
            triangle=mesh;
        } catch (RuntimeException | Error failure) {
            mesh.close();
            throw failure;
        }
    }

    private void prepareSurface() {
        Renderer.Layout layout = new Renderer.Layout(Collections.singletonMap("Position",Renderer.Attribute.FLOAT2));
        java.util.Map<String,Renderer.Filter> samplers=new java.util.LinkedHashMap<>();
        samplers.put("SceneDepth",Renderer.Filter.NEAREST);
        samplers.put("SceneColor",Renderer.Filter.NEAREST);
        surfacePipeline=renderer.createPipeline(new Renderer.PipelineSpec("wml:surface_lighting",
                new Renderer.Shaders(VolumetricShaders.MODERN_VERTEX,VolumetricShaders.MODERN_SURFACE,
                        VolumetricShaders.LEGACY_VERTEX,VolumetricShaders.LEGACY_SURFACE),
                layout,Renderer.Topology.TRIANGLES,Renderer.Blend.ADDITIVE,Renderer.Depth.OFF,false,
                Collections.singletonMap("Lighting",42),samplers));
    }

    @Override public void close() {
        if (closed) return;
        renderer.supportsSceneDepthCapture(); // verify render-thread ownership
        closed=true;
        try {
            if (depth != null) depth.close();
        } finally {
            try { if (color != null) color.close(); }
            finally {
                try { if (surfacePipeline != null) surfacePipeline.close(); }
                finally {
                    try { if (pipeline != null) pipeline.close(); }
                    finally { if (triangle != null) triangle.close(); }
                }
            }
        }
    }
}
