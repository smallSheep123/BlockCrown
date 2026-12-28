package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.PersonStoryChecks.*;
import static cn.blockcrown.sim.Tales.*;

/** Only signed offers may move a companion. No quest or answer is awarded for travel. */
public final class CampVoicesChecks {
    private static final SignedEdition SIGNED=SignedEdition.read("Tales");
    private static int checks,loads,quotes;
    private static void check(boolean ok,String message){
        checks++;
        if(!ok)throw new AssertionError(message);
    }
    private static Campaign read(Campaign c){
        var next=reload(c);
        check(next.wagon.valid(next)&&next.tales.validSeats(next)&&next.stories.valid(next),"invalid reload");
        if(c!=next)loads++;
        return next;
    }
    private static void ask(Campaign c,int id,int code){
        var o=Arrays.stream(c.tales.scene(c,id).options()).filter(p->p.code()==code).findFirst().orElseThrow();
        check(o.available(),"unavailable "+o.blocked());
        int ticket=Tales.token(c.tales.links[id],code);
        c.command("talk",id,ticket);c.command("talk",id,ticket);
        check(c.tales.with(id)==(code!=PART),"did not change party "+code);
    }
    private static String speech(Campaign c,int k){
        String text=c.tales.scene(c,k).speech();quotes++;
        check(!text.isBlank()&&!text.contains("{")&&!text.contains("null"),"unfilled "+text);
        return text;
    }
    private static void partings(){
        for(int k=0;k<8;k++){
            var c=world();recruit(c,k,false);visit(c,0);
            int n=c.chronicle.pages.size();
            String[] lines=CampVoices.FAREWELL[k];
            ask(c,k,PART);
            check(speech(c,k).equals(lines[0]),"goodbye "+k);
            pass(c,PER_DAY-1);c=read(c);
            check(speech(c,k).equals(lines[0]),"same day");
            pass(c,1);
            check(speech(c,k).equals(lines[1]),"short visit "+k);
            visit(c,3);pass(c,13*PER_DAY);c=read(c);
            check(speech(c,k).equals(lines[0]),"absent "+k);
            visit(c,0);
            check(speech(c,k).equals(lines[2].replace("{天数}","14")),"long visit "+k);
            ask(c,k,INVITE);
            for(int i=0;i<20;i++){ask(c,k,PART);ask(c,k,INVITE);}
            check(c.chronicle.pages.size()==n&&c.tales.links[k].parted==0,"changed history "+k);
            c=read(c);
            ask(c,k,PART);c.tales.links[k].trust=2;
            check(c.tales.scene(c,k).title().equals(SIGNED.text("Tales","旧账")),"ignored low trust");
            c.tales.links[k].trust=4;c.tales.links[k].parted=0;
            check(!speech(c,k).equals(lines[0]),"v6 invented separation");
        }
    }
    private static void duty(){
        var c=world();recruit(c,0,false);c.tales.links[0].trust=20;
        c.battles++;var enemy=c.parties.get(4);
        c.stories.battle(c,enemy,true,-1,-1,null,0,1);
        c.tales.afterBattle(c,enemy,true,0,1,0,-1,0);
        ask(c,0,AID);
        play(c,0,1,1,false);play(c,0,2,1,false);
        turn(c,0,3);choose(c,0,option(c,0,1));
        check(c.stories.busy(0),"no open errand");
        var guide=c.stories.page(c,0).guide();
        ask(c,0,PART);c=read(c);
        check(c.tales.scene(c,0).aside().startsWith(SIGNED.text("Tales","差事未完，入队后接着办。")),"forgot errand");
        ask(c,0,INVITE);
        check(c.stories.busy(0)&&guide.equals(c.stories.page(c,0).guide()),"overwrote progress");
    }
    private static void longRoad(){
        for(int k=0;k<8;k++){
            var c=world();recruit(c,k,false);visit(c,0);
            int initial=c.tales.links[k].trust;
            pass(c,PER_DAY*7-1);c=read(c);
            check(c.tales.links[k].trust==initial,"early trust");
            pass(c,1);
            check(c.tales.links[k].trust==initial+1,"one week");
            ask(c,k,PART);
            pass(c,6*PER_DAY);
            ask(c,k,INVITE);pass(c,PER_DAY);
            check(c.tales.links[k].trust==initial+1,"non-continuous");
            c.stories.navalTrust(c);
            check(c.tales.links[k].trust==initial+2,"battle trust");
            c.stories.navalTrust(c);pass(c,7*PER_DAY-1);c=read(c);
            check(c.tales.links[k].trust==initial+2,"battle cooldown");
            pass(c,1);check(c.tales.links[k].trust==initial+3,"post-battle trust");
            c.tales.links[k].trust=15;pass(c,14*PER_DAY);
            check(c.tales.links[k].trust==16,"earned beyond limit");
            c.stories.navalTrust(c);check(c.tales.links[k].trust==17,"battle cap");
            c.wagon=new Wagon();c.tales.links[k].trust=5;
            pass(c,35*PER_DAY);check(c.tales.links[k].trust==5,"legacy backpay");
            c.stories.day(c);pass(c,7*PER_DAY);
            check(c.tales.links[k].trust==6,"legacy clock");
        }
    }
    private static void warnings(){
        int[] order={4,1,0,6,2,7,3,5};
        for(int row=0;row<order.length;row++){
            int k=order[row];var c=world();
            visit(c,Roadfolk.ALL[k].home());c.command("talk",k,token(c.tales.links[k],VILLAGE));
            c.encounter=4;check(CampVoices.caution(c).isEmpty(),"temporary passenger");
            c=world();recruit(c,k,false);visit(c,0);c.encounter=4;
            var p=c.parties.get(4);p.kind=Dominion.NOBLE;p.hero=2;p.count=row<=1?45:row==5?17:row==6?12:4;
            p.expedition=false;p.camp=-1;
            if(row==2)c.company.wounded[1]=8;
            if(row==3)c.morale=39;
            var brief=Deployment.preview(c);check(brief!=null,"no deployment "+k);
            if(row==4)brief=new Deployment.Brief(new FieldPlan(0,0,0,1,4,true),2,1,1,0);
            for(int turn=0;turn<2;turn++){
                c.battles=turn;
                String note=CampVoices.caution(c,brief);quotes++;
                check(note.startsWith(Stories.name(k)+"：“")&&!note.contains("{")&&note.endsWith("”"),"wrong warning "+row+" "+note);
                if(row!=4)check(CampVoices.caution(c).equals(note),"changed warning on refresh");
                if(row==0)check(note.contains(""+c.opposition())&&note.contains(""+(1+c.count()+c.career.support(c))),"total");
                if(row==5)check(note.contains(""+brief.enemyHorse()),"wrong horse count");
                if(row==7)check(note.contains(Dominion.LORDS[p.hero]),"not the lord");
            }
            p.kind=Dominion.GATE;check(CampVoices.caution(c).isEmpty(),"gate speaks");
            c.encounter=-1;check(CampVoices.caution(c).isEmpty(),"march speaks");
        }
        var c=world();recruit(c,1,false);recruit(c,4,false);
        c.encounter=4;c.parties.get(4).count=44;
        check(CampVoices.caution(c).startsWith("赫娅"),"no priority");
    }
    private static void witnesses(){
        for(int k=0;k<8;k++){
            var c=world();recruit(c,k,false);visit(c,0);c.encounter=4;
            c.finishBattle(false,new int[4],0,-1,null,null,true);
            c=read(c);
            check(!c.fieldRecord.won()&&c.fieldRecord.present()&&c.tales.pending(k),"no battle "+k);
            check(!speech(c,k).equals(CampVoices.AFTER[k][1]),"question displaced");
            ask(c,k,ALTERNATIVE);c.gold=0;
            check(!speech(c,k).equals(CampVoices.AFTER[k][1]),"fresh answer displaced");
            pass(c,6*PER_HOUR);c=read(c);
            check(speech(c,k).equals(CampVoices.AFTER[k][1]),"defeat "+k+" "+speech(c,k));
            int other=(k+1)%8;c.gold=6000;recruit(c,other,false);
            check(c.wagon.memory(c,other).isEmpty(),"later recruit saw defeat");
            pass(c,PER_DAY);check(c.wagon.memory(c,k).equals(CampVoices.AFTER[k][1]),"next day");
            pass(c,PER_DAY);check(c.wagon.memory(c,k).isEmpty(),"old defeat");
        }
        // Use the real casualty roll, preserving the battle number and the
        // selected name. A later casualty replaces the earlier report.
        int deaths=0;
        for(long seed=1;seed<70&&deaths<8;seed++){
            int k=deaths;
            var c=world();recruit(c,k,false);visit(c,0);
            c.seed=seed;
            var men=c.roll.cohort;
            men.bind(c);men.fieldLoss(1<<(k%3));
            var result=men.casualties(c,false,new int[]{1,0,0,0},false);
            if(result.dead()==0)continue;
            int id=k%3;
            check(men.status[id]==Cohort.DEAD,"unnamed casualty");
            c.battles++;
            c=read(c);String memory=CampVoices.AFTER[k][0].replace("{名}",Cohort.NAME[id]);
            check(speech(c,k).equals(memory),"forgot casualty "+k);
            recruit(c,(k+1)%8,false);
            check(c.wagon.memory(c,(k+1)%8).isEmpty(),"later recruit saw loss");
            pass(c,PER_DAY*3-1);c=read(c);
            check(speech(c,k).equals(memory),"early expiry");
            pass(c,1);
            check(c.wagon.memory(c,k).isEmpty(),"late expiry");deaths++;
        }
        check(deaths==8,"losses "+deaths);
    }
    public static void main(String[] args)throws Exception{
        gson();partings();longRoad();warnings();witnesses();duty();
        System.out.println("CAMP_VOICES_OK checks="+checks+" quotes="+quotes+" loads="+loads+" travellers=8");
    }
}
