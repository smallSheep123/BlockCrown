package cn.blockcrown.sim;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.NavalSpeech.Cue.*;

/** Campaign orders, collision events and field results exercise the same
 * transient voice session as the ship entity. No speech in the battle log. */
public final class NavalSpeechChecks {
    private static int checks,saves;
    private static Object gson;
    private static void check(boolean ok,String note){if(!ok)throw new AssertionError(note);checks++;}
    private static String write(Object o)throws Exception{
        return (String)gson.getClass().getMethod("toJson",Object.class).invoke(gson,o);
    }
    private static Campaign read(String json)throws Exception{
        return (Campaign)gson.getClass().getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
    }
    private static Campaign round(Campaign c)throws Exception{
        check(c.mission.valid(c)&&c.naval.valid(c)&&c.roster.valid(c)&&c.company.parole.valid(c),"invalid manifest");
        if(gson==null)return c;
        var d=read(write(c));
        check(d.mission.valid(d)&&d.naval.valid(d)&&d.roster.valid(d)&&d.company.parole.valid(d),"bad reload");
        check(d.gold==c.gold&&d.encounter==c.encounter&&c.random==d.random&&c.time==d.time&&
            write(c.naval).equals(write(d.naval))&&write(c.relations.oar).equals(write(d.relations.oar)),"changed state");
        saves++;return d;
    }
    private static Campaign boat(){
        var c=Campaign.create(143748L);var a=Realm.PLACES[30];c.setFoot(a.bx(),a.bz(),true);
        c.command("speed",4,0);order(c,BUY);return c;
    }
    private static Offer order(Campaign c,int code){
        var q=c.naval.offer(c,code);check(q.enabled(),"order "+code+" "+q.block());
        c.command("naval",q.code(),q.stamp());check(c.naval.valid(c),"bad departure");
        return q;
    }
    private static void voyage(Campaign c,boolean contact){
        if(c.paused&&c.naval.sailing()&&!c.mission.active())c.command("pause",0,0);
        for(int i=0;i<3000&&c.naval.sailing()&&!c.paused;i++)c.tick();
        check(c.mission.active()==contact&&c.naval.sailing()==contact&&c.paused&&
            c.naval.valid(c)&&c.mission.valid(c),"route "+c.time+" "+c.message);
    }
    private static void waitAt(Campaign c,int hours){
        int old=c.time;c.command("wait",hours,0);
        for(int i=0;i<430&&!c.paused;i++)c.tick();
        check(c.time==old+hours*Campaign.PER_HOUR&&c.paused,"departure time");
    }
    private static Campaign chase(int id)throws Exception{
        var c=boat();
        if(id==4)waitAt(c,12);
        order(c,sail(35,TRADE+2));voyage(c,true);
        var calls=c.naval.calls;
        check(c.naval.contact()==id&&calls.available(c)&&
            calls.opening(c).equals(NavalText.line("海寇",id==3?"开口快艇":"开口重弩")),"first encounter");
        int fee=calls.price(c),silver=c.gold,ticket=c.mission.serial;
        check(fee>20,"need a capped purse");
        c.command("hail",ticket,1);c.command("hail",ticket,1);c=round(c);
        var traffic=c.naval.traffic;
        check(c.gold==silver-fee&&traffic.remembers(id)&&!traffic.remembers(7-id)&&traffic.purse(id)==20,
            "recognition and recovered silver must be specific to this cutter");
        voyage(c,false);
        if(id==3)waitAt(c,3);
        order(c,patrol(30,id));voyage(c,true);c=round(c);
        check(c.naval.contact()==id&&!c.naval.calls.available(c)&&c.mission.action==Naval.PATROL&&
            c.naval.calls.opening(c).equals(NavalText.line("海寇",id==3?"再遇快艇":"再遇重弩")),"pursuit");
        return c;
    }
    private static void paid()throws Exception{
        for(int id=3;id<=4;id++)for(int branch=0;branch<3;branch++){
            var c=chase(id);
            int ticket=c.mission.serial,silver=c.gold;
            if(branch==0){
                c.command("withdraw",ticket,NAVAL);c=round(c);
                check(c.naval.traffic.remembers(id)&&c.naval.traffic.purse(id)==20&&
                    c.naval.defeats()==0&&c.gold==silver,"withdrawal before battle cleared recognition");
                continue;
            }
            var d=new NavalDuel(c);var s=new NavalSpeech();long random=c.random;
            int stamp=c.time;
            while(!d.ended()&&d.now()<620){
                int before=d.hooks.left();
                d.step(0,id==3?-1:0,d.canFire(),c.mission.forecast(c));
                var line=NavalSpeech.decode(s.step(c,d,before,7));
                check(line==(d.now()<=70?NavalSpeech.Cue.PATROL:null),"opening duration");
                if(d.now()==9&&branch==1)break;
            }
            check(random==c.random&&stamp==c.time&&c.naval.calls.speech(c).isEmpty(),"field leaked to campaign");
            check(branch==1||d.phase()==NavalDuel.Phase.WON&&d.foe.hp()==0,"ranged victory");
            d.account(c,ticket);
            c.mission.settle(c,branch==1?WITHDRAW:SUCCESS,d.own.hp(),false,new int[4],0,0,new int[4]);
            c=round(c);
            var n=c.naval;
            check(!n.traffic.remembers(id)&&n.traffic.purse(id)==(branch==1?20:0),"memory and purse share lifetime");
            if(branch==1)check(n.defeats()==1&&c.gold==silver&&!n.receipt().contains("追回过路费"),"showed lost money");
            else check(n.victories()==1&&c.gold==silver+28&&n.receipt().contains("含追回过路费 20 银"),"gross prize counted twice");
            c.command("withdraw",ticket,NAVAL);c.command("hail",ticket,1);
            check(c.gold==silver+(branch==1?0:28)&&!n.traffic.remembers(id),"replayed order");
        }
        var c=boat();order(c,sail(35,CONVOY));voyage(c,true);
        check(c.naval.contact()==-1,"anonymous fixture");
        c.command("hail",c.mission.serial,1);voyage(c,false);
        order(c,sail(30,CONVOY));voyage(c,true);c=round(c);
        check(c.naval.calls.opening(c).equals(NavalText.line("海寇",c.naval.heavyRaider(c)?"开口无名重弩":"开口无名"))&&
            !c.naval.traffic.remembers(3)&&!c.naval.traffic.remembers(4)&&
            !c.naval.traffic.remembers(-1)&&c.naval.traffic.purse(-1)==0,"anonymous memory");
    }
    private static void compatibility()throws Exception{
        if(gson==null)return;
        var c=chase(3);
        String json=write(c),traffic=write(c.naval.traffic);
        String provenance="\"paid\":1,\"tolls\":[20,0],";
        check(traffic.contains(provenance),"missing new fields");
        for(String bad:new String[]{"\"paid\":4,\"tolls\":[20,0],","\"paid\":-1,\"tolls\":[20,0],",
            "\"paid\":1,\"tolls\":[21,0],","\"tolls\":[0],","\"tolls\":null,","\"tolls\":[0,1],","\"tolls\":[-1,0],"}){
            var invalid=read(json.replace(traffic,traffic.replace(provenance,bad)));
            check(!invalid.naval.valid(invalid),"accepted "+bad);
        }
        var old=read(json.replace(traffic,traffic.replace(provenance,"")));
        check(old.naval.valid(old)&&!old.naval.traffic.remembers(3)&&old.naval.traffic.purse(3)==0,
            "legacy purse invented recognition");
        var d=new NavalDuel(old);d.step(0,0,false,4);
        check(new NavalSpeech().step(old,d,0,7)==0,"legacy speech");
        int cash=old.gold;
        old.mission.settle(old,SUCCESS,75,true,new int[4],0,0,new int[4]);
        check(old.gold==cash+41&&!old.naval.receipt().contains("追回过路费"),"changed old reward");
        round(old);
        var mixed=read(json.replace(traffic,traffic.replace(provenance,"").replace("\"loot\":[20,0]","\"loot\":[14,0]")));
        var fleet=mixed.naval.traffic;fleet.toll(mixed,3,24);fleet.toll(mixed,3,24);
        check(fleet.purse(3)==6&&fleet.remembers(3),"legacy purse overreported");
        cash=mixed.gold;
        mixed.mission.settle(mixed,SUCCESS,75,false,new int[4],0,0,new int[4]);
        check(mixed.gold==cash+28&&mixed.naval.receipt().contains("含追回过路费 6 银"),"incorrect mixed receipt");
    }
    private static void rescue()throws Exception{
        for(int scenario=0;scenario<5;scenario++){
            var c=boat();waitAt(c,17);
            order(c,listen(35));voyage(c,true);c=round(c);var n=c.naval;
            check(n.responding(),"missing distress signal");
            int ticket=c.mission.serial,cash=c.gold;
            if(scenario==0){
                c.command("withdraw",ticket,NAVAL);
                check(n.calls.speech(c).isEmpty()&&n.defeats()==0&&c.gold==cash,"merchant heard bypass");
                continue;
            }
            var d=new NavalDuel(c);var speech=new NavalSpeech();
            int old=0,count=0,last=-40,hit=0;
            int sail=scenario==1?-1:scenario==2?0:1;
            int initial=d.merchant.hp();
            for(int i=0;i<1300&&!d.ended();i++){
                int before=d.hooks.left();d.step(0,sail,d.canFire(),d.phase()==NavalDuel.Phase.BOARD?0:c.mission.forecast(c));
                int line=speech.step(c,d,before,scenario==4?3:7);
                var cue=NavalSpeech.decode(line);
                if(d.now()==1)check(cue==DISTRESS,"rescue opening");
                if(hit==0&&d.merchant.hp()<initial){
                    hit=d.now();
                    check(cue==STRUCK&&d.merchant.hp()>0,"first hit not reported");
                }
                if(line!=0&&line!=old){
                    check(d.now()-last>=40&&++count<=4,"voice overlap or excess");
                    if(count==3)check(cue==WINDUP,"repeated warning");
                    if(count==4)check(cue==(scenario==4?MISS_SAILOR:MISS_XIAO),"wrong deck for missed throw");
                    last=d.now();
                }
                old=line;
            }
            check(d.phase()==NavalDuel.Phase.WON&&count==(scenario<3?2:4)&&hit>0,"events not observed");
            d.account(c,ticket);
            c.mission.settle(c,scenario==4?WITHDRAW:SUCCESS,d.own.hp(),d.boarded(),new int[4],0,d.merchant.hp(),new int[4]);
            c=round(c);
            boolean safe=scenario==2||scenario==3;
            check(c.naval.calls.speech(c).equals(safe?"船主："+NavalText.line("船主","驰援"):""),
                "rescue outcome "+scenario+" "+c.naval.calls.speech(c));
            check(c.gold==cash+(scenario==4?0:d.boarded()?21:8)&&c.naval.deliveries()==0,"invented escort fee");
        }
    }
    private static void crews(){
        var c=boat();order(c,NavalFleet.BELT);order(c,patrol(35,3));voyage(c,true);
        for(int mask=0;mask<8;mask++){
            check(NavalSpeech.haul(c,NavalDuel.OWN,mask)==((mask&2)!=0?HAND_SHIMAN:HAND_SAILOR),"our manifest");
            check(NavalSpeech.haul(c,NavalDuel.RAIDER,mask)==
                ((mask&1)!=0?FOE_ASU:(mask&2)!=0?FOE_SHIMAN:(mask&4)!=0?FOE_XIAO:FOE_SAILOR),"their manifest");
        }
        for(int mode=0;mode<4;mode++){
            var d=mode==2?new NavalDuel(1,false,96,false,1,3):new NavalDuel(c);
            var speech=new NavalSpeech();int warning=0,miss=0,turn=0,last=0;
            while(d.now()<800&&d.phase()==NavalDuel.Phase.SAIL){
                int before=d.hooks.left();
                boolean hand=mode==0?d.close():mode==3&&miss>0&&d.now()-miss==10;
                int steer=mode==2&&before>0?-1:mode==3&&warning>0&&d.now()-warning>=13&&miss==0?turn:0;
                d.step(steer,mode==2?1:0,hand,4);
                int voice=speech.step(c,d,before,6);
                if(d.hooks.left()==NavalHooks.WINDOW){
                    if(warning==0){check(NavalSpeech.decode(voice)==WINDUP,"windup");warning=d.now();turn=d.hooks.turn();}
                    else check(voice==0,"deferred windup");
                }
                if(d.hooks.missed()&&miss==0){
                    miss=d.now();
                    if(mode==2){
                        check(before>NavalHooks.FLIGHT&&NavalSpeech.decode(voice)==WINDUP,"windup counted as flight");
                        break;
                    }
                    check(NavalSpeech.decode(voice)==MISS_XIAO,"missing throw");
                }
                last=voice;
            }
            if(mode==2){check(miss>warning&&warning>0,"no early break");continue;}
            var hook=d.events().stream().filter(e->e.kind()==NavalDuel.Event.HOOK).findFirst().orElseThrow();
            check(hook.ship()==(mode==1?NavalDuel.RAIDER:NavalDuel.OWN),"grapple attribution");
            check(NavalSpeech.decode(last)==(mode==0?HAND_SHIMAN:mode==1?FOE_SHIMAN:MISS_XIAO),
                "wrong speaker or no cooldown "+mode);
            for(int i=0;i<72;i++){d.step(0,0,false,4);last=speech.step(c,d,0,7);}
            check(last==0,"deferred counterspeech");
        }
    }
    public static void main(String[] args)throws Exception{
        try{gson=Class.forName("com.google.gson.Gson").getConstructor().newInstance();}
        catch(ClassNotFoundException ignore){}
        check(NavalSpeech.decode(0)==null&&NavalSpeech.decode(15)==null,"unknown signal");
        for(var cue:NavalSpeech.Cue.values())
            check(NavalSpeech.decode(cue.id())==cue&&!cue.words.isBlank(),"missing signal");
        check(MISS_XIAO.speaker.equals(ComradeLook.name(2))&&MISS_XIAO.words.equals(NavalText.line("小杵","落空")),"miss speaker");
        check(WEN_ODD.speaker.equals(Roadfolk.ALL[1].name())&&WEN_EVEN.speaker.equals(WEN_ODD.speaker)&&
            WEN_ODD.words.equals(NavalText.line("老温","拢船单"))&&WEN_EVEN.words.equals(NavalText.line("老温","拢船双")),"wen speaker");
        check(HAND_SHIMAN.speaker.equals(ComradeLook.name(1))&&HAND_SHIMAN.words.equals(NavalText.line("石满","拢船")),"hands speaker");
        check(FOE_ASU.speaker.equals(ComradeLook.name(0))&&FOE_SHIMAN.speaker.equals(ComradeLook.name(1))&&
            FOE_XIAO.speaker.equals(ComradeLook.name(2))&&FOE_ASU.words.equals(NavalText.line("阿粟","敌钩"))&&
            FOE_SHIMAN.words.equals(NavalText.line("石满","敌钩"))&&FOE_XIAO.words.equals(NavalText.line("小杵","敌钩")),"hook speakers");
        paid();compatibility();rescue();crews();
        var c=chase(3);c.tales.companion=1;c.tales.links[1].phase=Tales.FRIEND;
        check(NavalSpeech.haul(c,NavalDuel.OWN,7)==WEN_EVEN,"even crossing");
        System.out.println("NAVAL_SPEECH_CHECKS_OK assertions="+checks+" saves="+saves+" cues=14 cap=4 toll=20 legacy="+(gson!=null));
    }
}
