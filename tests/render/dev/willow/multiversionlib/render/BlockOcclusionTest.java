package dev.willow.multiversionlib.render;

public final class BlockOcclusionTest {
    public static void main(String[] args) {
        VolumetricLighting.Light light=VolumetricLighting.Light.point(0.5,64.5,0.5,4,1,1,1,1,0.1f);
        BlockOcclusion.Result empty=BlockOcclusion.collect(light,(x,y,z)->false,8);
        check(empty.boxes.isEmpty()&&!empty.truncated,"empty world");
        BlockOcclusion.Result wall=BlockOcclusion.collect(light,(x,y,z)->x==1&&y>=63&&y<=65&&z>=-1&&z<=1,8);
        check(wall.boxes.size()==1&&!wall.truncated,"merge a full wall");
        VolumetricLighting.Occluder box=wall.boxes.get(0);
        check(box.minX==1&&box.maxX==2&&box.minY==63&&box.maxY==66&&box.minZ==-1&&box.maxZ==2,"wall extents");
        BlockOcclusion.Result clutter=BlockOcclusion.collect(light,(x,y,z)->((x+y+z)&1)==0,8);
        check(clutter.boxes.size()==VolumetricLighting.MAX_OCCLUDERS&&clutter.truncated,"bounded geometry");
        VolumetricLighting.Light big=VolumetricLighting.Light.point(0,0,0,20,1,1,1,1,1);
        check(BlockOcclusion.collect(big,(x,y,z)->false,8).truncated,"bounded radius");
        check(BlockOcclusion.collect(light,(x,y,z)->x==100,8).boxes.isEmpty(),"out of range");
        System.out.println("WML block occlusion tests passed");
    }
    private static void check(boolean ok,String message) { if(!ok) throw new AssertionError(message); }
}
