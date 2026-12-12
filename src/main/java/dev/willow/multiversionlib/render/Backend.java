package dev.willow.multiversionlib.render;

import java.lang.reflect.InvocationTargetException;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.function.BiConsumer;

interface Backend {
    interface Handle { void close(); }

    interface Draw {
        void draw(Renderer.Pipeline pipeline, Renderer.Mesh mesh, Map<String, float[]> uniforms,
                  Map<String, Renderer.Image> textures);
    }

    String name();
    Handle compile(Renderer.PipelineSpec spec);
    Handle mesh(ByteBuffer vertices, ByteBuffer indices);
    Handle image(int width, int height, ByteBuffer pixels, boolean target, boolean depth);
    void pass(Renderer.Image target, Renderer.Clear clear, BiConsumer<Boolean, Draw> commands);

    default boolean supportsSceneColorCapture() { return false; }
    default boolean captureSceneColor(Renderer.Image target) { return false; }

    default boolean supportsSceneDepthCapture() { return false; }
    default Handle depthSnapshot(int width, int height) { throw new UnsupportedOperationException("Scene depth capture unavailable"); }
    default boolean captureSceneDepth(Renderer.Image target) { return false; }

    static Backend open() {
        try {
            Class<?> adapter = Class.forName("dev.willow.multiversionlib.render.NativeBackend");
            return (Backend) adapter.getConstructor().newInstance();
        } catch (ClassNotFoundException legacyTarget) {
            return new OpenGlBackend();
        } catch (InvocationTargetException error) {
            if (error.getCause() instanceof RuntimeException) throw (RuntimeException) error.getCause();
            throw new IllegalStateException("Could not initialize Minecraft's GPU backend", error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not load Minecraft's GPU backend", error);
        }
    }
}
