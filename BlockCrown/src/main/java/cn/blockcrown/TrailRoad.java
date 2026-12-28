package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.world.phys.Vec3;

/** A local ruler measured in metres along an existing road. Distances to a
 * junction are lengths along the bends, not along a chord through the hills. */
final class TrailRoad {
    private static final int LIMIT=9;
    private final Terrain.Atlas atlas;
    private final int x,z,origin,sign,site;
    private final int[] ends=new int[LIMIT+1];
    private final double[] X=new double[LIMIT+1],Z=new double[LIMIT+1],at=new double[LIMIT+1];
    private double best=Double.NEGATIVE_INFINITY;
    private int count;
    TrailRoad(Terrain.Atlas atlas,int site,int start,boolean inward){
        this.atlas=atlas;this.site=site;origin=start;sign=inward?-1:1;
        var place=Realm.PLACES[site];
        x=place.x();z=place.y();
        int[] branch=new int[LIMIT+1];
        branch[0]=z*Terrain.W+x;
        trace(branch,0,0,0);
        if(count==0)throw new IllegalStateException("No road from "+site);
        for(int i=0;i<=count;i++){
            X[i]=Terrain.blockX(ends[i]%Terrain.W)+.5;Z[i]=Terrain.blockZ(ends[i]/Terrain.W)+.5;
            if(i>0)at[i]=at[i-1]+Math.hypot(X[i]-X[i-1],Z[i]-Z[i-1]);
        }
    }
    private void trace(int[] path,int n,double length,double score){
        int i=path[n]%Terrain.W,j=path[n]/Terrain.W;
        int mask=atlas.connections(i,j);
        if(n>0){
            double s=score+Math.min(length,site==16?247:213)*4;
            if(s>best){
                best=s;count=n;System.arraycopy(path,0,ends,0,n+1);
            }
        }
        if(n>=LIMIT||length>=(site==16?250:216))return;
        for(int d=0;d<9;d++){
            if((mask&1<<d)==0)continue;
            int dx=d%3-1,dz=d/3-1,u=i+dx,v=j+dz;
            if((u-x)*(u-x)+(v-z)*(v-z)<=(i-x)*(i-x)+(j-z)*(j-z))continue;
            double value=score-Math.abs(atlas.node(u,v)-atlas.node(i,j))*.1;
            if(n>0&&dx+dz*Terrain.W!=path[n]-path[n-1])value-=8;
            if(atlas.kind(u,v)==Terrain.BRIDGE)value-=100;
            if(site==18||site==11||site==16){
                if(atlas.land(u,v)==Terrain.FOREST)value+=6;
            }
            // Prefer a straight approach under the gate hoarding.
            if(site==17&&n==0&&dz<0)value+=6;
            path[n+1]=u+v*Terrain.W;
            trace(path,n+1,length+Terrain.SCALE*Math.hypot(dx,dz),value);
        }
    }
    private double sample(double[] axes,double d){
        double dist=origin+sign*d;
        int j=1;
        while(j<count&&at[j]<dist)j++;
        return axes[j-1]+(axes[j]-axes[j-1])*(dist-at[j-1])/(at[j]-at[j-1]);
    }
    private double smooth(double[] axis,double d){
        return (sample(axis,d-2)+sample(axis,d)*2+sample(axis,d+2))*.25;
    }
    Vec3 heading(double d){
        return new Vec3(smooth(X,d+1)-smooth(X,d-1),0,smooth(Z,d+1)-smooth(Z,d-1)).normalize();
    }
    /** Exact horizontal positions, interpolating the centre of each stair
     * over a wheelbase so the axle doesn't jump on a one-block contour. */
    Vec3 center(double d){
        double px=smooth(X,d),pz=smooth(Z,d);
        int i=(int)Math.floor(px),j=(int)Math.floor(pz);
        return new Vec3(px,atlas.column(i,j).floor()+1,pz);
    }
    Vec3 sample(double d,double side){
        var forward=heading(d);
        Vec3 p=center(d).add(side*forward.z,0,-side*forward.x);
        int i=(int)Math.floor(p.x),j=(int)Math.floor(p.z);
        return new Vec3(p.x,atlas.column(i,j).floor()+1,p.z);
    }
    Vec3 wheels(double d){
        Vec3 p=center(d);
        return new Vec3(p.x,(center(d-1).y+center(d+1).y)*.5,p.z);
    }
    Vec3 at(FieldGround ground,double d,double side){
        var p=sample(d,side);
        return ground.required((int)Math.floor(p.x),(int)Math.floor(p.z));
    }
    FieldPlan plan(FieldGround ground,double d,double side,double face){
        Vec3 from=at(ground,d,side),ahead=center(face).subtract(from).multiply(1,0,1).normalize();
        return new FieldPlan((int)Math.floor(from.x),(int)Math.floor(from.z),ahead.x,ahead.z,7,false);
    }
    static float yaw(Vec3 heading){return (float)-Math.toDegrees(Math.atan2(heading.x,heading.z));}
}
