package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import static cn.blockcrown.sim.Roster.*;

/** Exercise the packet-facing commands, the field settlement and actual JSON saves. */
public final class RosterChecks {
    private static final SignedEdition KIT=SignedEdition.read("TroopKit","Wardrobe","Campaign","Tales");
    // Stable B rows in the signed soldier manuscript, not translated prefixes.
    private static String line(String key){
        String original=KIT.original("TroopKit",key);
        // 全书一审与触发定稿 §5.4 predates the signed volumes.
        if(key.equals("B043"))original=original.replace("好多米","好多面粉");
        return KIT.text("TroopKit",original);
    }
    private static int assertions,reloads;
    private static Object gson;
    private static Method writer,reader;
    private static void test(boolean ok,String what){
        assertions++;
        if(!ok)throw new AssertionError(what);
    }
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748);
        c.gold=2400;c.xp=500;
        return c;
    }
    private static Campaign reload(Campaign c){
        if(gson==null)return c;
        try{
            String json=(String)writer.invoke(gson,c);
            Campaign d=(Campaign)reader.invoke(gson,json,Campaign.class);
            test(d.roster.valid(d),"invalid roster on load");
            test(!d.roster.upgradeLegacy(d),"modern save treated as an old one");
            test(json.equals(writer.invoke(gson,d)),"roster changed after save");
            reloads++;
            return d;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Roster.Man man(Campaign c,int id){return c.roster.get(c,id);}
    private static void consistent(Campaign c){
        test(c.roster.valid(c),"invalid records");
        int[] ready=new int[4],ward=new int[4],paid=new int[4];
        var ids=new HashSet<Integer>();
        var field=new HashSet<Integer>();
        int[][] posts=new int[c.sites.size()][4];
        for(int arm=0;arm<4;arm++)for(int seat=0;seat<c.troops[arm];seat++){
            var m=c.roster.slot(c,arm,seat);
            var look=ComradeLook.slot(c,arm,seat);
            test(m!=null&&look.number()==m.id&&look.member()==m.member&&m.status==READY&&
                m.role==arm&&field.add(m.id),"wrong field identity");
        }
        for(Man m:c.roster.people(c)){
            test(ids.add(m.id)&&m.name!=null&&!m.name.isBlank()&&m.visage(c)!=0,"identity collision");
            if(m.status==READY){ready[m.role]++;test(field.contains(m.id),"lost active seat");}
            if(m.member<0&&m.status==WOUNDED)ward[m.role]++;
            if(m.status==READY||m.member>=0&&m.status==WOUNDED)paid[m.role]++;
            if(m.member>=0)test(m.member==m.id-1&&c.roll.status(m.member)==m.status&&
                ComradeLook.role(c,m.member)==m.role&&ComradeLook.name(m.member).equals(m.name)&&
                ComradeLook.visage(c.seed,m.member)==m.visage(c)&&ComradeLook.face(c.seed,m.member)==m.face(c),"cohort divergence");
        }
        for(Man m:c.roster.history(c)){
            test(ids.add(m.id)&&m.member<0,"duplicate archived or posted man");
            if(m.status==POSTED)test(++posts[m.post][m.role]<=c.sites.get(m.post).watch[m.role],"phantom garrison");
            else test((m.status==DEAD||m.status==LEFT)&&m.left>0,"invented departure");
        }
        test(Arrays.equals(c.troops,ready)&&Arrays.equals(c.company.wounded,ward),"ledger /= real totals");
        int payroll=c.stories.retainer(c);
        for(int role=0;role<4;role++){
            test(c.company.paid(c,role)==paid[role],"paid ranks disagree with muster");
            payroll+=paid[role]*TroopKit.pay(role,c.company.uses(role));
        }
        test(c.wages()==payroll,"kit preview disagrees with daily payroll");
        test(c.roster.slot(c,0,c.troops[0])==null&&c.roster.get(c,-1)==null,"missing unit invented");
    }
    private static void training(){
        var c=fresh();long rng=c.random;
        int recruits=c.sites.get(0).recruits;
        for(int i=1;i<=3;i++)test(man(c,i).joined==1&&man(c,i).origin==0&&man(c,i).fights==0,"village origins");
        c.time+=Campaign.PER_DAY*3;
        c.command("hire",3,0);
        test(c.count()==6&&c.company.occupied(c)==6&&c.gold==2400-3*Campaign.HIRE&&
            c.sites.get(0).recruits==recruits-3,"volunteers and pay");
        var six=man(c,6);
        test(six.joined==4&&six.origin==0&&six.source.equals("招募")&&six.id==6,"recruit record");
        int face=six.visage(c);
        c.command("issue",2,1);
        int xp=c.xp,silver=c.gold;
        c.command("promote",6,2);
        test(c.xp==xp-Campaign.XP[2]&&c.gold==silver-c.trainingPrice(2)&&c.trained==1&&
            six.role==2&&six.promoted==4&&six.visage(c)==face&&c.company.uses(six.role)&&
            c.message.contains(six.name)&&c.roster.slot(c,2,0).id==6,"individual archer");
        c.command("promote",6,3);c.command("promote",55,3);c.command("promote",0,1);
        c.command("promote",Integer.MAX_VALUE,Integer.MIN_VALUE);
        test(c.trained==1&&six.role==2&&c.count()==6,"stale promotion");
        c.command("upgrade",1,2);
        test(man(c,4).role==1&&man(c,5).role==1&&man(c,1).role==0,"comrades promoted first");
        c.command("promote",3,3);
        test(ComradeLook.role(c,2)==3&&ComradeLook.role(c,0)==0&&c.message.contains("小杵"),"selected comrade");
        c.command("hire",1,0);c.command("upgrade",2,2);
        test(man(c,7).role==2&&man(c,1).role==2&&man(c,2).role==0&&c.message.contains("阿粟"),"batch did not identify comrade");
        c.gold=0;c.command("promote",2,3);
        test(man(c,2).role==0&&!c.roster.reason(c,2,3).isEmpty(),"unpaid upgrade");
        c.gold=200;c.xp=0;c.command("promote",2,1);
        test(man(c,2).role==0&&c.gold==200,"no experience");
        test(c.random==rng,"identity generation consumed campaign RNG");
        consistent(reload(c));
    }
    private static void payroll(){
        var c=fresh();
        c.command("hire",3,0);
        for(int id:new int[]{2,4,5,6})c.command("promote",id,id==4?2:1);
        c.command("issue",1,1);c.command("issue",2,1);
        test(c.wages()==14&&c.company.paid(c,1)==3&&c.company.paid(c,2)==1,"new kit pay");
        c.intercept(foe(c));
        c.roster.field(new int[]{2,4,5,6},new int[]{2,4},null);
        c.finishBattle(true,new int[]{0,1,1,0},0,0);
        c=reload(c);consistent(c);
        test(c.troops[1]==2&&c.company.paid(c,1)==3&&c.company.paid(c,2)==0&&c.wages()==11,
            "wounded comrade and ordinary patient on different payrolls");
        int preview=c.wages()-c.company.paid(c,1);
        c.command("issue",1,0);
        test(c.wages()==preview&&preview==8&&c.company.extra(c)==0,"unequipped wounded veteran");
        c.command("issue",1,1);
        test(c.wages()==11&&c.company.extra(c)==2,"paid wounded counted towards combat strength");
        c.tales.companion=2;c.stories.appoint(2);
        test(c.wages()==12&&c.stories.retainer(c)==1,"officer retainer outside troop payroll");
        consistent(c);
        c.command("treat",0,0);
        test(c.wages()==15&&c.company.paid(c,2)==1,"recovered archer omitted from payroll");
        c.sites.get(0).lord=Dominion.HOLDER;
        c.command("post",5,1);
        test(c.wages()==12&&c.company.paid(c,1)==2,"posted infantry still paid");
        test(c.company.paid(c,-1)==0&&c.company.paid(c,4)==0,"unknown troop paid");
        consistent(reload(c));
    }
    private static int foe(Campaign c){
        for(int i=0;i<c.parties.size();i++){
            var p=c.parties.get(i);
            if(p.kind==1&&p.count>0)return i;
        }
        throw new AssertionError("no bandits");
    }
    private static void battle(){
        var c=fresh();
        c.command("hire",4,0);
        c.command("promote",4,2);c.command("promote",7,2);
        int face=man(c,7).visage(c),before=c.company.occupied(c);
        c.intercept(foe(c));
        c.command("promote",5,3);
        test(man(c,5).role==0,"field promotion");
        c.roster.field(new int[]{3,4,6,7,7,-1},new int[]{3,7,6},new int[]{1,2,0,1,40,50});
        c.finishBattle(true,new int[]{2,0,1,0},5,0);
        test(man(c,3).status==WOUNDED&&man(c,3).wounds==1&&man(c,3).fights==1&&man(c,3).kills==1,"comrade injury");
        test(man(c,1).fights==0&&man(c,2).fights==0&&man(c,5).fights==0,"absent men fought");
        test(man(c,4).fights==1&&man(c,4).kills==2&&man(c,4).status==READY,"surviving bowman");
        test(man(c,6).wounds==1&&man(c,7).status==WOUNDED&&man(c,7).wounds==1&&man(c,7).kills==1&&
            c.company.injured(c)==3&&c.company.occupied(c)==before,"anonymous injury");
        c.command("promote",6,3);
        test(man(c,6).role==0,"wounded promoted");
        test(remembered(c).isEmpty(),"wounded counted as dead");
        c=reload(c);
        int silver=c.gold;
        c.command("treat",0,0);
        test(c.gold==silver-18&&man(c,6).returns==1&&man(c,7).returns==1&&man(c,7).visage(c)==face&&
            man(c,7).lastReturn==c.day()&&man(c,3).status==WOUNDED,"medical care or duplicate recovery");
        c.time+=7*Campaign.PER_DAY;c.roll.cohort.day(c);
        test(man(c,3).status==READY&&man(c,3).wounds==1&&man(c,3).returns==1,"comrade recovery");
        c.roster.field(new int[]{4,6,7},new int[]{4},null);
        c.roll.operationLoss(c,false,new int[]{0,0,1,0},0);
        test(man(c,4).status==DEAD&&man(c,4).left==c.day()&&man(c,4).fights==2&&man(c,7).status==READY,"wrong ordinary death");
        c.roster.field(new int[0],new int[0],null);
        c.roll.operationLoss(c,true,new int[4],0);
        test(man(c,7).fights==2,"peaceful encounter gave practice");
        c.roll.operationLoss(c,true,new int[4],0);
        test(man(c,7).fights==3&&man(c,1).fights==1&&man(c,4).fights==2,"stale field list");
        consistent(reload(c));
        c=fresh();
        c.command("hire",3,0);
        c.intercept(foe(c));
        c.command("auto",0,0);
        test(c.battles==1,"auto settlement");
        for(int id=1;id<=6;id++)test(man(c,id).fights==1&&man(c,id).kills==0,"auto kill or missing deployment");
        consistent(reload(c));
    }

    private static void posting(){
        Campaign c=fresh();
        c.command("hire",3,0);
        c.command("promote",5,1);
        int who=man(c,5).visage(c);
        c.command("post",5,1);
        test(man(c,5).status==READY,"non-owned fief");
        var home=c.sites.get(0);home.lord=Dominion.HOLDER;
        int watch=home.watch[1];
        c.command("post",2,1);
        test(man(c,2).status==READY&&c.count()==6,"posted a comrade");
        c.command("post",5,1);c.command("post",5,1);
        test(man(c,5).status==POSTED&&man(c,5).post==0&&c.count()==5&&home.watch[1]==watch+1,"one click posted twice");
        c=reload(c);home=c.sites.get(0);
        c.here=1;c.sites.get(1).lord=Dominion.HOLDER;
        c.command("post",5,-1);
        test(man(c,5).status==POSTED,"remote recall");
        c.here=0;
        c.time+=Campaign.PER_DAY;
        c.command("post",5,-1);
        test(man(c,5).status==READY&&man(c,5).returns==1&&man(c,5).joined==1&&man(c,5).lastReturn==2&&
            man(c,5).visage(c)==who&&home.watch[1]==watch&&c.count()==6,"lost recall history");
        c.command("garrison",1,1);c.command("garrison",1,-1);
        test(man(c,5).returns==2&&home.watch[1]==watch&&c.count()==6,"legacy post");
        c.command("post",5,1);
        c.domain.evacuate(c,0);
        int refuge=man(c,5).post;
        test(refuge>0&&man(c,5).status==POSTED&&c.sites.get(refuge).watch[1]>0,"evacuation split identity");
        c.sites.get(refuge).lord=Dominion.HOLDER;c.here=refuge;c.command("garrison",1,-1);
        test(man(c,5).status==READY&&man(c,5).returns==3&&man(c,5).visage(c)==who,"evacuated veteran lost");
        c.here=0;
        home.watch[3]=1;c.command("garrison",3,-1);
        test(man(c,7).source.equals("调自驻军")&&man(c,7).returns==0&&man(c,7).joined==2&&man(c,7).origin==0,"local volunteer");
        c.command("post",7,1);
        home.watch[3]=0;c.roster.reconcile(c,0,true);
        c.command("post",7,-1);
        test(man(c,7).status==DEAD&&man(c,7).fights==1&&home.watch[3]==0&&c.troops[3]==0,"dead guard recalled");
        c.command("post",4,1);
        c.domain.conquer(c,0,2,-1,4);
        test(man(c,4).status==LEFT&&man(c,4).post==-1&&c.sites.get(0).watch[0]==4,"enemy inherited identity");
        test(remembered(c).size()==1,"lost post added to memorial");
        consistent(reload(c));
    }
    private static Object read(Object owner,String key){
        try{
            var field=owner.getClass().getDeclaredField(key);
            field.setAccessible(true);
            return field.get(owner);
        }catch(ReflectiveOperationException broken){throw new AssertionError(broken);}
    }
    private static java.util.List<?> remembered(Campaign c){
        return (java.util.List<?>)read(c.compact.congress.ending,"losses");
    }
    private static void remembered(Campaign c,int at,int id,int site,int together,boolean nearby){
        var rows=remembered(c);
        test(rows.size()>at,"missing loss "+id);
        var loss=rows.get(at);
        var man=man(c,id);
        test(man.status==DEAD&&man.member<0&&man.name.equals(read(loss,"name")),"wrong memorial identity");
        test(man.together==together&&read(loss,"together").equals(together),"joint service count");
        test(read(loss,"site").equals(site)&&read(loss,"nearby").equals(nearby),"wrong memorial geography");
    }
    private static void memorial(){
        Campaign c=fresh();c.command("hire",2,0);
        c.roster.field(new int[]{4},new int[0],null);
        c.roll.operationLoss(c,true,new int[4],0);
        c=reload(c);
        c.here=-1;c.x=c.sites.get(10).x+4;c.y=c.sites.get(10).y+2;
        c.intercept(foe(c));
        c.roster.field(new int[]{5,4},new int[]{4,5},null);
        c.finishBattle(false,new int[]{2,0,0,0});
        c=reload(c);
        test(remembered(c).size()==2,"road loss count");
        remembered(c,0,4,10,2,true);
        remembered(c,1,5,10,1,true);
        c=fresh();c.command("hire",2,0);c.sites.get(0).lord=Dominion.HOLDER;
        c.command("post",4,1);c.command("post",5,1);
        c.here=1;
        c.roster.reconcile(c,0,true);
        test(man(c,4).fights==1&&man(c,4).together==0,"hero at two castles simultaneously");
        c.roster.overrun(c,0);
        c=reload(c);
        test(man(c,5).fights==2&&remembered(c).size()==2,"remote garrison service lost");
        remembered(c,0,5,0,0,false);
        remembered(c,1,4,0,0,false);

        c=fresh();c.command("hire",1,0);
        c.career.realm=0;c.career.rank=4;c.career.patron=0;
        c.here=1;var town=c.sites.get(1);town.lord=Dominion.HOLDER;
        c.x=town.x;c.y=town.y;
        c.command("post",4,1);
        test(man(c,4).post==1,"defender not posted");
        var invader=Dominion.lord(c,4);invader.camp=1;invader.x=c.x;invader.y=c.y;
        c.intercept(c.parties.indexOf(invader));
        test(c.defence()==1,"relief action not at the post");
        c.finishBattle(true,new int[4],0,0,new Campaign.WallReport(town.watch.clone(),2,0,false));
        c=reload(c);
        remembered(c,0,4,1,1,false);
        test(man(c,4).fights==1,"joint defence counted twice");

        c=fresh();c.command("hire",1,0);
        test(c.mission.begin(c,FieldMission.GATEHOUSE,1,36),"operation stage");
        c.roster.field(new int[]{4},new int[]{4},null);
        c.roll.operationLoss(c,false,new int[]{1,0,0,0},0);
        remembered(c,0,4,36,1,false);
        c=fresh();c.command("hire",1,0);c.here=-1;c.x=c.sites.get(7).x+3;c.y=c.sites.get(7).y-2;
        c.mission.type=FieldMission.ESCORT;c.mission.site=4;
        c.mission.chapter=ChapterBattle.create(c,ChapterBattle.SHIP,0);
        c.roster.field(new int[]{4},new int[]{4},null);
        c.roll.operationLoss(c,false,new int[]{1,0,0,0},0);
        remembered(c,0,4,7,1,true);
    }
    private static void watchmen(){
        Campaign c=fresh();
        c.command("hire",4,0);
        for(int id=4;id<=7;id++)c.command("promote",id,1);
        c.command("issue",1,1);
        c.sites.get(0).lord=Dominion.HOLDER;
        c.command("post",7,1);
        c.career.realm=0;c.career.rank=4;c.career.patron=0;
        var keep=c.sites.get(1);
        c.here=1;keep.lord=Dominion.HOLDER;c.x=keep.x;c.y=keep.y;keep.watch[1]=4;
        c.command("post",4,1);c.command("post",5,1);
        c=reload(c);
        test(c.sites.get(1).watch[1]==6&&c.roster.postedSlot(c,1,1,0).number()==4&&
            c.roster.postedSlot(c,1,1,1).number()==5&&c.roster.postedSlot(c,1,1,2)==null&&
            c.roster.postedSlot(c,1,1,6)==null&&c.roster.postedSlot(c,1,0,0)==null&&
            c.roster.postedSlot(c,0,1,0).number()==7&&ComradeLook.slot(c,1,0).number()==6,
            "watch, road and anonymous guards share identities");
        int face=man(c,5).visage(c),ready=c.count(),wages=c.wages();
        for(int attempt=0;attempt<2;attempt++){
            var invader=Dominion.lord(c,4+attempt);invader.camp=1;invader.x=c.x;invader.y=c.y;
            c.intercept(c.parties.indexOf(invader));
            test(c.defence()==1,"not a relief battle");
            // One travelling infantryman and two guards. The first posted
            // infantryman falls in round one, an anonymous guard in round two.
            if(attempt==0)c.roster.field(new int[]{6,4,5,7},new int[]{4},new int[]{3,2,1,9});
            else c.roster.field(new int[]{6,5},new int[0],new int[]{1,2});
            var wall=new Campaign.WallReport(new int[]{0,1,0,0},1,0,false);
            c.finishBattle(true,new int[4],0,0,wall);
            c.finishBattle(true,new int[4],0,0,wall);
            test(c.roster.deployment()==null,"field report leaked");
            c=reload(c);
            test(c.count()==ready&&c.wages()==wages&&c.company.injured(c)==0&&
                c.sites.get(1).watch[1]==5-attempt,"double-billed a watch casualty");
            test(man(c,4).status==DEAD&&man(c,4).fights==1&&man(c,4).kills==2,"anonymous guard hid a named loss");
            uniform(c,4,c.sites.get(1).faction,false);
            uniform(c,5,-1,false);
            remembered(c,0,4,1,1,false);
            test(man(c,5).status==POSTED&&man(c,5).kills==1+2*attempt&&man(c,5).fights==attempt+1&&
                man(c,5).together==attempt+1&&c.roster.postedSlot(c,1,1,0).number()==5,"surviving guard");
            test(man(c,6).status==READY&&man(c,6).kills==3+attempt&&man(c,6).fights==attempt+1&&
                man(c,7).fights==0&&man(c,7).kills==0,"credit leaked across formations or posts");
        }
        c.command("post",5,-1);
        test(man(c,5).status==READY&&man(c,5).visage(c)==face&&man(c,5).kills==3&&
            man(c,5).fights==2&&c.wages()==wages+TroopKit.pay(1,true),"lost a posted veteran's history or kit");
        consistent(reload(c));
    }
    private static void oldAndAway(){
        Campaign c=fresh();
        c.command("hire",2,0);c.command("promote",1,2);
        c.roster.field(new int[]{1,2,3,4,5},new int[]{2,5},new int[]{5,0,0,0,1});
        c.roll.operationLoss(c,true,new int[]{2,0,0,0},2);
        c.time+=Campaign.PER_DAY*2;
        int[] counts=c.troops.clone(),ward=c.company.wounded.clone();
        c.roster=new Roster();
        test(c.roster.valid(c)&&c.roster.upgradeLegacy(c)&&!c.roster.upgradeLegacy(c),"old save initialization");
        for(var m:c.roster.people(c))test(m.joined==0&&m.origin==-1&&m.fights==0&&m.kills==0&&m.wounds==0&&
            m.source.equals("旧册未记"),"invented old history");
        test(man(c,1).role==2&&man(c,2).status==WOUNDED&&Arrays.equals(counts,c.troops)&&Arrays.equals(ward,c.company.wounded),
            "legacy cohorts or totals mutated");
        c=reload(c);c.company.day(c,true);
        test(c.company.injured()==0&&man(c,5).returns==1&&man(c,5).joined==0,"unknown veteran changed origins");
        c.command("council",350,Council.page(c,350).options()[0].packet());
        test(man(c,1).status==HOME&&man(c,1).left==c.day(),"no home day");
        c.command("council",350,Council.page(c,350).options()[0].packet());
        test(man(c,1).returns==1&&man(c,1).status==READY&&man(c,1).role==2,"homecoming");
        int left=c.roster.slot(c,0,c.troops[0]-1).id;
        c.roll.cohort.absent(c);
        test(man(c,left).status==LEFT&&man(c,left).left==c.day(),"ordinary departure");
        c.command("hire",1,0);
        test(man(c,6).joined==c.day()&&man(c,6).id>left,"reused a departed identity");
        consistent(reload(c));
    }
    private static void uniform(Campaign c,int id,int side,boolean issued){
        var m=man(c,id);
        test(m.hasUniform()==(side>=0)&&m.uniformSide()==side&&m.uniformIssued()==issued,
            "wrong departure kit "+id+" side "+m.uniformSide()+" issued "+m.uniformIssued());
    }
    private static void departures()throws ReflectiveOperationException{
        var c=fresh();
        c.command("hire",1,0);
        c.command("issue",0,1);
        // The first unprotected rout for this seed yields one captive,
        // one fallen comrade, one wounded comrade and a dead ordinary levy.
        c.gear.color=0;
        c.roster.field(new int[]{1,2,3,4},new int[]{1,2,3,4},null);
        c.roll.cohort.casualties(c,false,new int[]{4,0,0,0},false);
        test(man(c,1).status==CAPTURED&&man(c,2).status==DEAD&&man(c,3).status==WOUNDED&&
            man(c,4).status==DEAD,"departure fixture");
        c.command("issue",0,0);
        c.gear.color=Dominion.CROWN;
        c=reload(c);
        for(int id:new int[]{1,2,4})uniform(c,id,0,true);
        uniform(c,3,-1,false);
        if(gson!=null){
            // Load the same ledger without either new integer. The bearer may
            // have served another faction and kit at an unknown point in time.
            String json=(String)writer.invoke(gson,c);
            String prior=json.replaceAll("\"(uniform|enlistedAtPost)\":[0-9]+,","");
            test(!prior.contains("\"uniform\"")&&!prior.contains("\"enlistedAtPost\""),"old field fixture");
            Campaign old=(Campaign)reader.invoke(gson,prior,Campaign.class);
            test(old.roster.valid(old)&&!old.roster.upgradeLegacy(old),"old departures rejected");
            old.time+=28*Campaign.PER_DAY;old.roll.cohort.day(old);
            old=reload(old);
            for(int id=1;id<=4;id++)uniform(old,id,-1,false);
            ServiceSteps.pick(old,350,4);
            ServiceSteps.pick(old,350,1);
            uniform(reload(old),1,Dominion.CROWN,false);
            uniform(old,2,-1,false);
        }
        c.time+=28*Campaign.PER_DAY;
        c.roll.cohort.day(c);
        test(man(c,1).status==HOME&&man(c,3).status==READY,"captive and wound clocks");
        uniform(c,1,0,true);
        ServiceSteps.pick(c,350,4);
        test(man(c,1).status==READY,"missing former captive");
        uniform(c,1,-1,false);
        ServiceSteps.pick(c,350,1);
        c=reload(c);
        uniform(c,1,Dominion.CROWN,false);
        uniform(c,2,0,true);uniform(c,4,0,true);
        consistent(c);
        c=fresh();c.command("hire",1,0);
        c.gear.color=6;c.roll.cohort.absent(c);
        c.command("issue",0,1);c.gear.color=7;
        test(man(c,4).status==LEFT,"ordinary desertion");
        uniform(reload(c),4,6,false);
        c=fresh();c.command("issue",1,1);
        var post=c.sites.get(0);
        post.lord=Dominion.HOLDER;post.watch[1]=0;
        c.career.story=8;c.command("reply",8,1);
        c.domain.conquer(c,0,3,6,2);
        c=reload(c);
        for(int id=4;id<=6;id++){
            test(man(c,id).status==LEFT&&man(c,id).joined==0&&man(c,id).enlistedAtPost==1,
                "lost fort invented travelling duty");
            uniform(c,id,0,false);
        }
        c=fresh();c.command("hire",1,0);c.sites.get(0).lord=Dominion.HOLDER;c.command("post",4,1);
        c.sites.get(0).watch[0]=0;
        c.roster.upgradeLegacy(c);
        test(man(c,4).status==LEFT&&man(c,4).left==0,"stale garrison got an invented date");
        uniform(reload(c),4,-1,false);
    }
    private static void rolls(){
        Campaign c=fresh();
        c.time+=Campaign.PER_DAY;
        c.career.story=10;c.command("reply",10,0);
        test(c.troops[2]==2&&man(c,4).joined==2&&man(c,4).source.equals("他记得那枚腰牌"),"old letter");
        c.sites.get(0).lord=Dominion.HOLDER;
        int old=c.sites.get(0).watch[1];c.career.story=8;c.command("reply",8,1);
        test(man(c,6).status==POSTED&&man(c,8).post==0&&c.sites.get(0).watch[1]==old+3,"paid guards");
        test(man(c,6).enlistedAtPost==2&&man(c,6).joined==0&&man(c,6).returns==0,"stationed guard followed");
        c=reload(c);c.time+=2*Campaign.PER_DAY;
        c.command("post",6,-1);
        test(man(c,6).status==READY&&man(c,6).role==1&&man(c,6).joined==4&&man(c,6).enlistedAtPost==2&&
            man(c,6).returns==0&&man(c,6).lastReturn==0&&talk(c,6).equals(line("B051")),"first watch detail");
        c.command("post",6,1);c.time+=Campaign.PER_DAY;c.command("garrison",1,-1);
        test(man(c,6).status==READY&&man(c,6).joined==4&&man(c,6).returns==1&&man(c,6).lastReturn==5,
            "veteran letter");
        consistent(reload(c));
        for(int round=0;round<45;round++){
            c.roster.recruit(c,0,1,0,"招募");
            c.roll.cohort.absent(c);
        }
        test(c.roster.history(c).size()==34&&c.roster.people(c).size()==6,"archive grew unbounded");
        for(var m:c.roster.history(c))test(m.hasUniform()==(m.status==LEFT),"lost uniform at archive limit");
        consistent(reload(c));
        // The other two men have still never travelled with the player.
        c.domain.evacuate(c,0);
        c=reload(c);
        int refuge=man(c,8).post;
        test(refuge>0&&man(c,8).enlistedAtPost==2&&man(c,8).joined==0,"evacuation counted as following");
        c.here=refuge;c.sites.get(refuge).lord=Dominion.HOLDER;
        c.command("garrison",1,-1);
        test(man(c,8).status==READY&&man(c,8).joined==5&&man(c,8).lastReturn==0&&
            man(c,8).returns==0&&man(c,8).origin==0,"first transfer from refuge");
        consistent(reload(c));
    }
    private static String talk(Campaign c,int id){return TroopKit.talk(c,man(c,id));}
    private static void wishes(){
        Campaign c=fresh();c.morale=68;
        int[] preference={3,1,2};
        for(int i=0;i<3;i++){
            Man who=man(c,i+1);
            int role=preference[i],before=c.morale;
            test(TroopKit.wish(who)==role&&TroopKit.wishTalk(who).contains(Campaign.UNITS[role]),"wrong preference "+i);
            c.command("promote",who.id,role);
            test(c.morale==before+3&&c.message.equals(who.name+"如愿编入"+Campaign.UNITS[role]+"，士气 +3 点"),
                "individual wish "+i+" · "+c.message);
            test(TroopKit.wish(who)<0&&TroopKit.wishTalk(who).isEmpty(),"promoted comrade still wants training");
            c.command("promote",who.id,role);
            test(c.morale==before+3,"repeated morale");
        }
        c=reload(c);c.command("promote",2,1);
        test(c.morale==77,"wish replay after load");
        c=fresh();int before=c.morale;c.command("promote",2,2);
        test(c.morale==before&&man(c,2).role==2,"unwanted appointment charged morale");
        c=fresh();before=c.morale;c.command("upgrade",1,2);
        test(man(c,2).role==1&&c.morale==before,"batch granted wish");
        c=fresh();before=c.morale;c.command("upgrade",3,1);
        test(man(c,1).role==3&&c.morale==before,"batch of one granted wish");
        c=fresh();c.morale=99;c.command("promote",2,1);
        test(c.morale==100,"morale cap");
        test(TroopKit.head(2,true).equals(KIT.text("TroopKit","射手兜帽"))&&TroopKit.wrap(2,true).equals(KIT.text("TroopKit","猎人披肩"))&&
            Wardrobe.PIECES[3][1].equals(KIT.text("Wardrobe","猎人兜帽"))&&TroopKit.wrap(2,false).equals(Wardrobe.PIECES[3][0]),
            "archer labels leaked to other equipment");
    }
    private static void call(){
        String hint=KIT.text("Campaign","。打开军旅故事，")+KIT.text("Campaign","第一次点名待答复");
        for(boolean manual:new boolean[]{false,true})for(boolean win:new boolean[]{false,true}){
            Campaign c=fresh();ServiceSteps.enrol(c);
            if(manual){
                c.tales.companion=0;c.tales.links[0].phase=Tales.FRIEND;
                c.tales.links[0].trust=12;c.stories.joined(0);
            }
            int i=foe(c);c.parties.get(i).count=win?1:75;
            c.intercept(i);
            if(manual)c.finishBattle(win,new int[4],0,0,null,new FieldDeeds(1,0,0,0,-1,-1));
            else c.command("auto",0,0);
            test(c.battles==1&&c.victories==(win?1:0)&&c.roll.rollPending()&&c.message.endsWith(hint)&&
                c.message.contains("阵亡 0 人")&&!c.message.contains(KIT.text("Tales","。按 P 打开人物簿，办完托付可邀旅伴同行"))&&!c.message.contains(KIT.text("Tales","有话要说，按 P 打开人物簿")),
                "missing or inflated first report "+manual+" / "+win+" · "+c.message);
            test(c.count()+c.company.injured(c)==3&&remembered(c).isEmpty(),"a fictional fourth seat");
            if(manual)test(c.tales.pending(0),"companion task erased by notice");
            c=reload(c);c.intercept(foe(c));c.finishBattle(true,new int[4]);
            test(c.roll.rollPending()&&!c.message.contains(hint),"repeated notification while pending");
        }
        String[] answer={"",line("B037"),line("B040"),line("B043")};
        for(int n=1;n<=3;n++){
            Campaign c=fresh();ServiceSteps.enrol(c);
            c.intercept(foe(c));c.finishBattle(true,new int[4]);
            ServiceSteps.pick(c,MusterRoll.ROLL,n);
            c=reload(c);c.cargo[0]=20;
            test(c.roll.rollDecision()==n&&talk(c,1).equals(answer[n]),"roll answer lost "+n+" · "+talk(c,1));
            c.command("promote",1,2);
            test(talk(c,1).equals(line("B031")),"promotion lost to roll");
            c.time+=7*Campaign.PER_DAY;
            test(talk(c,1).equals(answer[n]),"promotion never expired");
            c.career.rank=2;c.here=-1;
            test(talk(c,1).equals(line("B013")),"outgrown first roll");
        }
        Campaign c=fresh();
        c.intercept(foe(c));c.finishBattle(true,new int[4]);
        test(!c.roll.rollPending()&&!c.message.contains(hint)&&c.message.contains(KIT.text("Tales","。按 P 打开人物簿，办完托付可邀旅伴同行")),"freelancer got military duty");
        ServiceSteps.enrol(c);c.intercept(foe(c));c.finishBattle(false,new int[4]);
        test(c.message.endsWith(hint),"veteran before oath missed first roll");
        c=fresh();c.storyVersion=0;c.career.rank=1;c.career.realm=0;c.roll.migrate(c);
        ServiceSteps.pick(c,MusterRoll.RECORD,2);
        test(c.roll.rollDecision()==0&&talk(c,1).equals(line("B013")),"recalled ledger granted a false conversation");
    }
    private static void comrades(){
        Campaign h=fresh();h.cargo[0]=20;
        for(int level:new int[]{2,3,5,6,7}){
            h.career.rank=level;h.here=0;
            test(talk(h,1).equals(line("B019"))&&talk(h,2).equals(line("B020"))&&
                talk(h,3).equals(line("B021")),"home over rank "+level);
        }
        h.here=1;h.career.realm=Dominion.CROWN;
        int prior=h.sites.get(h.here).faction;
        h.sites.get(h.here).faction=Dominion.CROWN;
        test(talk(h,1).equals(line("B022"))&&talk(h,2).equals(line("B023"))&&
            talk(h,3).equals(line("B024")),"crown replies");
        h.sites.get(h.here).faction=prior;
        test(h.compact.decrees.seat(h)<0&&talk(h,1).equals(KIT.text("TroopKit","宫丢了，锅我给背出来了。快来，先吃口热的。"))&&
            talk(h,2).equals(line("B023"))&&talk(h,3).equals(line("B024")),"lost royal court");
        h.sites.get(4).faction=Dominion.CROWN;
        test(talk(h,1).equals(line("B022")),"royal court restored");
        h.command("promote",2,1);
        test(talk(h,2).equals(line("B029")),"crown masked new rank");
        h.here=0;
        test(talk(h,2).equals(line("B029")),"home masked new rank");
        h.time+=7*Campaign.PER_DAY;
        test(talk(h,2).equals(line("B020")),"home never returned");
        int owner=h.sites.get(0).faction;
        h.domain.war(Dominion.CROWN,owner,true);
        test(talk(h,1).equals(line("B022"))&&talk(h,2).equals(line("B023"))&&
            talk(h,3).equals(line("B024")),"enemy homecoming");
        h.compact.decrees.pass[owner]=h.day()+1;
        test(talk(h,2).equals(line("B020")),"authorized homecoming");
        h.domain.siege=1;
        test(talk(h,2).equals(line("B023")),"army laying siege");
        h.domain.siege=-1;
        var besieger=Dominion.lord(h,0);
        besieger.camp=0;
        test(talk(h,2).equals(line("B023")),"besieged hometown");
        besieger.camp=-1;
        h.war.burn(h,0,1);
        test(talk(h,2).equals(line("B023")),"burned hometown");
        h.time+=Campaign.PER_DAY;
        test(talk(h,2).equals(line("B023")),"expired safe passage");
        h.domain.war(Dominion.CROWN,owner,false);
        test(talk(h,2).equals(line("B020")),"home at peace");
        Campaign c=fresh();c.career.rank=5;c.cargo[0]=20;
        c.roll.operationLoss(c,true,new int[]{1,0,0,0},2);
        test(talk(c,2).isEmpty()&&TroopKit.wish(man(c,2))<0,"talked to the infirmary");
        c.time+=7*Campaign.PER_DAY;c.roll.cohort.day(c);
        test(man(c,2).lastRecovery==c.day(),"wound release reason missing");
        c=reload(c);c.cargo[0]=0;
        test(talk(c,2).equals(line("B005")),"recovery below hunger");
        c.time+=6*Campaign.PER_DAY;
        test(talk(c,2).equals(line("B005")),"recovery expired on day seven");
        c.time+=Campaign.PER_DAY;
        test(talk(c,2).equals(line("B026")),"recovery survived day eight");
        c.cargo[0]=2*c.dailyFood();c.here=-1;
        test(talk(c,2).equals(line("B008"))&&TroopKit.talk(c,1,1).equals(talk(c,2)),"old wounds masked rank");
        c.command("promote",2,1);c.cargo[0]=c.dailyFood();
        test(talk(c,2).equals(line("B026")),"promotion above hunger");
        c.cargo[0]=20;
        test(talk(c,2).equals(line("B029")),"infantry promotion");
        c.roster.named(c,0,Cohort.DEAD);c.roll.cohort.status[0]=Cohort.DEAD;
        c.roll.cohort.fallen[0]=1;c.troops[0]--;c.cargo[0]=0;
        test(talk(c,2).equals(line("B002")),"mourning below hunger");
        c=reload(c);c.time+=13*Campaign.PER_DAY;
        test(talk(c,2).equals(line("B002")),"mourning expired on day fourteen");
        c.time+=Campaign.PER_DAY;
        test(talk(c,2).equals(line("B026")),"mourning never expired");
        c.roster=new Roster();c.roster.upgradeLegacy(c);
        test(man(c,1).left==0&&talk(c,2).equals(line("B026")),"undated death treated as recent");
        c=fresh();c.career.rank=5;c.cargo[0]=20;
        c.roll.operationLoss(c,true,new int[]{1,0,0,0},2);
        c.time+=7*Campaign.PER_DAY;c.roll.cohort.day(c);
        c.time+=9*Campaign.PER_DAY;
        ServiceSteps.pick(c,351,1);ServiceSteps.pick(c,351,4);
        c.here=-1;
        test(man(c,2).returns==2&&talk(c,2).equals(line("B008")),"family leave reset wound timer");
    }
    private static void pair(Campaign c,HashSet<String> seen,String first,String second){
        String a=talk(c,4),b=talk(c,5);
        test(a.equals(line(first))&&b.equals(line(second)),"ordinary speech "+a+" / "+b);
        seen.add(a);seen.add(b);
        long sequence=c.random;
        test(a.equals(talk(c,4))&&b.equals(talk(c,5))&&c.random==sequence,"unstable words");
    }
    private static void ordinary(){
        var seen=new HashSet<String>();
        Campaign c=fresh();c.command("hire",2,0);
        test(TroopKit.wish(man(c,4))<0&&TroopKit.wishTalk(man(c,5)).isEmpty(),"ordinary wish");
        pair(c,seen,"B053","B054");
        c.sites.get(0).lord=Dominion.HOLDER;
        for(int i=4;i<=5;i++){c.command("post",i,1);c.command("post",i,-1);}
        pair(c,seen,"B051","B052");
        c.roster.field(new int[]{4,5},null,null);c.roll.operationLoss(c,true,new int[4],0);
        c.time+=Campaign.PER_DAY;
        pair(c,seen,"B055","B056");
        c.time+=Campaign.PER_DAY;
        pair(c,seen,"B061","B062");
        for(int i=2;i<=10;i++){
            c.roster.field(new int[]{4,5},null,null);c.roll.operationLoss(c,true,new int[4],0);
            if(i==3||i==10){
                pair(c,seen,"B055","B056");
                c.time+=2*Campaign.PER_DAY;
                if(i==3)pair(c,seen,"B059","B060");
                else pair(c,seen,"B057","B058");
            }
        }
        for(int id=4;id<=5;id++){
            c.roster.field(new int[]{id},new int[]{id},null);
            c.roll.operationLoss(c,true,new int[]{1,0,0,0},0);
        }
        c.command("treat",0,0);c=reload(c);
        pair(c,seen,"B049","B050");
        test(seen.size()==14,"ordinary line missing");
        c.time+=7*Campaign.PER_DAY;c.command("post",4,1);c.command("post",4,-1);
        pair(c,seen,"B057","B058");
        c.roster=new Roster();c.roster.upgradeLegacy(c);
        pair(c,seen,"B061","B062");
        c=fresh();var post=c.sites.get(0);post.lord=Dominion.HOLDER;post.watch[1]=2;
        c.command("garrison",1,-1);c.command("garrison",1,-1);
        pair(c,seen,"B051","B052");
    }
    private static void mourning(){
        test(!TroopKit.mourningLine(null)&&!TroopKit.mourningLine(""),"empty mourning");
        for(int id=0;id<3;id++){
            Campaign c=fresh();
            test(!TroopKit.mourningLine(talk(c,id+1)),"early mourning");
            int lost=(id+1)%3;
            c.roster.named(c,lost,Cohort.DEAD);c.roll.cohort.status[lost]=Cohort.DEAD;
            c.roll.cohort.fallen[lost]=1;c.troops[0]--;c.cargo[0]=0;
            c=reload(c);
            test(TroopKit.mourningLine(talk(c,id+1))&&!TroopKit.mourningLine(TroopKit.wishTalk(man(c,id+1))),"role tone "+id);
            c.time+=13*Campaign.PER_DAY;
            test(TroopKit.mourningLine(talk(c,id+1))&&talk(c,lost+1).isEmpty(),"last quiet day");
            c.time+=Campaign.PER_DAY;
            test(!TroopKit.mourningLine(talk(c,id+1)),"lingering mourning");
        }
    }
    private static void priorService(){
        // These exact full keys are part of format 8 and older saves. Keep
        // the visible labels editable without classifying a historic title
        // containing the same words as first service or garrison service.
        String hire=null,watch=null,other=null;
        for(String raw:new String[]{"招募","封地征集","调自驻军","[招募]","[调自驻军]"}){
            Campaign old=fresh();old.roster.recruit(old,0,1,old.here,raw);
            old=reload(old);
            var veteran=man(old,4);
            boolean levy=raw.equals("招募")||raw.equals("封地征集"),transfer=raw.equals("调自驻军");
            test(raw.equals(veteran.source)&&!veteran.sourceLabel().isBlank()&&
                    veteran.newLevy()==levy&&veteran.fromWatch()==transfer,"recruit source key "+raw);
            String words=talk(old,4);
            if(levy){
                if(hire!=null)test(hire.equals(words),"levied first service");
                hire=words;
            }else if(transfer)watch=words;
            else{
                test(raw.equals(veteran.sourceLabel()),"historical title replaced");
                if(other!=null)test(other.equals(words),"history matched display text");
                other=words;
            }
        }
        test(java.util.Set.of(hire,watch,other).size()==3,"source-specific opening");
        Campaign c=fresh();c.morale=100;c.cargo[0]=24;
        test(c.company.capture(c,8,1,0,c.sites.get(1).name)==2,"prisoner intake");
        for(var e:c.company.parole.entries())c.command("parole",e.id(),c.company.parole.offer(c,e.id()).ticket());
        c.time+=2*Campaign.PER_DAY;
        for(var e:c.company.parole.entries())c.command("parole",e.id(),c.company.parole.offer(c,e.id()).ticket());
        test(c.company.parole.entered==2&&c.company.prisoners==0,"parole entry");
        c=reload(c);
        pair(c,new HashSet<>(),"B061","B062");
        for(int role=0;role<=1;role++){
            c=fresh();c.roster.recruit(c,role,2,c.here,role==0?"收编逃兵":"格兰旧部");
            pair(reload(c),new HashSet<>(),"B061","B062");
            c.roster.field(new int[]{4,5},null,null);c.roll.operationLoss(c,true,new int[4],0);
            pair(c,new HashSet<>(),"B055","B056");
        }
        for(int rank=3;rank<=4;rank++){
            c=fresh();c.career.realm=0;c.career.rank=rank;c.here=-1;c.cargo[0]=24;
            test(talk(c,3).equals(line("B009")),"too few names");
            c.roster.recruit(c,0,9-c.count(),0,"招募");
            test(c.count()==9&&talk(c,3).equals(line("B009")),"counted commander");
            c.roster.recruit(c,0,1,0,"招募");
            test(c.count()==10&&talk(c,3).equals(line("B012")),"full roll ignored");
            c.roster.recruit(c,0,1,0,"招募");
            test(c.count()==11&&talk(c,3).equals(line("B009")),"more than ten names");
            c=fresh();c.career.realm=0;c.career.rank=rank;c.here=-1;c.cargo[0]=24;
            man(c,1).fights=man(c,2).fights=Lineup.MIN_FIGHTS;
            test(talk(c,2).equals(line("B011")),"before leading");
            c.command("lineup",2,c.lineup.ticket(Lineup.FOOT,Lineup.HOLD));
            c=reload(c);
            test(c.lineup.leading(c,Lineup.FOOT)==man(c,2)&&talk(c,2).equals(line("B008")),"current captain");
            c.command("lineup",1,c.lineup.ticket(Lineup.FOOT,Lineup.HOLD));
            test(talk(c,2).equals(line("B011")),"not the current captain");
            c.roll.operationLoss(c,true,new int[]{1,0,0,0},1);
            c=reload(c);
            test(c.lineup.leader(Lineup.FOOT)==1&&c.lineup.leading(c,Lineup.FOOT)==man(c,2)&&
                    talk(c,2).equals(line("B008")),"deputy for wounded captain");
            c.cargo[0]=0;
            test(talk(c,2).equals(line("B026")),"emergency outranks appointment");
        }
    }
    private static void civilianNames(){
        var excluded=java.util.Set.of("陆仓","吴大槐","韩二顺","赫连生","赛尔");
        Campaign c=fresh();long old=c.random;
        boolean renamed=false;
        for(int site=0;site<Realm.PLACES.length;site++){
            for(int station=0;station<24;station++){
                String local=Civic.name(site,station,false);
                renamed|=local.equals("赛伦");
                test(!local.equals("赛尔")&&!Civic.name(site,station,true).equals("赛尔"),"story prisoner in town");
            }
            c.roster.recruit(c,0,1,site,"招募");
        }
        test(renamed&&c.random==old,"civilian names or campaign seed");
        for(var man:c.roster.people(c))test(!excluded.contains(man.name),"story name recruited");
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();
            writer=type.getMethod("toJson",Object.class);
            reader=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException ignored){System.out.println("RosterChecks: Gson absent; in-memory checks only");}
        training();payroll();battle();posting();memorial();watchmen();oldAndAway();rolls();civilianNames();
        departures();wishes();call();comrades();ordinary();priorService();mourning();
        System.out.println("RosterChecks OK · "+assertions+" assertions, "+reloads+" save cycles");
    }
}
