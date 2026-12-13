package dev.willow.multiversionlib.render;

/** Same scattering shader for desktop GL 2.x and RenderPearl. */
final class VolumetricShaders {
    private VolumetricShaders() {}

    static final String MODERN_VERTEX = "#version 330\n"
            + "#extension GL_ARB_separate_shader_objects : require\n"
            + "layout(location=0) in vec2 Position;\n"
            + "layout(location=0) out vec2 Clip;\n"
            + "void main(){ Clip=Position; gl_Position=vec4(Position,0.5,1.0); }\n";
    static final String LEGACY_VERTEX = "#version 120\n"
            + "attribute vec2 Position; varying vec2 Clip;\n"
            + "void main(){ Clip=Position; gl_Position=vec4(Position,0.0,1.0); }\n";

    // Data: inverse camera-relative VP (4 vec4s), position/radius,
    // color/intensity, direction/outer cosine, density/inner cosine/steps/range,
    // and depth convention flags.
    private static final String BODY =
            "uniform sampler2D SceneDepth;\n"
            + "vec4 unproject(vec2 xy,float windowZ){\n"
            + "  float z=Data[8].x>0.5?windowZ:windowZ*2.0-1.0;\n"
            + "  return mat4(Data[0],Data[1],Data[2],Data[3])*vec4(xy,z,1.0);\n"
            + "}\n"
            + "void main(){\n"
            + "  vec2 uv=Clip*0.5+0.5;\n"
            + "  if(Data[8].z>0.5) uv.y=1.0-uv.y;\n"
            + "  float nearZ=Data[8].y>0.5?1.0:0.0;\n"
            + "  float farZ=1.0-nearZ;\n"
            + "  vec4 a=unproject(Clip,nearZ);\n"
            + "  vec4 b=unproject(Clip,0.5);\n"
            + "  if(abs(a.w)<1e-8 || abs(b.w)<1e-8) discard;\n"
            + "  vec3 nearPoint=a.xyz/a.w;\n"
            + "  vec3 middle=b.xyz/b.w;\n"
            + "  if(dot(middle,middle)<1e-12) discard;\n"
            + "  vec3 ray=normalize(middle);\n"
            + "  float limit=Data[7].w;\n"
            + "  float scene=SAMPLE(SceneDepth,uv).r;\n"
            + "  if(abs(scene-farZ)>1e-7){\n"
            + "    vec4 hit=unproject(Clip,scene);\n"
            + "    if(abs(hit.w)>1e-8) limit=min(limit,dot(hit.xyz/hit.w,ray));\n"
            + "  }\n"
            + "  vec3 center=Data[4].xyz; float radius=Data[4].w;\n"
            + "  float along=dot(center,ray);\n"
            + "  vec3 offset=center-along*ray;\n"
            + "  float h2=radius*radius-dot(offset,offset);\n"
            + "  if(h2<=0.0) discard;\n"
            + "  float h=sqrt(h2);\n"
            + "  float start=max(max(0.0,dot(nearPoint,ray)),along-h);\n"
            + "  float end=min(limit,along+h);\n"
            + "  if(end<=start) discard;\n"
            + "  int count=int(Data[7].z);\n"
            + "  float stepSize=(end-start)/float(count);\n"
            + "  float optical=Data[7].x*stepSize;\n"
            + "  float segment=1.0-exp(-optical);\n"
            + "  float transmission=1.0; float scatter=0.0;\n"
            + "  for(int i=0;i<64;i++){\n"
            + "    if(i>=count) break;\n"
            + "    vec3 delta=ray*(start+(float(i)+0.5)*stepSize)-center;\n"
            + "    float dist=length(delta);\n"
            + "    float falloff=max(0.0,1.0-dist/radius);\n"
            + "    float cone=1.0;\n"
            + "    if(Data[6].w>=0.0 && dist>1e-5){\n"
            + "      cone=smoothstep(Data[6].w,Data[7].y,dot(delta/dist,Data[6].xyz));\n"
            + "    }\n"
            + "    scatter+=transmission*segment*falloff*falloff*cone;\n"
            + "    transmission*=exp(-optical);\n"
            + "  }\n"
            + "  if(scatter<=0.0) discard;\n"
            + "  OUTPUT=vec4(Data[5].rgb*Data[5].a*scatter,1.0);\n"
            + "}\n";

    static final String MODERN_FRAGMENT = "#version 330\n"
            + "#extension GL_ARB_separate_shader_objects : require\n"
            + "layout(location=0) in vec2 Clip;\n"
            + "layout(location=0) out vec4 FragColor;\n"
            + "layout(std140) uniform Lighting { vec4 Data[9]; };\n"
            + "#define SAMPLE texture\n#define OUTPUT FragColor\n" + BODY;
    static final String LEGACY_FRAGMENT = "#version 120\n"
            + "varying vec2 Clip; uniform vec4 Lighting[9];\n"
            + "#define Data Lighting\n#define SAMPLE texture2D\n#define OUTPUT gl_FragColor\n" + BODY;
}
