package cn.blockcrown.sim;

import static cn.blockcrown.sim.FieldCourage.*;

public final class FieldCourageChecks {
    private static int assertions;
    private static void check(boolean ok,String what){
        assertions++;
        if(!ok)throw new AssertionError(what);
    }
    private static void group(){
        for(int living=0;living<=128;living++){
            int n=capacity(living);
            check(n>=0&&n<=3&&n<=living/3&&(living>3||n==0),"line strength");
        }
        for(int role=-1;role<5;role++)for(int order=-1;order<8;order++)for(int mask=0;mask<32;mask++){
            boolean eligible=available(role,order,(mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,400,(mask&16)==0?400:401);
            check(eligible==(mask==0&&order==0&&(role==0||role==1)),"manual command or busy soldier");
        }
        for(int origin=4;origin<=64;origin++)for(int left=1;left<=origin;left++){
            check(shock(0,true,origin,left,true)==0,"spontaneous break");
            check(shock(1,true,origin,left,false)>shock(2,false,origin,left,false),"officer");
            check(shock(1,false,origin,left,true)>shock(1,false,origin,left,false),"wound");
            check(shock(2,false,origin,left,false)>=shock(2,false,origin,left+1,false),"pressure");
        }
    }
    private static void time(){
        var first=new Section();var other=new Section();
        for(int t=0;t<100;t++)check(!first.pulse(t),"quiet pulse");
        int troop=first.fallen(100,0,0,0,false);
        int chief=first.fallen(101,2,0,0,true);
        check(first.pending(),"lost pulse");
        check(!first.pulse(101)&&first.pulse(102)&&!first.pulse(102),"single pulse");
        check(first.pressure(102,11,0,0,10,8,false)==shock(2,true,10,8,false),"nearby");
        check(!first.pending(),"repeat pulse");
        check(first.pressure(102,5,0,0,10,8,false,k->false)==0,"invisible casualty");
        check(first.pressure(102,5,0,0,10,8,false,k->k==troop)==shock(1,false,10,8,false),"hidden chief");
        check(first.pressure(102,5,0,0,10,8,false,k->k==chief)==shock(1,true,10,8,false),"visible chief");
        check(first.pressure(102,13,0,0,10,8,false)==shock(1,true,10,8,false),"distant");
        check(first.pressure(102,0,5,0,10,8,false)==0,"different level");
        check(other.pressure(102,0,0,0,10,8,false)==0&&!other.pulse(102),"foreign section");
        first.regroup(102);
        first.fallen(110,1,0,0,false);
        check(!first.pulse(160),"unearned chain");
        check(first.pressure(181,0,0,0,10,7,false)==shock(2,true,10,7,false),"inclusive history");
        check(first.pressure(191,0,0,0,10,7,false)==0,"expiry");
        for(int i=0;i<5;i++)first.fallen(200+i,0,0,0,i==0);
        check(first.pulse(207)&&first.losses()==8,"actual casualty registry");
        check(first.pressure(207,0,0,0,10,2,false)==shock(4,false,10,2,false),"rolling window");
    }
    private static void morale(){
        for(int reputation=-6;reputation<=6;reputation++)for(int service=0;service<=14;service++)
            for(int morale=0;morale<=100;morale++){
                int base=resistance(morale,reputation,service,false);
                check(base<=resistance(morale+1,reputation,service,false),"morale decay");
                check(base<=resistance(morale,reputation+1,service,false),"prestige decay");
                check(base<=resistance(morale,reputation,service+1,false),"training decay");
                check(base<resistance(morale,reputation,service,true),"leader benefit");
            }
        int pressure=shock(2,false,14,12,false);
        check(pressure>resistance(60,-3,0,true)&&pressure<resistance(60,3,0,false),"player valour");
        check(pressure>resistance(60,standing(30,-12),0,true)&&pressure<resistance(60,standing(95,12),0,false),"lord prestige");
        for(int gap=0;gap<=200;gap++){
            check(distance(gap)>=5&&distance(gap)<=7&&duration(gap)<=68&&duration(gap)>=36,"bounded fallback");
            check(duration(gap)<REST&&REST>WINDOW,"immunity");
        }
    }
    public static void main(String[] args){
        group();time();morale();
        System.out.println("COURAGE_OK checks="+assertions+" pressure=true both=true permissions=true bounded=true");
    }
}
