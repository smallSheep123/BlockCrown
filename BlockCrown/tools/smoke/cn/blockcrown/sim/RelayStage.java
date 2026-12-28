package cn.blockcrown.sim;

/** Disposable field and service fixtures. No command score, messages or
 * scripted dialogue is injected into the submitted or displayed order. */
public final class RelayStage {
    private RelayStage(){}
    public static final int X=7025,Z=5236;
    private static void verify(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static Campaign patrol(){
        var c=Campaign.create(143748);
        var town=Realm.PLACES[0];
        c.setFoot(town.bx(),town.bz(),false);
        c.command("speed",4,0);
        c.command("oath",0,0);
        for(var opt:Council.page(c,301).options())if(opt.available()&&(opt.packet()&31)==1){
            c.command("council",301,opt.packet());break;
        }
        verify(c.career.realm==0&&c.career.rank==1,"oath "+c.message);
        for(int i=0;i<8;i++)if(c.domain.hostile(0,i))c.war.peace(c,0,i,112);
        c.time+=7*Campaign.PER_DAY;c.war.lastWeek=WarCouncil.week(c);
        c.war.nations[0].policy=WarCouncil.REST;
        var lord=Dominion.lord(c,0);
        lord.x=c.x;lord.y=c.y;lord.count=22;lord.path.clear();
        lord.readyAt=lord.inactiveUntil=0;lord.intent=Strategy.REST;lord.destination=lord.camp=-1;
        c.command("enrol",c.parties.indexOf(lord),0);
        verify(c.career.attached>=0&&!c.paused,"enrol "+c.message);
        c.career.skirmishes=c.career.missions=2;
        for(var party:c.parties)if(party.kind==1)party.inactiveUntil=c.time+4*Campaign.PER_DAY;
        c.domain.commander(c,lord);
        verify(c.career.duty>=0&&c.career.roadNotice(c).equals(c.message)&&
            c.message.startsWith(Dominion.LORDS[lord.hero]+"："),"departure "+c.message);
        c.paused=true;
        return c;
    }
    public static void travel(Campaign c){
        int target=c.career.duty;
        for(int step=0;step<1400&&c.encounter<0;step++){
            if(c.paused)c.command("pause",0,0);
            c.tick();
        }
        verify(c.encounter==target&&c.career.support(c)>0,"no contact "+c.message);
    }
    /** Remain inside interception distance on both clocks, past ordinary evasion. */
    public static void remain(Campaign c){
        int id=c.career.duty;
        var enemy=c.parties.get(id);
        verify(c.career.passed(id,enemy)&&c.career.attached<0&&c.encounter<0,"order exclusion lost");
        int gold=c.gold,morale=c.morale,expiry=enemy.readyAt,start=c.time;
        c.x=enemy.x;c.y=enemy.y;c.here=-1;
        for(int t=0;t<50;t++)c.advanceOnFoot();
        verify(c.time==start+50&&c.time>c.safeUntil&&c.encounter<0,"passive contact on foot");
        c.command("wait",4,0);
        for(int t=0;t<220&&c.waitUntil>=0;t++)c.tick();
        verify(c.time==start+90&&c.paused&&c.encounter<0&&c.career.passed(id,enemy)
              &&c.career.skirmishes==3&&c.career.missions==2&&c.roll.sieges==0&&c.battles==0
              &&gold==c.gold&&morale==c.morale&&enemy.readyAt==expiry,"evasion "+(c.time-start)+"t "+c.paused+" encounter="+c.encounter+" m="+c.career.missions+" o="+c.career.skirmishes+" sieges="+c.roll.sieges+" silver="+gold+"/"+c.gold+" morale="+morale+"/"+c.morale+" "+c.message);
    }
    public static Campaign army(){
        var c=Campaign.create(143748);
        c.renown=85;c.gold=1850;c.xp=300;c.cargo[0]=20;
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.roster.recruit(c,1,1,1,"征募");
        c.roster.recruit(c,2,1,1,"征募");
        c.roster.recruit(c,3,1,1,"征募");
        for(int id=1;id<=3;id++){
            c.command("promote",id,id==1?1:id==2?3:2);
            verify(ComradeLook.role(c,id-1)==(id==1?1:id==2?3:2),"training "+id+" "+c.message);
        }
        for(var m:c.roster.people(c))m.fights=m.together=3+m.id;
        for(int group=1;group<=3;group++){
            int id=group==1?1:group==2?3:2;
            c.command("lineup",id,c.lineup.ticket(group,Lineup.CHARGE));
            verify(c.lineup.leader(group)==id,"command "+id+" "+c.message);
        }
        verify(c.roster.valid(c)&&c.count()==6,"roster");
        c.setFoot(X,Z,false);
        var foe=Dominion.lord(c,0);
        foe.count=3;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
        c.encounter=c.parties.indexOf(foe);
        verify(c.enemyWing()==null&&c.career.support(c)==0,"unexpected support");
        c.paused=true;
        return c;
    }
}
