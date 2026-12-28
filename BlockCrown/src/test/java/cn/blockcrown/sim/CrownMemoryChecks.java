package cn.blockcrown.sim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Map;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.PersonStoryChecks.*;

/** Sample the real conversation and the signed promises. Only the change of rank
 * and the passage of time are fast-forwarded. Replies must survive a reload. */
public final class CrownMemoryChecks {
    private static final Map<String, String> script = new LinkedHashMap<>();
    private static final HashSet<String> seen = new HashSet<>();
    private static int checks, visits, restored;
    static String words(String k) {
        if (script.isEmpty()) try {
            Path p = Path.of("design/agy/36/补遗.tsv");
            if (!Files.isRegularFile(p)) p = Path.of("BlockCrown").resolve(p);
            var book=Files.readAllLines(p);
            for (String s : book.subList(1,book.size())) {
                String[] row = s.split("\\t", -1);
                must(row.length == 2 && script.put(row[0],row[1]) == null,"duplicate line " + s);
            }
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        must(script.containsKey(k), "unapproved " + k);
        return script.get(k);
    }
    private static void must(boolean ok, String where) {
        checks++;
        if (!ok) throw new AssertionError(where);
    }
    private static String answer(Campaign c, int id) { return c.tales.scene(c,id).speech(); }
    @FunctionalInterface public interface Observer {
        void sample(Campaign c,int id,String key,boolean expired);
    }
    /** Let the isolated portrait test see the same completed campaign paths.
     * No renderer or client class is needed to run this suite on its own. */
    public static Campaign lastChoice(int id,int branch){
        return play(prior(id,4,branch),id,4,branch,true);
    }
    private static void checkScene(Campaign c,int id,String key,Observer observer) {
        must(c.tales.with(id), "friend absent " + key);
        visit(c, 10);
        c.cargo[0]=50;
        c.time+=8*PER_DAY;
        c.career.rank=7;
        c.career.rankDay=c.day();
        int rev=c.tales.links[id].revision;
        long rng=c.random;
        String expected=words(key);
        for(int i=0;i<3;i++){
            String now=answer(c,id);
            must(now.equals(expected),key+" "+i+" got: "+now+" expected: "+expected);
            observer.sample(c,id,key,false);
            visits++;
            if(i==0) {c=reload(c);restored++;}
            if(i==1) c.time+=6*PER_DAY;
        }
        must(c.random==rng && c.tales.links[id].revision==rev,"reading state "+key);
        seen.add(key);
        c.time+=PER_DAY;
        must(!answer(c,id).equals(expected),"day eight "+key);
        observer.sample(c,id,key,true);
    }
    private static Campaign recruitUntilSecond(int id) {
        Campaign c=world();
        recruit(c,id,true);
        var enemy=c.parties.get(4);
        c.stories.battle(c,enemy,true,-1,-1,null,0,1);
        c.tales.afterBattle(c,enemy,true,0,1,0,-1,0);
        var friend=c.tales.links[id];
        if(c.tales.pending(id)) c.command("talk",id,Tales.token(friend,Tales.AID));
        must(!c.tales.pending(id),"unresolved "+id);
        friend.trust=20;
        c=play(c,id,1,1,true);
        c=play(c,id,2,id==4?2:1,true);
        turn(c,id,3);
        return c;
    }
    public static void main(String[] args)throws Exception{
        run((c,id,key,expired)->{});
    }
    public static void run(Observer observer)throws Exception{
        gson();
        for(int id=0;id<8;id++) {
            Campaign open=world();recruit(open,id,false);
            checkScene(open,id,"OLD_OPEN_"+id,observer);
            Campaign sold=world();recruit(sold,id,true);
            checkScene(sold,id,"OLD_DEAL_"+id,observer);
            Campaign repaid=recruitUntilSecond(id);
            if(id==1) {
                for(var o:repaid.stories.page(repaid,id).options())
                    must((o.packet() & 31)!=11,"wrong refund for boatman");
                continue;
            }
            int silver=repaid.gold;
            choose(repaid,id,option(repaid,id,11));
            must(repaid.stories.refunded(id)&&silver-repaid.gold==(id==6?0:85),"amendment "+id);
            checkScene(repaid,id,"OLD_AMENDS_"+id,observer);
        }
        Campaign transported=play(prior(0,3,3),0,3,3,true);
        must(transported.stories.choice(0,3)==3&&!transported.stories.failed(0,3),"delivery missing");
        checkScene(transported,0,"OLD_WITNESS",observer);
        Campaign surrendered=prior(0,3,3);
        turn(surrendered,0,3);
        choose(surrendered,0,option(surrendered,0,3));
        must(surrendered.stories.busy(0)&&surrendered.stories.choice(0,3)==0,"pending versus done");
        must(CrownMemories.greeting(surrendered,0,Roadfolk.CAMP[0]).equals(words("OLD_OPEN_0")),"pending escort became history");
        must(seen.size()==24 && new HashSet<>(seen.stream().map(script::get).toList()).size()==24,"all 24");
        System.out.println("CROWN_MEMORIES_OK checks="+checks+" choices="+seen.size()+" visits="+visits+" reloads="+restored);
    }
}
