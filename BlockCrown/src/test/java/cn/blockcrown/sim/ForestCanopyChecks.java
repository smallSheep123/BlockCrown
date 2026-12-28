package cn.blockcrown.sim;

import static cn.blockcrown.sim.ForestCanopy.*;

/** Tests the same accepted 6-block anchors, terrain rolls and view ranges used by the client.
 * Check the whole camera travel envelope without starting a GL context. */
public final class ForestCanopyChecks implements ForestCanopy.Layers {
    private long checks,trees,faces,old,near,mid,far;
    private float eye,centreX,centreZ,ground,high;
    private int steps,count;
    private void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        checks++;
    }
    public void box(float x,float y,float z,float dx,float dz,float h,int side,int roof,int mask){
        check(dx>0&&dz>0&&h>0&&Float.isFinite(h),"inverted crown");
        check(x==centreX&&z==centreZ&&y<=high+.002f,"floating or shifted branch");
        if(steps==0)check(y<=ground,"hovering root");
        check((side&0xff000000)==0&&(roof&0xff000000)==0,"bad color");
        check((mask&~(BOX|BASE))==0&&(mask&15)!=0,"no side visible");
        check(((mask&NORTH)!=0||z-dz<=-eye)&&((mask&SOUTH)!=0||z+dz>=eye),"missing z wall");
        check(((mask&WEST)!=0||x-dx<=-eye)&&((mask&EAST)!=0||x+dx>=eye),"missing x wall");
        high=Math.max(y+h,high);steps++;count+=Integer.bitCount(mask);
    }
    private void sample(int index,int spacing,int zone,int roll,int radius,boolean canopy){
        float distance=switch(spacing){case 1->radius*1.61f+(251-radius*1.61f)*(index%31)/31;
            case 4->252+(index%178);default->431+(index%380);};
        eye=radius;
        double angle=index*.79917;
        centreX=(float)Math.cos(angle)*distance;centreZ=(float)Math.sin(angle)*distance;
        boolean pine=Provinces.pine(zone,80+index%130,0,roll);
        int height=Provinces.height(zone,pine,roll);
        ground=high=112;
        int lift=canopy?(distance>430?4:distance>255?2:0):0;
        steps=count=0;
        emit(this,eye+1,centreX,ground,centreZ,zone,pine,height,roll,spacing,lift,0x53311e,0x2a4b1f,0x62876a,0xafd58f);
        check(high>=ground+height-lift-.01&&high<=ground+height+3.01,"inconsistent height");
        check(steps<=5&&count<=20,"tree budget exceeded");
        if(spacing==1)near+=count;
        else if(spacing==4)mid+=count;else far+=count;
        trees++;faces+=count;old+=spacing==15?10:15;
    }
    public static void main(String[] args){
        var test=new ForestCanopyChecks();
        for(int i=0;i<12288;i++){
            int roll=Terrain.hash(143748L+43,i,i/17);
            // Both the chunk generator and the far mesh must match pre-existing saves.
            int x=(roll&8191)-4096,z=((roll>>>14)&8191)-4096;
            double rock=198+Terrain.noise(73,x,z,19)*48;
            double snow=264+Terrain.noise(177,x,z,29)*47;
            for(int y:new int[]{198,(int)rock,(int)rock+1,246,264,(int)snow,(int)snow+1,311}){
                test.check(Terrain.bareRock(x,z,y)==(y>rock),"rock seam");
                test.check(Terrain.alpineSnow(x,z,y)==(y>snow),"snow seam");
            }
            for(int gap:new int[]{1,4,15}){
                test.sample(i,gap,i%5,roll,23+i%120,(i&7)>0);
            }
        }
        test.check(test.faces<=test.old,"costlier than the original two crowns");
        System.out.println("CANOPY_OK trees="+test.trees+" checks="+test.checks+" prior="+test.old+
            " quads="+test.faces+" near="+test.near+" middle="+test.mid+" far="+test.far);
    }
}
