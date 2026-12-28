package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.PersonStoryChecks.*;
import static cn.blockcrown.sim.Tales.*;

/** Recruit through the petition, take both journeys and exercise each decision.
 * The companions' trust can be raised by the test host to isolate the scene from the battle count. */
public final class WagonChecks {
    private static int checks,loads,choices;
    private static void check(boolean ok,String hint){
        checks++;if(!ok)throw new AssertionError(hint);
    }
    private static Campaign roundTrip(Campaign c){
        check(c.wagon.valid(c)&&c.tales.validSeats(c),"invalid crew before reload");
        var copy=reload(c);if(copy!=c)loads++;
        check(copy.wagon.valid(copy)&&copy.tales.validSeats(copy)&&copy.tales.names().equals(c.tales.names()),"crew mismatch");
        return copy;
    }
    private static void order(Campaign c,int id,int code){
        for(var option:c.tales.scene(c,id).options())if(option.code()==code){
            check(option.available(),id+" "+code+" "+option.blocked());
            c.command("talk",id,token(c.tales.links[id],code));return;
        }
        throw new AssertionError(id+" missing "+code+" at "+c.here);
    }
    private static void fight(Campaign c,int injured){
        var enemy=c.parties.get(4);
        c.battles++;
        c.stories.battle(c,enemy,true,-1,-1,null,0,injured);
        c.tales.afterBattle(c,enemy,true,0,injured,0,-1,0);
    }
    private static Campaign team(int... ids){
        var c=world();
        for(int id:ids)recruit(c,id,false);
        check(c.tales.seats()==ids.length&&c.tales.companion==ids[0],"seat count");
        for(int id:ids)check(c.tales.with(id)&&c.tales.goal(id)<0&&c.tales.where(id)>=0,"guest "+id);
        return roundTrip(c);
    }
    private static void seats(){
        var c=team(6,2,1,4);
        int wages=c.wages(),slots=c.count();
        for(int id:c.tales.riders())c.stories.appoint(id);
        check(c.wages()==wages+4&&c.count()==slots,"four salaries, no soldier displaced");
        int key=3;
        visit(c,Roadfolk.ALL[key].home());order(c,key,VILLAGE);
        check(c.tales.active==key&&c.tales.seats()==4&&c.tales.travelling(key)&&!c.tales.with(key),"temporary guest");
        visit(c,Roadfolk.ALL[key].refuge());order(c,key,PROOF);order(c,key,PUBLIC);
        var invitation=c.tales.scene(c,key).options()[0];
        check(invitation.code()==INVITE&&!invitation.available()&&invitation.blocked().contains("先请"),"no eviction");
        var before=Roadfolk.cards(c);
        c.command("talk",key,token(c.tales.links[key],INVITE));
        check(c.tales.seats()==4&&before.equals(Roadfolk.cards(c))&&!c.tales.with(key),"forged fifth");
        int part=token(c.tales.links[6],PART);
        c.domain.siege=c.here;c.command("talk",6,part);
        check(c.tales.with(6),"no part under siege");
        c.domain.siege=-1;order(c,6,PART);
        check(c.tales.companion==1&&c.tales.seats()==3&&c.wages()==wages+3&&c.tales.where(6)==c.here,"promoted lead");
        order(c,3,INVITE);
        check(c.tales.with(3)&&c.tales.companion==1&&c.tales.seats()==4,"fresh guest");
        order(c,3,PART);order(c,6,INVITE);
        c.command("talk",6,part);
        check(c.tales.with(6)&&c.tales.companion==1&&c.wages()==wages+4,"outdated departure");
        c=roundTrip(c);
        for(int id:c.tales.riders())order(c,id,PART);
        check(c.tales.riders==0&&c.tales.seats()==0&&c.tales.companion==-1&&!c.tales.with(-1)&&c.wages()==wages,"empty crew");
    }
    private static void battles(){
        var c=team(6,4,1,2);
        int trust=c.tales.links[1].trust;
        fight(c,0);
        for(int id:c.tales.riders())check(c.tales.links[id].trust==trust+1&&c.tales.pending(id)==(id==1),"one question "+id);
        fight(c,0);
        check(c.tales.waiting()==1&&!c.tales.pending(2)&&c.tales.links[2].trust==trust+1,"cooldown");
        order(c,1,LATER);
        fight(c,0);
        check(c.tales.waiting()==2&&c.tales.pending(1)&&c.tales.links[1].aftermath.deferred,"defer");
        order(c,1,PART);recruit(c,0,false);
        pass(c,3*PER_DAY);
        fight(c,1);
        check(c.tales.pending(2)&&c.tales.pending(0)&&c.tales.waiting()==2,"seamstress gets urgent injury");
        check(c.tales.links[4].trust==trust+2&&c.tales.links[1].trust==trust+1,"only those present");
        order(c,2,AID);order(c,0,AID);
        fight(c,0);
        check(c.tales.pending(4)&&c.tales.links[2].aftermath.echoed<0,"no echo with question");
        fight(c,0);
        check(c.tales.links[2].aftermath.echoed>=0&&c.tales.links[0].aftermath.echoed<0,"one echo per battle");
        fight(c,0);
        check(c.tales.links[0].aftermath.echoed>=0&&!c.tales.pending(6),"next response");
        c=roundTrip(c);
        c.stories.appoint(0);c.morale=90;c.time=PER_DAY*7-1;
        c.advanceOnFoot();
        check(c.morale==89,"morale cap "+c.morale);
        int prior=c.tales.links[2].trust;
        c.stories.warn(c,0);c.stories.warn(c,0);
        check(!c.tales.with(0)&&c.tales.with(2)&&c.tales.links[2].trust==prior-1&&c.tales.seats()==3,"own boundary");
        roundTrip(c);
    }
    private static void story(Campaign c,int id,int... answers){
        for(int n:answers){
            c.tales.links[id].trust=18;
            play(c,id,c.stories.stage(id)+1,n,false);
        }
    }
    private static Campaign ready(int id){
        Campaign c;
        if(id<=2){
            c=team(0,2);fight(c,1);order(c,0,AID);
            story(c,0,1);story(c,2,1,id>0?2:1,id>0?2:1);
            if(id==2)expose(c);
        }else if(id<=4){
            c=team(1,3);fight(c,0);order(c,1,AID);
            story(c,1,1,1);story(c,3,1,1);
            if(id==4){
                c.compact.trace(1,2);c.compact.trace(3,2);
                check(c.compact.publish(c,1),"publish river war");
            }
        }else if(id<=6){
            c=team(4,5);story(c,4,1);story(c,5,1,1);
            if(id==6)story(c,5,2);
        }else{
            c=team(6,7);story(c,6,1);story(c,7,1,1,id==7?1:3);
        }
        check(c.wagon.preferred(c)==id,"version "+id+" got "+c.wagon.preferred(c));
        return roundTrip(c);
    }
    private static void expose(Campaign c){
        c.compact.trace(0,2);check(c.stories.hiddenPath()&&c.stories.heldSair()&&c.compact.publish(c,0)&&
            c.stories.tasks.exposed(c),"public testimony");
    }
    private static Wagon.Page find(Campaign c,int id){
        return c.wagon.pages(c).stream().filter(p->p.id()==id).findFirst().orElseThrow(()->new AssertionError("missing "+id));
    }
    // Expected actor identifiers, independent of current spelling or word order.
    // Each slash advances to the next numbered answer. '-' is silent.
    private static final String[] CAST={
        "-02020/020/02","0-0/20-/02/02","0202/0-2/20",
        "-131313/13-/31/3-1","13/13/31","-4545/44-/45/44","454/54/4",
        "-6767/-7-/67-/7-","6-/67/67","-01010/-10/-0","-0303/03/30-",
        "-12121/21/1212","-3232/-32/23-","-46464/64/-46","-4747/4-/7-",
        "-5656/--/-656","-5757/-7/7-5"
    };
    private static void casting(Wagon.Page page,boolean result){
        int branch=result?page.choice():0;
        String actors=CAST[page.id()].split("/")[branch];
        String[] rows=result?page.after():page.lines();
        if(page.id()==6&&branch==1&&rows.length==3)actors+="4";
        check(actors.length()==rows.length,"row count "+page.id()+" "+branch);
        check(page.speaker(result,-1)==-1&&page.speaker(result,rows.length)==-1,"row bounds");
        for(int i=0;i<rows.length;i++){
            int who=Character.digit(actors.charAt(i),10);
            check(page.speaker(result,i)==who,"speaker "+page.id()+"/"+branch+"/"+i);
            String now=page.voice(result,i,rows[i]);
            check(now.isBlank()==(who<0),"voice "+page.id()+"/"+branch+"/"+i);
            check(page.voice(result,i,"X «1» Y 「2」").equals(who<0?"":"1 2"),"localized turn");
            check(page.voice(result,i,"X \"3\"").equals(who<0?"":"3"),"straight delimiters");
            check(page.voice(result,i,"X «4").isEmpty(),"unterminated quotation");
        }
    }
    private static void variant(Campaign c,int id,int pick){
        var p=find(c,id);var o=p.options()[pick];int ticket=o.packet();
        check(p.choice()==0&&p.speaker(true,0)<0,"unanswered");
        casting(p,false);
        check(p.day()==0&&p.blocked().isEmpty()&&o.available()&&p.lines().length>=2,"opening "+id);
        int a=p.first(),b=p.second();
        int leather=c.cargo[4],stories=c.chronicle.pages.size();
        int old=c.cargo[0],ta=c.tales.links[a].trust,tb=c.tales.links[b].trust;
        int mood=c.morale,xp=c.xp,aid=c.compact.popularity(44);
        if(id==5&&pick==2){
            c.cargo[0]=2;c.command("wagon",id,ticket);
            check(c.cargo[0]==2&&!find(c,id).options()[pick].available()&&find(c,id).day()==0,"hungry");
            c.cargo[0]=old;
        }
        c.encounter=4;c.command("wagon",id,ticket);c.encounter=-1;
        c.domain.siege=c.here;c.command("wagon",id,ticket);c.domain.siege=-1;
        c.command("wagon",-1,ticket);c.command("wagon",99,ticket);c.command("wagon",id,ticket^8);
        check(find(c,id).day()==0&&c.cargo[0]==old,"bad packet");
        choices++;
        c.command("wagon",id,ticket);
        c.command("wagon",id,ticket);
        c=roundTrip(c);var history=find(c,id);
        check(history.choice()==pick+1,"persisted option index");
        casting(history,true);casting(history,false);
        check(history.selected().equals(o.label())&&history.options().length==0&&history.day()==c.day()&&
            history.after().length>0&&history.after()[0].length()>0,"history "+id);
        var choice=WagonLines.SCENES[id].choices()[pick];
        check(c.tales.links[a].trust==Math.min(20,ta+choice.a())&&
            c.tales.links[b].trust==Math.min(20,tb+choice.b()),"trust "+id+" "+pick);
        check(c.xp==xp+(id==3&&pick==1?3:0)&&c.cargo[0]==old-(id==5&&pick==2?3:id==14&&pick==0?1:0)&&
            c.cargo[4]==leather-(id==10&&pick==0?1:0)&&
            c.morale==Math.min(100,mood+(id==3&&pick==2||id==4&&pick==1||id==7&&pick==2||(id==12||id==13)&&pick==1?2:0))&&
            c.compact.popularity(44)==aid+(id==7&&pick==1?3:0),"accounting");
        if(id>=9)check(c.chronicle.pages.size()==stories&&Wagon.label(id).equals("路上闲话"),"filler in chronicle");
        if(id==1){
            expose(c);
            check(c.wagon.preferred(c)<0,"still same evening");
            pass(c,PER_DAY-1);
            check(c.wagon.preferred(c)<0,"not yet a day");
            pass(c,1);
            check(c.wagon.preferred(c)==(pick==0?-1:2),"private confession "+pick);
            if(pick>0){
                c=roundTrip(c);
                c.command("wagon",2,find(c,2).options()[0].packet());pass(c,PER_DAY);
                check(c.wagon.preferred(c)<0&&find(c,2).day()>history.day(),"public fallout only once");
            }
        }
        order(c,a,PART);
        check(Arrays.equals(history.lines(),find(c,id).lines())&&Arrays.equals(history.after(),find(c,id).after()),"past changed after leaving");
    }
    private static void special(){
        var c=ready(3);
        story(c,3,1,2);
        check(c.tales.with(3)&&c.stories.silent(3)&&c.wagon.pages(c).isEmpty(),"silent smith");
        c=ready(5);
        int old=find(c,5).options()[0].packet();
        story(c,5,3);
        c.command("wagon",5,old);
        check(c.wagon.preferred(c)==6&&find(c,6).day()==0,"contract changed");
        var o=find(c,6).options()[0];
        int trust=c.tales.links[4].trust;
        c.command("wagon",6,o.packet());
        c=roundTrip(c);
        check(c.tales.links[4].trust==trust-1&&find(c,6).after().length==3,"sold tide sheet");
        casting(find(c,6),true);
        c=ready(5);
        int ticket=find(c,5).options()[1].packet();
        play(c,18,1,1,false);play(c,18,2,1,false);
        c.command("wagon",5,ticket);
        check(find(c,5).day()==0&&find(c,5).lines()[1].contains("后来是还了"),"altered grain receipt");
        casting(find(c,5),false);
    }
    private static void custody(){
        var c=team(0,2);
        fight(c,1);order(c,0,AID);story(c,0,1,1);story(c,2,1);
        turn(c,0,3);choose(c,0,option(c,0,1));
        check(c.stories.escorting(31),"Lu escort");
        for(int code:new int[]{222,1231,1232,1322})
            check(StoryWork.plan(c,code/100,code/10%10,code%10).condition.contains("陆仓"),"dual escort "+code);
        turn(c,2,2);
        var ambush=option(c,2,2);check(!ambush.available(),"letter ignored custody");
        c.command("story",2,ambush.packet());check(!c.stories.busy(2)&&c.stories.escorting(31),"bypass ambush");
        c=team(0,2);fight(c,1);order(c,0,AID);story(c,0,1,1);
        play(c,13,1,1,false);turn(c,13,2);choose(c,13,option(c,13,2));
        turn(c,0,3);
        var escort=option(c,0,1);
        check(c.stories.sairWhere()==1&&!escort.available()&&escort.blocked().contains("赛尔"),"inverse escort");
        c.command("story",0,escort.packet());
        check(!c.stories.busy(0),"bypass transfer");
    }
    private static void everyday(){
        int[][] pairs={{0,1},{0,3},{1,2},{2,3},{4,6},{4,7},{5,6},{5,7}};
        boolean[][] bond=new boolean[8][8];
        for(int id=0;id<8;id++){
            int[] p=pairs[id];bond[p[0]][p[1]]=true;
            for(int pick=0;pick<2;pick++){
                var c=team(p);
                visit(c,0);
                pass(c,PER_DAY-1);
                check(c.wagon.pages(c).isEmpty(),"too early "+id);
                pass(c,1);
                if(id==3){
                    visit(c,1);check(c.wagon.pages(c).isEmpty(),"lid in town");visit(c,0);
                }
                check(c.wagon.preferred(c)==id+9,"wrong pair "+id);
                variant(c,id+9,pick);
            }
        }
        for(int[] p:new int[][]{{0,2},{1,3},{4,5},{6,7}})bond[p[0]][p[1]]=true;
        for(int i=0;i<8;i++)for(int j=i+1;j<8;j++)for(int k=j+1;k<8;k++)
            check(bond[i][j]||bond[i][k]||bond[j][k],"silent trio "+i+j+k);
        var c=team(4,5,7);visit(c,0);pass(c,PER_DAY);
        check(c.wagon.preferred(c)==14,"first chat");
        var ticket=find(c,16).options()[1].packet();
        c.command("wagon",14,find(c,14).options()[0].packet());
        check(c.wagon.preferred(c)<0,"two in one day");
        pass(c,PER_DAY);check(c.wagon.preferred(c)==16,"horse talk");
        c.command("wagon",16,ticket);
        check(find(c,16).day()==0,"old ticket reused after different talk");
        var old=find(c,16).options()[1].packet();
        order(c,7,PART);pass(c,PER_DAY);order(c,7,INVITE);
        check(c.wagon.preferred(c)<0,"immediate on return");
        pass(c,PER_DAY);check(c.wagon.preferred(c)==16,"lost when disembarking");
        c.command("wagon",16,old);
        check(find(c,16).day()==0,"rejoined with old ticket");
        for(int good:new int[]{0,4}){
            c=good==0?team(4,7):team(0,3);
            int guest=good==0?0:2,id=good==0?14:10;
            pass(c,PER_DAY);
            var action=find(c,id).options()[0];
            c.cargo[good]=0;c.command("wagon",id,action.packet());
            check(c.cargo[good]==0&&!find(c,id).options()[0].available(),"empty stock");
            if(good==4){
                visit(c,Roadfolk.ALL[guest].home());order(c,guest,VILLAGE);
                c.cargo[good]=Roadfolk.ALL[guest].amount();
                c.command("wagon",id,action.packet());
                check(find(c,id).options()[0].blocked().contains("苔雁")&&c.cargo[good]==2,"parcel spent");
            }
        }
    }
    public static void main(String[] args)throws Exception{
        gson();seats();battles();
        for(int id=0;id<9;id++)for(int n=0;n<WagonLines.SCENES[id].choices().length;n++)variant(ready(id),id,n);
        everyday();check(choices==38,"missing choices");special();custody();
        System.out.println("WAGON_OK versions=17 trios=56 decisions="+choices+" checks="+checks+" loads="+loads);
    }
}
