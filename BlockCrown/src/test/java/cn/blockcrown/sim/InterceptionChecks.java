package cn.blockcrown.sim;

import static cn.blockcrown.sim.Interception.*;

/** No Forge dependency. Full packet, contact, authority, cleanup and
 * restoration checks live in the disposable intercept smoke world. */
public final class InterceptionChecks {
    private static int checks;
    private static void check(boolean ok,String text){
        if(!ok)throw new AssertionError(text);
        checks++;
    }
    private static void permission(){
        for(int group=-1;group<=4;group++)for(int role=-1;role<=4;role++)for(int order=-1;order<=7;order++){
            boolean compatible=group==1&&(role==0||role==1)||group==3&&role==3;
            boolean active=order>=0&&order<=3||order==5;
            check(available(group,role,order,true,false)==(compatible&&active),"command");
            check(!available(group,role,order,false,false),"commandeered allied troops");
            check(!available(group,role,order,true,true),"commandeered a post");
        }
        for(int n=0;n<=96;n++)for(int g=0;g<=3;g++){
            int free=count(g,n,false,false),guard=count(g,n,true,false),lane=count(g,n,false,true);
            check(free<=n&&guard<=free&&lane<=free&&lane<=1,"overfill");
            check(guard*2<=n&&guard<=2,"empty line");
            if(!detail(g)||n==0)check(free==0,"outsider");
            else check(free>0&&free<=(g==3?2:3),"too many in pursuit");
        }
    }
    private static void boundary(){
        for(int gate:new int[]{-2048,-1,0,49,8750})for(int z=-30;z<=30;z++){
            int at=gate+z;
            check(terrain(true,false,gate,false,false,gate-5,at,0)==(z<=-1),"sealed gate");
            check(terrain(true,false,gate,false,false,gate+3,at,0)==(z>=2),"rear gate");
            check(terrain(true,true,gate,false,false,gate-5,at,0),"open");
            check(!terrain(true,true,gate,true,false,gate+2,at,0),"left wall");
            check(!terrain(true,false,gate,false,true,gate-5,at,0),"scaled wall");
            check(terrain(true,false,gate,true,true,gate+1,at,-2),"parapet");
            check(!terrain(true,false,gate,true,true,gate-5,at,4),"steep wall");
        }
        check(!terrain(false,false,0,false,false,0,0,6),"bank");
        check(!terrain(false,false,0,false,false,0,0,Double.NaN),"invalid rise");
        for(int i=0;i<16;i++){
            boolean riding=(i&1)!=0,held=(i&2)!=0,siege=(i&4)!=0,narrow=(i&8)!=0;
            double r=range(riding,held,siege,narrow);
            check(reachable(r*r,100,r,held)&&!reachable(r*r+.1,0,r,held),"leash");
            check(reachable(r*r,101,r,held)!=held,"left assigned post");
            check(!reachable(Double.NaN,0,r,held),"unknown position");
            check(duration(riding,held,siege)>=100&&duration(riding,held,siege)<=180,"unbounded");
        }
    }
    private static void withdrawal(){
        var stopped=new Watch();var hidden=new Watch();var moving=new Watch();var close=new Watch();
        for(int t=0;t<=360;t+=PERIOD){
            check(stopped.active(t,1,2,49,true,false)==(t<STUCK),"stranded");
            check(hidden.active(t,t,6,40,false,false)==(t<HIDDEN),"blind chase");
            check(moving.active(t,0,.08*t,40,t%20==0,false),"abandoned open course");
            check(close.active(t,0,0,4,true,false),"abandoned melee");
        }
        check(divert(4,20,false)&&!divert(8,20,false),"infantry danger");
        check(divert(9,20,true)&&!divert(4,4,true),"rider danger");
    }
    public static void main(String[] args){
        permission();boundary();withdrawal();
        System.out.println("INTERCEPT_OK checks="+checks+" authority=true bounds=true resume=true");
    }
}
