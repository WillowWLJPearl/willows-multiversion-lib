package dev.willow.multiversionlib.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Shared opt-in world lighting entry point. Register light producers once.
 * Version adapters call renderWorld with current camera matrices and loaded-block access.
 */
public final class WorldLighting {
    private static final List<Consumer<Consumer<VolumetricLighting.Light>>> SOURCES=new CopyOnWriteArrayList<>();
    private static VolumetricLighting lighting;
    private static Bloom bloom;
    private static volatile boolean surfaceLighting=true, shadows=true, bloomEnabled=false;
    private static volatile int shadowRadius=8;
    private static boolean truncated;
    private WorldLighting() {}

    /** Producer receives a sink for the current frame's lights; close to unregister. */
    public static AutoCloseable register(Consumer<Consumer<VolumetricLighting.Light>> producer) {
        SOURCES.add(Objects.requireNonNull(producer));
        return () -> SOURCES.remove(producer);
    }
    public static boolean active() { return !SOURCES.isEmpty() || bloomEnabled; }
    public static void configure(boolean surface,boolean castShadows,int radius,boolean enableBloom) {
        if(radius<1 || radius>16) throw new IllegalArgumentException("Shadow radius must be 1..16");
        surfaceLighting=surface; shadows=castShadows; shadowRadius=radius; bloomEnabled=enableBloom;
    }
    /** Read on render thread; true if automatic caster collection dropped some geometry. */
    public static boolean shadowBudgetExceeded() { return truncated; }

    /** Called once per world render pass by the loader/version integration. */
    public static boolean renderWorld(VolumetricLighting.Frame frame,BlockOcclusion.World world) {
        Objects.requireNonNull(frame);
        truncated=false;
        if(!active()) return true;
        List<VolumetricLighting.Light> lights=new ArrayList<>();
        for(Consumer<Consumer<VolumetricLighting.Light>> producer:SOURCES)
            producer.accept(light -> lights.add(Objects.requireNonNull(light)));
        boolean ok=true;
        if(!lights.isEmpty()) {
            if(lighting==null) lighting=new VolumetricLighting();
            final boolean collect=shadows && world!=null;
            final int radius=shadowRadius;
            ok=lighting.renderWithOcclusion(frame,lights,light -> {
                if(!collect) return java.util.Collections.emptyList();
                BlockOcclusion.Result result=BlockOcclusion.collect(light,world,radius);
                truncated|=result.truncated;
                return result.boxes;
            },surfaceLighting);
        }
        if(bloomEnabled) {
            if(bloom==null) bloom=new Bloom();
            ok=bloom.render(frame.width,frame.height,0.75f,0.6f,1f,frame.flipDepthY) && ok;
        }
        return ok;
    }

    /** Release resources on the render thread before GPU context destruction. */
    public static void release() {
        try {
            if(lighting!=null) lighting.close();
        } finally {
            lighting=null;
            try { if(bloom!=null) bloom.close(); }
            finally { bloom=null; }
        }
    }
}
