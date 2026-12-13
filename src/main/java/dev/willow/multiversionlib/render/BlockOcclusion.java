package dev.willow.multiversionlib.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Bounded, loader-independent collection of opaque full-cube blocks. */
public final class BlockOcclusion {
    private BlockOcclusion() {}
    @FunctionalInterface public interface World {
        /** False for unloaded chunks, partial/translucent blocks and outside world bounds. */
        boolean opaque(int x,int y,int z);
    }
    public static final class Result {
        public final List<VolumetricLighting.Occluder> boxes;
        /** True if the requested light sphere or caster count exceeds the configured budget. */
        public final boolean truncated;
        private Result(List<VolumetricLighting.Occluder> boxes,boolean truncated) {
            this.boxes=Collections.unmodifiableList(boxes); this.truncated=truncated;
        }
    }

    /**
     * Merge contiguous full cubes into larger shadow boxes and retain the closest
     * boxes when the shader budget is exhausted. No chunk loads are requested here.
     * Call once per active light; cache results in the caller for stationary lights.
     */
    public static Result collect(VolumetricLighting.Light light,World world,int maxRadius) {
        Objects.requireNonNull(light); Objects.requireNonNull(world);
        if(maxRadius<1 || maxRadius>16) throw new IllegalArgumentException("Shadow radius budget must be 1..16");
        double r=Math.min(light.radius,maxRadius);
        if(light.x-r<Integer.MIN_VALUE+1.0 || light.x+r>Integer.MAX_VALUE-1.0 ||
                light.y-r<Integer.MIN_VALUE+1.0 || light.y+r>Integer.MAX_VALUE-1.0 ||
                light.z-r<Integer.MIN_VALUE+1.0 || light.z+r>Integer.MAX_VALUE-1.0)
            return new Result(Collections.emptyList(),true);
        int x0=(int)Math.floor(light.x-r),y0=(int)Math.floor(light.y-r),z0=(int)Math.floor(light.z-r);
        int nx=(int)Math.ceil(light.x+r)-x0,ny=(int)Math.ceil(light.y+r)-y0,nz=(int)Math.ceil(light.z+r)-z0;
        boolean[] occupied=new boolean[nx*ny*nz];
        for(int z=0;z<nz;z++) for(int y=0;y<ny;y++) for(int x=0;x<nx;x++) {
            double dx=axisDistance(light.x,x0+x,x0+x+1);
            double dy=axisDistance(light.y,y0+y,y0+y+1);
            double dz=axisDistance(light.z,z0+z,z0+z+1);
            if(dx*dx+dy*dy+dz*dz<=r*r)
                occupied[index(x,y,z,nx,ny)]=world.opaque(x0+x,y0+y,z0+z);
        }
        List<VolumetricLighting.Occluder> boxes=new ArrayList<>();
        for(int z=0;z<nz;z++) for(int y=0;y<ny;y++) for(int x=0;x<nx;x++) {
            if(!occupied[index(x,y,z,nx,ny)]) continue;
            int ex=x+1,ey=y+1,ez=z+1;
            while(ex<nx && occupied[index(ex,y,z,nx,ny)]) ex++;
            while(ey<ny && filled(occupied,x,ex,ey,ey+1,z,z+1,nx,ny)) ey++;
            while(ez<nz && filled(occupied,x,ex,y,ey,ez,ez+1,nx,ny)) ez++;
            for(int zz=z;zz<ez;zz++) for(int yy=y;yy<ey;yy++) for(int xx=x;xx<ex;xx++)
                occupied[index(xx,yy,zz,nx,ny)]=false;
            boxes.add(new VolumetricLighting.Occluder(x0+x,y0+y,z0+z,x0+ex,y0+ey,z0+ez));
        }
        boxes.sort(Comparator.comparingDouble(b -> {
            double x=axisDistance(light.x,b.minX,b.maxX),y=axisDistance(light.y,b.minY,b.maxY),
                    z=axisDistance(light.z,b.minZ,b.maxZ);
            return x*x+y*y+z*z;
        }));
        boolean truncated=light.radius>maxRadius || boxes.size()>VolumetricLighting.MAX_OCCLUDERS;
        return new Result(new ArrayList<>(boxes.subList(0,Math.min(boxes.size(),VolumetricLighting.MAX_OCCLUDERS))),truncated);
    }
    private static double axisDistance(double p,double lo,double hi) { return Math.max(lo-p,Math.max(0,p-hi)); }
    private static int index(int x,int y,int z,int nx,int ny) { return (z*ny+y)*nx+x; }
    private static boolean filled(boolean[] a,int x,int ex,int y,int ey,int z,int ez,int nx,int ny) {
        for(int zz=z;zz<ez;zz++) for(int yy=y;yy<ey;yy++) for(int xx=x;xx<ex;xx++)
            if(!a[index(xx,yy,zz,nx,ny)]) return false;
        return true;
    }
}
