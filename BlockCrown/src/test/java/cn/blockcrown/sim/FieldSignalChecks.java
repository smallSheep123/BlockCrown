package cn.blockcrown.sim;

import static cn.blockcrown.sim.FieldSignals.*;

/** Selection, authority, reach and port geometry without a world. */
public final class FieldSignalChecks {
    private static int n;
    private static void check(boolean ok,String text){n++;if(!ok)throw new AssertionError(text);}
    private static void authority(){
        for(int selected=-1;selected<=4;selected++)for(int role=-1;role<=4;role++){
            for(boolean inCharge:new boolean[]{false,true})for(boolean ready:new boolean[]{false,true})
            for(boolean high:new boolean[]{false,true})for(int d=0;d<40;d++){
                int g=role==0?1:role;
                check(selected(selected,role)==(role>=0&&role<=3&&(selected==0||selected==g)),"wrong company");
                boolean accepted=(selected==0||selected==2)&&role==2&&inCharge&&ready&&d>4&&d<TroopKit.bowRange(high);
                check(marksman(selected,role,inCharge,ready,high,d*d)==accepted,"unauthorised shot");
            }
        }
        check(!marksman(0,2,true,true,true,Double.NaN),"NaN distance");
        check(priority(49,60,false,true)<BowShot.score(900,100,true,false),"signal should break the old reservation");
        check(priority(49,60,false,true)>FieldPlan.threat(5,0,8,false,true,false,false,false),"close defence");
        check(priority(370,60,true,true)==370&&priority(49,60,false,false)==49,"blocked shot");
        check(priority(3,4,false,true)==3,"do not turn away from current attacker");
    }
    private static void floor(){
        for(int z=-5;z<=5;z++)for(int a=-5;a<=5;a++)for(int b=-5;b<=5;b++){
            double from=z+a+.5,to=z+b+.5;
            check(sameSide(true,false,z,from,to)==(a>=0?b>=2:b<=-2),"sealed gate");
            check(sameSide(true,true,z,from,to)&&sameSide(false,false,z,from,to),"free movement");
        }
        check(!sameSide(false,true,0,0,Double.NaN),"out of bounds");
        for(int role=1;role<=3;role++)for(boolean narrow:new boolean[]{false,true})for(int total=1;total<=32;total++){
            for(int i=0;i<total;i++){
                var pos=slot(role,i,total,7,narrow);
                check(Double.isFinite(pos.x()+pos.z())&&pos.z()<=0,"stand behind signal");
                if(narrow)check(Math.abs(pos.x())<1,"bridge room");
                if(role==ARCHERS)check(pos.z()<=-4,"archers behind infantry");
                for(int j=0;j<i;j++){
                    var earlier=slot(role,j,total,7,narrow);
                    check(Math.hypot(pos.x()-earlier.x(),pos.z()-earlier.z())>
                            (role==MOUNTED&&!narrow?2.4:1.25),"crowding");
                }
            }
        }
        check(CAP<=3&&VOLLEY<=80&&COOLDOWN>=10,"bounded signal");
    }
    private static void controls(){
        boolean[] values={false,true};
        for(int group=0;group<=MOUNTED;group++)for(boolean able:values)for(boolean signal:values)
            for(boolean hold:values)for(boolean pursuit:values)for(boolean braced:values){
                var flags=Controls.ranks(group,able,signal,hold,pursuit);
                if(braced)flags=flags.brace();
                var packet=new Controls(flags.bits());
                boolean bows=group==0||group==ARCHERS;
                check(packet.equals(flags)&&packet.activity()==Activity.BATTLE&&packet.bits()<1024,"bad order wire");
                check(packet.orders()==able&&packet.signal()==(able&&signal),"ally was granted commands");
                check(packet.paused()==(able&&signal&&hold)&&packet.braced()==braced,"false stop or brace");
                check(packet.shooters()==(able&&signal&&bows)&&
                    packet.pursuit()==(able&&signal&&pursuit&&!hold&&!bows),"wrong J action");
            }
        for(boolean watching:values)for(boolean done:values)for(boolean ready:values)for(boolean riding:values){
            var p=Controls.arena(watching,done,ready,riding);
            Activity expected=done?Activity.ENDED:watching?Activity.WATCH:!ready?Activity.STAGING:
                riding?Activity.JOUST:Activity.DUEL;
            check(p.arena()&&!p.orders()&&!p.signal()&&p.activity()==expected,"tournament mistaken for battle");
            if(expected==Activity.JOUST)check(p.brace().braced(),"mounted pass");
            else check(!p.brace().braced(),"spectator or foot duellist with stale lance state");
        }
        for(boolean flag:values){
            var visit=Controls.visit(flag);
            check(visit.visit()&&!visit.orders()&&(visit.activity()==Activity.INTERIOR)==flag,"interior darkness");
            check(!visit.brace().braced(),"visit carried an old combat pose");
            for(var exercise:Practice.values()){
                var p=Controls.exercise(exercise,flag);
                check(!p.signal()&&p.orders()==(flag&&exercise!=Practice.BLADE)&&
                    p.activity()==(exercise==Practice.BLADE?Activity.SHIELD:Activity.DRILL),"trainer cue");
            }
        }
        for(int bad:new int[]{-1,15,32,64,128,256,1024,Integer.MAX_VALUE,Controls.visit(true).bits()|16}){
            try{new Controls(bad);throw new AssertionError("invalid tactical report "+bad);}
            catch(IllegalArgumentException expected){n++;}
        }
    }
    public static void main(String[] args){
        authority();floor();controls();
        System.out.println("FIELD_SIGNALS_OK checks="+n);
    }
}
