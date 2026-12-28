package cn.blockcrown.sim;

/** Geometry of the woods beyond the last chunk. Dimensions are in real
 * blocks. Only sides provably out of view throughout the lifetime of a
 * terrain mesh are omitted. No camera-facing planes or entity updates. */
public final class ForestCanopy {
    private ForestCanopy(){}
    public static final int NORTH=1,SOUTH=2,WEST=4,EAST=8,TOP=16,BASE=32;
    public static final int BOX=NORTH|SOUTH|WEST|EAST|TOP;
    @FunctionalInterface public interface Layers {
        void box(float x,float floor,float z,float rx,float rz,float high,int sides,int top,int visible);
    }
    private static void tier(Layers out,float reach,float x,float z,float y,float end,
            float rx,float rz,int side,int cap,int flags){
        if(z-rz>=-reach)flags|=NORTH;
        if(z+rz<=reach)flags|=SOUTH;
        if(x-rx>=-reach)flags|=WEST;
        if(x+rx<=reach)flags|=EAST;
        out.box(x,y,z,rx,rz,end-y,side,cap,flags);
    }
    private static int darken(int color,int by){
        return ((color&0xff00ff)*by>>8&0xff00ff)|((color&0xff00)*by>>8&0xff00);
    }
    /** The tier heights follow the conifers, orchard trees and palms in
     * MarchGenerator. The distant forest floor already includes the lowest
     * branches. Its denser, wider clumps do not need individual trunks. */
    public static void emit(Layers out,float reach,float x,float y,float z,int zone,
            boolean pine,int height,int seed,int spacing,int lift,int wood,int leaf,int sun,int bright){
        boolean near=spacing==1,far=spacing==15,stand=lift>0&&far;
        float spread=near?1:far?(stand?1.64f:1.13f):lift>0?1.29f:1.08f;
        float variation=(seed/37%7-3)*.025f;
        float w=spread*(1+variation),d=spread*(1-variation);
        float ground=y+.6f;
        if(zone==Provinces.DUNES&&!pine){
            float high=ground+height;
            tier(out,reach,x,z,ground-6,high-.2f,.52f,.52f,wood,wood,0);
            tier(out,reach,x,z,high-1,high+.14f,3.35f,.83f,leaf,sun,TOP|BASE);
            tier(out,reach,x,z,high-.97f,high+.18f,.83f,3.35f,leaf,sun,TOP|BASE);
            if(!far)tier(out,reach,x,z,high,high+1,1.78f,1.78f,sun,bright,TOP);
            return;
        }
        float base=stand?ground-4.5f:ground+Math.max(.6f,(pine?3:height-3)-lift);
        float tip=ground+height+2-lift;
        if(!stand){
            float trunk=near?.54f:.76f;
            tier(out,reach,x,z,ground-6.5f,base+.33f,trunk,trunk,wood,leaf,0);
        }
        int skirt=stand?TOP:TOP|BASE;
        int shade=darken(leaf,223);
        if(!pine){
            float mid=tip-(far?2.35f:2);
            tier(out,reach,x,z,base,mid,2.92f*w,2.92f*d,shade,sun,skirt);
            tier(out,reach,x,z,mid,near?tip-1:tip,2.15f*w,2.15f*d,leaf,bright,TOP);
            if(near)tier(out,reach,x,z,tip-1,tip,1.35f*w,1.35f*d,sun,bright,TOP);
            return;
        }
        // On a tall spruce retain the separate top shoot. A shorter tree
        // needs one fewer step. No shelf can overhang its support.
        float crown=tip-base;
        float middle=stand?tip-(height-lift)*.5f:base+crown*.46f;
        float cap=tip-(near?2.75f:stand?1.88f:Math.max(1.8f,crown*.23f));
        int top=zone==Provinces.FROST?bright:sun;
        tier(out,reach,x,z,base,middle,2.78f*w,2.78f*d,shade,top,skirt);
        if(far&&!stand){
            tier(out,reach,x,z,middle,tip,1.37f*w,1.37f*d,leaf,bright,TOP);
            return;
        }
        boolean shoot=near&&height>=10;
        tier(out,reach,x,z,middle,cap,2.02f*w,2.02f*d,leaf,top,TOP);
        tier(out,reach,x,z,cap,shoot?tip-1:tip,1.19f*w,1.19f*d,shade,bright,TOP);
        if(shoot)tier(out,reach,x,z,tip-1,tip,.53f,.53f,sun,bright,TOP);
    }
}
