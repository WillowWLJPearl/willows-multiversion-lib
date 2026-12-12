package dev.willow.multiversionlib.render;

import java.util.Collections;
import java.util.logging.Logger;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_TEXTURE_3D;
import static org.lwjgl.opengl.GL13.*;
import static org.lwjgl.opengl.GL14.GL_COLOR_SUM;
import static org.lwjgl.opengl.GL20.*;

/** Adapts compatible 1.7.10 client-array draws without changing the Tessellator API. */
public final class LegacyTessellator {
    private static final Logger LOG = Logger.getLogger("willowsmultiversionlib");
    private static final String VERTEX = "#version 120\n"
            + "void main() { gl_Position = ftransform(); gl_FrontColor = gl_Color; gl_BackColor = gl_Color;\n"
            + "#ifdef TEXTURED\n gl_TexCoord[0] = gl_TextureMatrix[0] * gl_MultiTexCoord0;\n#endif\n}";
    private static final String FRAGMENT = "#version 120\n"
            + "#ifdef TEXTURED\n uniform sampler2D Diffuse;\n#endif\n"
            + "void main() { gl_FragColor = gl_Color;\n"
            + "#ifdef TEXTURED\n gl_FragColor *= texture2DProj(Diffuse, gl_TexCoord[0]);\n#endif\n}";
    private static final OpenGlBackend.Program[] PROGRAMS = new OpenGlBackend.Program[2];
    private static boolean failed;

    private LegacyTessellator() {}

    public static void drawArrays(int mode, int first, int count) {
        int type = failed ? -1 : drawType();
        if (type < 0) {
            glDrawArrays(mode, first, count);
            return;
        }
        OpenGlBackend.Program program = PROGRAMS[type];
        if (program == null || !glIsProgram(program.id)) {
            try {
                String define = type == 1 ? "#version 120\n#define TEXTURED\n" : "#version 120\n";
                program = OpenGlBackend.link("willowsmultiversionlib:legacy_tessellator",
                        VERTEX.replace("#version 120\n", define), FRAGMENT.replace("#version 120\n", define),
                        Collections.emptySet());
                PROGRAMS[type] = program;
            } catch (RuntimeException | LinkageError failure) {
                failed = true;
                LOG.warning("Could not initialize the Tessellator bridge: " + failure);
                glDrawArrays(mode, first, count);
                return;
            }
        }
        // Compatibility GLSL reads the client arrays already configured by Tessellator.
        glUseProgram(program.id);
        try {
            glDrawArrays(mode, first, count);
        } finally {
            glUseProgram(0);
        }
    }

    /** Returns 0 for untextured, 1 for default color × albedo, or -1 for vanilla handling. */
    private static int drawType() {
        if (glGetInteger(GL_LIST_INDEX) != 0 || glGetInteger(GL_CURRENT_PROGRAM) != 0
                || glIsEnabled(GL_LIGHTING) || glIsEnabled(GL_FOG) || glIsEnabled(GL_COLOR_SUM)
                || glGetInteger(GL_SHADE_MODEL) != GL_SMOOTH) return -1;
        for (int plane = GL_CLIP_PLANE0; plane <= GL_CLIP_PLANE5; plane++) {
            if (glIsEnabled(plane)) return -1;
        }
        int active = glGetInteger(GL_ACTIVE_TEXTURE);
        int type = 0;
        try {
            int units = glGetInteger(GL_MAX_TEXTURE_UNITS);
            for (int unit = 0; unit < units; unit++) {
                glActiveTexture(GL_TEXTURE0 + unit);
                if (glIsEnabled(GL_TEXTURE_1D) || glIsEnabled(GL_TEXTURE_3D) || glIsEnabled(GL_TEXTURE_CUBE_MAP)) return -1;
                if (glIsEnabled(GL_TEXTURE_2D)) {
                    if (unit != 0 || glGetInteger(GL_TEXTURE_BINDING_2D) == 0
                            || glGetTexEnvi(GL_TEXTURE_ENV, GL_TEXTURE_ENV_MODE) != GL_MODULATE
                            || glIsEnabled(GL_TEXTURE_GEN_S) || glIsEnabled(GL_TEXTURE_GEN_T)
                            || glIsEnabled(GL_TEXTURE_GEN_R) || glIsEnabled(GL_TEXTURE_GEN_Q)) return -1;
                    type = 1;
                }
            }
        } finally {
            glActiveTexture(active);
        }
        return type;
    }
}
