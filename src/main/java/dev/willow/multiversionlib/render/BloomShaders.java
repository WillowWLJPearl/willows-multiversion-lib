package dev.willow.multiversionlib.render;

final class BloomShaders {
    private BloomShaders() {}
    private static final String BODY =
            "uniform sampler2D InputImage;\n"
            + "void main(){\n"
            + "  vec2 uv=Clip*0.5+0.5;\n"
            + "  if(Data[0].w>0.5) uv.y=1.0-uv.y;\n"
            + "  vec3 c=SAMPLE(InputImage,uv).rgb;\n"
            + "  if(Data[0].x<0.5){\n"
            + "    float peak=max(c.r,max(c.g,c.b));\n"
            + "    c*=max(0.0,peak-Data[0].y)/max(peak,1e-5);\n"
            + "  }else if(Data[0].x<1.5){\n"
            + "    vec2 d=Data[1].xy;\n"
            + "    c*=0.227027;\n"
            + "    c+=(SAMPLE(InputImage,uv+d*1.384615).rgb+SAMPLE(InputImage,uv-d*1.384615).rgb)*0.316216;\n"
            + "    c+=(SAMPLE(InputImage,uv+d*3.230769).rgb+SAMPLE(InputImage,uv-d*3.230769).rgb)*0.070270;\n"
            + "  }\n"
            + "  OUTPUT=vec4(c*Data[0].z,1.0);\n"
            + "}\n";
    static final String MODERN="#version 330\n"
            + "#extension GL_ARB_separate_shader_objects : require\n"
            + "layout(location=0) in vec2 Clip; layout(location=0) out vec4 FragColor;\n"
            + "layout(std140) uniform BloomParams { vec4 Data[2]; };\n"
            + "#define SAMPLE texture\n#define OUTPUT FragColor\n"+BODY;
    static final String LEGACY="#version 120\n"
            + "varying vec2 Clip; uniform vec4 BloomParams[2];\n"
            + "#define Data BloomParams\n#define SAMPLE texture2D\n#define OUTPUT gl_FragColor\n"+BODY;
}
