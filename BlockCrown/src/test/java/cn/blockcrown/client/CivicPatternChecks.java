package cn.blockcrown.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static cn.blockcrown.client.CivicPattern.*;

/** Pure model checks. The real six workers, job bits, body scale and
 * controls are exercised separately in SurveyTrades. */
public final class CivicPatternChecks {
    private record Patch(int m,float x,float y,float z,float w,float h,float d,float rx,float ry,float rz){}
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    private static List<Patch> cut(int trade,int joint,boolean near){
        var parts=new ArrayList<Patch>();
        CivicPattern.cut((m,x,y,z,w,h,d,rx,ry,rz)->parts.add(new Patch(m,x,y,z,w,h,d,rx,ry,rz)),trade,joint,near);
        return parts;
    }
    private static void checkBox(int trade,int joint,Patch p){
        check(p.w>0&&p.h>0&&p.d>0&&Float.isFinite(p.x+p.y+p.z+p.w+p.h+p.d+p.rx+p.ry+p.rz),"invalid box");
        check(p.m>=0&&p.m<36&&p.w*2+p.d*2<63&&p.h+p.d<31,"texture boundary");
        check(Math.abs(p.x+p.w/2)<10&&p.y>=-12&&p.y+p.h<18&&Math.abs(p.z+p.d/2)<7,"loose piece");
        if(joint==HEAD&&p.z< -4&&p.x<3&&p.x+p.w> -3)
            check(p.y+p.h<=-5.1f,"hat over eyes "+trade);
        if(joint==ARM_R||joint==ARM_L)
            check((p.x+p.w/2)*(joint==ARM_R?-1:1)>.85f,"sleeve on wrong shoulder");
        if(joint==SKIN_L||joint==SKIN_R)
            check(p.m==29&&p.y+p.h<8&&p.d>4&&p.w>4,"forearm tint covers hand");
    }
    public static void main(String[] args){
        int[] cloths={19,17,7,30,5,3};
        float[] widths={1.05f,.99f,1.02f,.95f,1,1.08f};
        int near=0,far=0;
        var frontal=new HashSet<List<Patch>>();var hats=new HashSet<List<Patch>>();
        check(TRADES==cloths.length,"commodity count");
        for(int job=0;job<TRADES;job++){
            check(width(job)==widths[job]&&cloth(job)==cloths[job],"wrong build "+job);
            check(hat(job)==(job!=CARPENTER&&job!=TANNER),"hair state");
            var head=cut(job,HEAD,true);
            check(hats.add(head)&&head.isEmpty()==(job==CARPENTER),"trade silhouette");
            var body=cut(job,BODY,true);
            check(frontal.add(body)&&body.get(0).m==cloths[job],"dyed shirt");
            check(body.stream().anyMatch(p->p.z<=-2.6f)&&body.stream().anyMatch(p->p.z>2),"front and back");
            if(job==BAKER)check(head.stream().anyMatch(p->p.w>=9.8f)&&body.stream().anyMatch(p->p.m==7&&p.y+p.h>=14.7f),"baker hat and apron");
            if(job==FARMER)check(head.stream().anyMatch(p->p.w>12&&p.d>11),"straw brim");
            if(job==CARPENTER)check(cut(job,LEG_L,true).size()>cut(job,LEG_R,true).size(),"jointed rule");
            if(job==WEAVER)check(body.stream().filter(p->p.w>1.8f&&p.x< -4&&p.h>2).map(Patch::m).distinct().count()>=3,"three reels");
            if(job==TANNER)check(head.stream().noneMatch(p->p.y< -8)&&cut(job,ARM_R,true).stream().anyMatch(p->p.y+p.h>=10),"headband and gauntlet");
            if(job==SMITH)check(body.stream().anyMatch(p->p.m==16&&p.h>=12.8f)&&body.stream().filter(p->p.m==1&&p.h>6).count()==2,"forge apron and tongs");
            int coarse=0,fine=0;
            for(int joint=0;joint<PARTS;joint++){
                var a=cut(job,joint,true);var b=cut(job,joint,false);
                check(a.equals(cut(job,joint,true))&&b.equals(cut(job,joint,false)),"unstable cut");
                if(joint==SKIN_R||joint==SKIN_L)
                    check(!a.isEmpty()==(job==BAKER||job==TANNER||job==SMITH)&&b.isEmpty(),"exposed skin");
                if(joint==BODY||joint==ARM_L||joint==ARM_R)check(!a.isEmpty()&&!b.isEmpty(),"missing shirt");
                if((joint==ARM_L||joint==ARM_R)&&(job==BAKER||job==CARPENTER)){
                    for(var sleeve:List.of(a,b)){
                        check(sleeve.get(0).m==cloths[job],"shirt/sleeve mismatch");
                        check(sleeve.get(1).m==(job==BAKER?7:5),"linen cuff or leather bracer");
                    }
                }
                for(var part:a)checkBox(job,joint,part);
                for(var part:b)checkBox(job,joint,part);
                coarse+=b.size();fine+=a.size();
            }
            check(coarse<fine&&coarse<=18&&fine<=64,"mesh cost "+job+" "+coarse+" "+fine);
            near+=fine;far+=coarse;
        }
        System.out.println("CIVIC_PATTERN_CHECKS trades="+TRADES+" nearBoxes="+near+" farBoxes="+far+" assertions="+checks);
    }
}
