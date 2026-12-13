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
    private static final String COMMON =
            "uniform sampler2D SceneDepth;\n"
            + "vec2 depthUV(vec2 xy){\n"
            + "    vec2 uv=xy*0.5+0.5;\n"
            + "    if(Data[8].z>0.5) uv.y=1.0-uv.y;\n"
            + "    return uv;\n"
            + "}\n"
            + "vec4 unproject(vec2 xy,float windowZ){\n"
            + "    float z=Data[8].x>0.5?windowZ:windowZ*2.0-1.0;\n"
            + "    return mat4(Data[0],Data[1],Data[2],Data[3])*vec4(xy,z,1.0);\n"
            + "}\n"
            + "bool slab(float origin,float direction,float lo,float hi,inout float t0,inout float t1){\n"
            + "    if(abs(direction)<1e-7) return origin>=lo && origin<=hi;\n"
            + "    float a=(lo-origin)/direction;\n"
            + "    float b=(hi-origin)/direction;\n"
            + "    t0=max(t0,min(a,b)); t1=min(t1,max(a,b));\n"
            + "    return t1>t0;\n"
            + "}\n"
            + "float visibility(vec3 point){\n"
            + "    vec3 origin=Data[4].xyz;\n"
            + "    vec3 direction=point-origin;\n"
            + "    float distanceToPoint=length(direction);\n"
            + "    if(distanceToPoint<1e-5) return 1.0;\n"
            + "    direction/=distanceToPoint;\n"
            + "    for(int i=0;i<16;i++){\n"
            + "        if(i>=int(Data[8].w)) break;\n"
            + "        vec3 lo=Data[10+i*2].xyz;\n"
            + "        vec3 hi=Data[11+i*2].xyz;\n"
            + "        float t0=0.005; float t1=distanceToPoint-0.01;\n"
            + "        if(t1<=t0) continue;\n"
            + "        if(slab(origin.x,direction.x,lo.x,hi.x,t0,t1) &&\n"
            + "           slab(origin.y,direction.y,lo.y,hi.y,t0,t1) &&\n"
            + "           slab(origin.z,direction.z,lo.z,hi.z,t0,t1)) return 0.0;\n"
            + "    }\n"
            + "    return 1.0;\n"
            + "}\n"
            + "float attenuation(vec3 delta){\n"
            + "    scatter+=transmission*segment*attenuation(delta)*visibility(center+delta);\n"
            + "    transmission*=exp(-optical);\n"
            + "  }\n"
            + "  if(scatter<=0.0) discard;\n"
            + "  OUTPUT=vec4(Data[5].rgb*Data[5].a*scatter,1.0);\n"
            + "}\n";

    private static final String SURFACE = COMMON
            + "uniform sampler2D SceneColor;\n"
            + "bool surfacePoint(vec2 xy,out vec3 p){\n"
            + "    if(any(greaterThan(abs(xy),vec2(1.0)))) return false;\n"
            + "    float z=SAMPLE(SceneDepth,depthUV(xy)).r;\n"
            + "    float farZ=Data[8].y>0.5?0.0:1.0;\n"
            + "    if(abs(z-farZ)<1e-7) return false;\n"
            + "    vec4 h=unproject(xy,z);\n"
            + "    if(abs(h.w)<1e-8) return false;\n"
            + "    p=h.xyz/h.w;\n"
            + "    return true;\n"
            + "}\n"
            + "void main(){\n"
            + "    vec3 p;\n"
            + "    if(!surfacePoint(Clip,p)) discard;\n"
            + "    vec3 delta=p-Data[4].xyz;\n"
            + "    float dist=length(delta);\n"
            + "    if(length(p)>Data[7].w || dist>=Data[4].w || dist<1e-5) discard;\n"
            + "    vec2 pixel=2.0*Data[9].xy;\n"
            + "    vec3 l,r,d,u;\n"
            + "    bool hasL=surfacePoint(Clip-vec2(pixel.x,0.0),l);\n"
            + "    bool hasR=surfacePoint(Clip+vec2(pixel.x,0.0),r);\n"
            + "    bool hasD=surfacePoint(Clip-vec2(0.0,pixel.y),d);\n"
            + "    bool hasU=surfacePoint(Clip+vec2(0.0,pixel.y),u);\n"
            + "    if((!hasL && !hasR) || (!hasD && !hasU)) discard;\n"
            + "    vec3 dx=vec3(0.0), dy=vec3(0.0);\n"
            + "    if(hasL && hasR) dx=length(p-l)<length(r-p)?p-l:r-p;\n"
            + "    else if(hasL) dx=p-l;\n"
            + "    else dx=r-p;\n"
            + "    if(hasD && hasU) dy=length(p-d)<length(u-p)?p-d:u-p;\n"
            + "    else if(hasD) dy=p-d;\n"
            + "    else dy=u-p;\n"
            + "    vec3 n=cross(dx,dy);\n"
            + "    if(dot(n,n)<1e-20) discard;\n"
            + "    n=normalize(n);\n"
            + "    if(dot(n,-p)<0.0) n=-n;\n"
            + "    float diffuse=max(0.0,dot(n,-delta/dist));\n"
            + "    float light=diffuse*attenuation(delta)*visibility(p+n*0.02);\n"
            + "    if(light<=0.0) discard;\n"
            + "    vec3 color=SAMPLE(SceneColor,depthUV(Clip)).rgb;\n"
            + "    OUTPUT=vec4(color*Data[5].rgb*Data[5].a*light,1.0);\n"
            + "}\n";

    static final String MODERN_FRAGMENT = "#version 330\n"
            + "#extension GL_ARB_separate_shader_objects : require\n"
            + "layout(location=0) in vec2 Clip;\n"
            + "layout(location=0) out vec4 FragColor;\n"
            + "layout(std140) uniform Lighting { vec4 Data[42]; };\n"
            + "#define SAMPLE texture\n#define OUTPUT FragColor\n" + BODY;
    static final String LEGACY_FRAGMENT = "#version 120\n"
            + "varying vec2 Clip; uniform vec4 Lighting[42];\n"
            + "#define Data Lighting\n#define SAMPLE texture2D\n#define OUTPUT gl_FragColor\n" + BODY;
    static final String MODERN_SURFACE = MODERN_FRAGMENT.substring(0, MODERN_FRAGMENT.length()-BODY.length()) + SURFACE;
    static final String LEGACY_SURFACE = LEGACY_FRAGMENT.substring(0, LEGACY_FRAGMENT.length()-BODY.length()) + SURFACE;
}
