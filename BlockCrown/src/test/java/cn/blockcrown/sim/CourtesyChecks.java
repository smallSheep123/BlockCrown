package cn.blockcrown.sim;

import java.util.HashSet;
import java.nio.file.Files;
import java.nio.file.Path;
import static cn.blockcrown.sim.Courtesy.*;

/** Greeting is dialogue only. No command, payment, time advance or random draw. */
public final class CourtesyChecks {
    private static int checks;
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static Reply greet(Campaign c,int id,int gesture){
        var link=c.tales.links[id];
        int time=c.time,active=c.tales.active,company=c.tales.companion,until=c.tales.until;
        int phase=link.phase,trust=link.trust,path=link.path,outcome=link.outcome,revision=link.revision,broken=link.broken;
        long random=c.random;
        var r=answer(c,gesture,6,id,c.tales.travelling(id));
        check(c.time==time&&c.random==random&&c.tales.active==active&&c.tales.companion==company&&c.tales.until==until&&
            link.phase==phase&&link.path==path&&link.trust==trust&&link.outcome==outcome&&link.revision==revision&&
            link.broken==broken,"greeting changed pact "+id);
        String words=r.words();
        check(!words.isBlank()&&CaptionLimits.fits(Roadfolk.ALL[id].name(),words)&&
            Motion.duration(r.motion())>0,"stage reply "+id);
        // A longer line must be the signed word-for-word replacement, with
        // enough reading time for every glyph in the pageable field reply.
        if(words.length()>24){
            boolean approved=false;
            for(int col=0;col<7;col++)approved|=words.equals(voice(id,col));
            for(var line:stops(id))approved|=words.equals(line.replace("{地}",Realm.PLACES[c.tales.destination(id)].name()));
            if(id==0)approved|=words.equals(SIGNED.approved("Courtesy","D062"));
            check(approved&&Civic.replyTicks(words)>=4+4*words.codePointCount(0,words.length()),
                "unapproved or hurried long greeting "+id+"/"+words.length());
        }
        if(gesture==CRY)check(r.motion()==Motion.COMFORT,"comfort "+id);
        if(gesture==PALM)check(r.motion()==Motion.PONDER,"ponder "+id);
        return r;
    }
    private static final SignedEdition SIGNED=SignedEdition.read("Courtesy","RoadVoices");
    private static final String MISSED=reviewedMiss();
    // The initial F01 receipt was corrected after review: D038 follows a missed appointment.
    private static String reviewedMiss(){
        String initial=SIGNED.approved("Courtesy","D038");
        check(initial.equals(SIGNED.slot(9279,"Courtesy","string",SIGNED.original("Courtesy","D038"))),"wrong D038 slot");
        try{
            Path root=Path.of("").toAbsolutePath();
            if(!Files.isDirectory(root.resolve("design/claude"))){
                root=Path.of(SignedEdition.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                while(root!=null&&!Files.isDirectory(root.resolve("design/claude")))root=root.getParent();
            }
            check(root!=null,"missing manuscript directory");
            var reviews=Files.readAllLines(root.resolve("design/agy/36/复审.tsv")).stream()
                .filter(s->s.startsWith("9279\t")).toList();
            check(reviews.size()==1,"missing or duplicate D038 review");
            String[] fields=reviews.get(0).split("\t",-1);
            check(fields.length==4&&fields[1].equals("EDIT")&&fields[2].equals(initial)
                &&!fields[3].isBlank()&&!fields[3].equals(initial),"invalid D038 review");
            return fields[3];
        }catch(java.io.IOException|java.net.URISyntaxException e){throw new AssertionError(e);}
    }
    private static String voice(int id,int column){
        if(id==5&&column==2)return MISSED;
        return SIGNED.approved("Courtesy",String.format(java.util.Locale.ROOT,"D%03d",id*7+column+1));
    }
    private static String[] stops(int id){
        String key="| "+Roadfolk.ALL[id].name()+" |";
        var records=SIGNED.chapter("全书一审与触发定稿").stream()
            .filter(l->l.startsWith(key)&&l.contains("{地}")).toList();
        check(records.size()==1,"ambiguous travel cues "+key);
        String[] fields=records.get(0).split("\\|",-1);
        check(fields.length==6,"invalid cues "+key);
        // 桑禾's verdict was carried over from D060. The other seven were newly assigned.
        String verdict=id==0?SIGNED.original("Courtesy","D060"):fields[4].strip();
        return new String[]{SIGNED.text("RoadVoices",fields[2].strip()),
            SIGNED.text("RoadVoices",fields[3].strip()),SIGNED.text("RoadVoices",verdict)};
    }
    private static void stories(){
        var first=new HashSet<String>();var missed=new HashSet<String>();var reunion=new HashSet<String>();
        var bought=new HashSet<String>();var comfort=new HashSet<String>();var ponder=new HashSet<String>();
        for(int id=0;id<Roadfolk.ALL.length;id++){
            Campaign c=new Campaign();
            var l=c.tales.links[id];
            var hello=greet(c,id,SALUTE);
            String[] stops=stops(id);
            check(hello.motion()==Motion.GREET&&first.add(hello.words()),"initial voice "+id);
            check(hello.words().equals(voice(id,0))&&hello.words().equals(greet(c,id,WAVE).words()),"first meeting "+id);
            String grief=greet(c,id,CRY).words(),thought=greet(c,id,PALM).words();
            check(grief.equals(voice(id,5))&&thought.equals(voice(id,6))&&comfort.add(grief)&&ponder.add(thought),"personal response "+id);
            l.phase=Tales.ROAD;l.path=Tales.VILLAGE;c.tales.active=id;c.tales.until=c.time+3*Campaign.PER_DAY;
            var road=greet(c,id,WAVE);
            check(road.words().equals(voice(id,1))&&!road.words().equals(hello.words()),"journey voice "+id);
            c.tales.until=c.time+Campaign.PER_HOUR;
            for(int path:new int[]{Tales.VILLAGE,Tales.COURT}){
                l.path=path;
                int dest=c.tales.destination(id);
                String destination=Realm.PLACES[dest].name();
                String hurry=stops[1].replace("{地}",destination);
                check(greet(c,id,SALUTE).words().equals(hurry)&&hurry.contains(destination),"deadline "+id);
                c.here=dest;
                check(greet(c,id,WAVE).words().equals(stops[0])&&!hurry.equals(stops[0]),"arrival "+id);
                c.here=-1;
            }
            l.phase=Tales.BROKEN;l.broken=1;l.trust=-2;c.tales.active=-1;c.tales.until=-1;
            var late=greet(c,id,SALUTE);
            check(late.motion()==Motion.PONDER&&late.words().equals(voice(id,2))&&!late.equals(hello)&&missed.add(late.words()),"missed meeting "+id);
            check(!greet(c,id,CRY).words().equals(hello.words()),"mourn after broken promise");
            l.phase=Tales.OPEN;l.trust=0;
            check(!greet(c,id,SALUTE).equals(hello),"remembers apology "+id);
            l.phase=Tales.VERDICT;
            var deciding=greet(c,id,SALUTE);
            check(deciding.motion()==Motion.PONDER&&deciding.words().equals(stops[2]),"no premature celebration "+id);
            if(id==0){
                check(hello.words().equals(SIGNED.approved("Courtesy","D001")),"cuff clue");
                for(var line:new Reply[]{hello,road,late,deciding})
                    check(!line.words().matches(".*(三截|伤兵营|逃兵|封口|阵亡册).*"),"spoiled reveal");
            }
            l.phase=Tales.FRIEND;l.outcome=Tales.PUBLIC;l.trust=6;
            var friend=greet(c,id,SALUTE);
            check(friend.words().equals(voice(id,3))&&!friend.equals(hello)&&friend.motion()==Motion.GREET&&reunion.add(friend.words()),"public memory "+id);
            l.outcome=Tales.SELL;l.trust=2;
            var uneasy=greet(c,id,SALUTE);
            check(uneasy.words().equals(voice(id,4))&&!uneasy.words().equals(friend.words())&&uneasy.motion()==Motion.PONDER&&bought.add(uneasy.words()),"private memory "+id);
            l.trust=3;c.tales.companion=id;
            check(greet(c,id,SALUTE).motion()==Motion.GREET&&greet(c,id,CALL).motion()==Motion.SIGNAL,"restored trust "+id);
            if(id==0){
                c.company.wounded[0]=1;
                check(greet(c,id,WAVE).words().equals(SIGNED.approved("Courtesy","D062"))&&c.company.injured()==1,"injured on road");
            }
        }
    }
    public static void main(String[] args){
        var c=new Campaign();
        c.random=1234567;c.time=100;c.gold=444;c.tales.companion=0;
        int rank=c.career.rank,renown=c.renown;
        var message=c.message;
        for(int g:new int[]{Integer.MIN_VALUE,-1,0,7,Integer.MAX_VALUE}){
            check(!known(g)&&answer(c,g,0,-1,true)==null,"invalid signal");
        }
        for(int g=SALUTE;g<=PALM;g++){
            check(known(g),"missing signal "+g);
            for(int job=0;job<=7;job++)for(boolean companion:new boolean[]{false,true}){
                int peer=companion?0:-1;
                var reply=answer(c,g,job,peer,companion);
                check(!reply.words().isBlank()&&reply.equals(answer(c,g,job,peer,companion)),"unstable reply");
                check(Motion.duration(reply.motion())>0&&!Motion.within(reply.motion(),0,1),"hostile gesture");
                if(g==CRY||g==PALM)check(reply.motion()==(g==CRY?Motion.COMFORT:Motion.PONDER),"mood");
            }
        }
        check(answer(c,WAVE,4,-1,false).motion()==Motion.WAVE,"resident returns wave");
        check(answer(c,WAVE,1,-1,false).motion()==Motion.GREET,"guard salute");
        check(answer(c,CALL,1,-1,false).motion()==Motion.SIGNAL,"guard signal");
        check(answer(c,CALL,6,0,true).motion()==Motion.SIGNAL,"companion signal");
        check(answer(c,CALL,4,-1,false).motion()==Motion.WAVE,"civilian answer");
        check(!answer(c,WAVE,7,-1,false).equals(answer(c,WAVE,2,-1,false)),"merchant and smith");
        check(c.random==1234567&&c.time==100&&c.gold==444&&c.renown==renown&&c.career.rank==rank&&
            c.message.equals(message)&&c.log.isEmpty()&&c.tales.companion==0&&c.tales.active==-1,"campaign mutated");
        var times=new HashSet<String>();
        for(int hour:new int[]{6,12,15,17,23}){
            c.time=hour*Campaign.PER_HOUR;
            check(times.add(answer(c,WAVE,4,-1,false).words()),"time "+hour);
        }
        var ranks=new HashSet<String>();
        for(int i=0;i<Career.RANK.length;i++){
            c.career.rank=i;
            var reply=answer(c,SALUTE,1,-1,false);
            check(ranks.add(reply.words()),"rank "+i);
            if(i==7)check(reply.words().contains("陛下"),"crown address");
        }
        c.career.realm=Dominion.CROWN;
        for(int level=5;level<=7;level++){
            c.career.rank=level;
            String title=level==7?"陛下":c.career.position();
            check(answer(c,SALUTE,1,-1,false).words().startsWith(title),"guard addressed former rank "+level);
            check(answer(c,SALUTE,6,-1,true).words().startsWith(title),"attendant addressed former rank "+level);
        }
        stories();
        for(int move=Motion.CUT;move<=Motion.PONDER;move++){
            long now=(1L<<33)+move,tag=Motion.stamp(0L,now,move);
            check((tag&255)==move&&Motion.stamp(tag,now,move)!=tag,"same-tick repeat "+move);
            check(Motion.elapsedOnAttach(tag,now-1)==0,"client clock slightly behind");
            check(Motion.elapsedOnAttach(tag,now+5)==5,"mid-action attach "+move);
            int late=Motion.elapsedOnAttach(tag,now+420);
            check(late==Motion.duration(move)&&Motion.envelope(late,move)==0,"stale gesture "+move);
        }
        for(int id=0;id<Dominion.LORDS.length;id++)
            check(Audience.solemnRecall(Audience.recollection(id))==(id==1||id==9),"wrong delivery "+id);
        long now=(1L<<36)+57;
        for(int action=0;action<128;action++){
            long old=Motion.stamp(0,now,action);
            long line=Motion.voicedStamp(0,now,action);
            boolean special=action==Motion.GREET||action==Motion.WAVE;
            check(!Motion.voiced(old)&&Motion.voiced(line)==special,"old gesture became a line "+action);
            check((line&127)==action&&(line>>>9)==now&&line==(special?old|128:old),"stamp drift "+action);
            check(Motion.elapsedOnAttach(line,now+5)==Motion.elapsedOnAttach(old,now+5),"attach drift "+action);
            long repeat=Motion.voicedStamp(line,now,action);
            check((repeat^line)==256L&&Motion.voiced(repeat)==special,"voice repeat "+action);
            check(!Motion.voiced(Motion.stamp(repeat,now,action)),"ordinary gesture inherited voice "+action);
        }
        for(int bit:new int[]{0,128}){
            long step=Motion.stamp(0,now,Motion.STEP|bit);
            check(!Motion.voiced(step)&&step==Motion.voicedStamp(0,now,Motion.STEP|bit),"step side became voice "+bit);
            check(Motion.elapsedOnAttach(step,now+9)==9&&Motion.elapsedOnAttach(step,now+25)==10,"step duration "+bit);
        }
        System.out.println("COURTESY_OK checks="+checks+" companions="+Roadfolk.ALL.length);
    }
}
