import cn.blockcrown.sim.*;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Tales.*;

/** Compile against the current game. Use separate JVMs for the 0.3.4 writer
 * and current reader, joined only by UTF-8 records on stdout and stdin.
 * The fixtures never come from a user profile or a Minecraft world. */
public final class CheckMilitaryUpgrade {
    private static final Gson JSON=new GsonBuilder().disableHtmlEscaping().create();
    private static final int[][] ARMIES={{0,0,0,0},{0,1,0,0},{0,0,1,1},{0,1,2,0},
        {2,0,0,3},{0,3,2,3},{1,1,3,4},{3,3,2,1}};
    private static final int[] MERIT={0,0,2,6,11,18,18,18},FAME={0,0,2,6,12,20,24,30};
    private static String sample;
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(sample+" / "+why);
    }
    private static void site(Campaign c,int id){
        var s=Realm.PLACES[id];
        c.setFoot(s.bx(),s.bz(),true);
        check(c.here==id,"place "+id);
    }
    private static void talk(Campaign c,int id,int what){
        var link=c.tales.links[id];int rev=link.revision;
        c.command("talk",id,Tales.token(link,what));
        check(link.revision==rev+1,"choice "+what+" / "+c.message);
    }
    private static void meet(Campaign c){
        var p=c.parties.stream().filter(q->q.kind==1).findFirst().orElseThrow();
        p.x=c.x;p.y=c.y;p.count=4;p.inactiveUntil=0;p.camp=-1;
        c.meet(c.parties.indexOf(p));
        check(c.encounter>=0,"encounter");
    }
    private static Campaign ranked(int rank){
        Campaign c=Campaign.create(143748);
        c.gold=650;
        c.command("wear",0,2);
        int code=Visage.preset(3*rank+1);
        c.command("visage",code,0);
        check(c.gear.worn[0]==2&&code!=0&&c.gear.visage==code,"old wardrobe");
        var record=c.career;
        record.rank=rank;record.realm=rank==0?FREE:rank==7?CROWN:0;
        if(rank>0){record.lastJoin=c.day();record.patron=0;}
        record.merit=MERIT[rank];c.renown=FAME[rank];
        record.distinctions=rank>=5?1:0;
        c.battles=rank==6?27:rank;c.victories=rank;
        record.parries=rank;record.replies=rank/2;record.covered=rank/3;record.lanceHits=rank/2;
        c.troops=ARMIES[rank].clone();
        c.company.wounded=new int[]{0,rank%2,0,rank/4};c.company.prisoners=rank/3;
        c.company.contracts=5;c.company.issued=1;
        if(rank>=6){
            var fief=c.sites.get(0);fief.lord=HOLDER;fief.faction=record.realm;
            fief.watch=new int[]{0,4,2,1};fief.tax=2;fief.work=2;fief.prosperity=78;
            record.grant=0;
        }
        return c;
    }
    private static void dump(PrintWriter out,String name,Campaign c){
        sample=name;
        JsonObject old=JSON.toJsonTree(c).getAsJsonObject();
        check(old.getAsJsonObject("career").has("parries")&&!old.has("storyVersion")&&!old.has("roll"),
            "writer requires the original 0.3.4 game");
        out.println(name+"\t"+JSON.toJson(old));
    }
    private static void write(){
        var out=new PrintWriter(new OutputStreamWriter(System.out,StandardCharsets.UTF_8));
        for(int rank=0;rank<8;rank++)dump(out,"rank"+rank,ranked(rank));
        for(int r=1;r<=4;r++){
            Campaign c=ranked(r);
            c.career.merit=MERIT[r+1];c.renown=FAME[r+1];
            if(r==4){dump(out,"no-distinction",c);c.career.distinctions=1;}
            dump(out,"earned"+r,c);
        }
        Campaign c=ranked(5);
        c.career.realm=CROWN;c.career.patron=-1;
        dump(out,"independent",c);
        c=ranked(7);c.sites.get(0).faction=0;c.sites.get(0).lord=0;c.career.grant=-1;
        dump(out,"landless",c);
        c=Campaign.create(143748);c.command("oath",0,0);
        check(c.career.story==1&&c.career.rank==1,"old oath letter");
        dump(out,"letter",c);
        c=ranked(3);
        int joined=c.career.appointment(c);
        check(joined>=0,"missing commander");
        c.career.attached=joined;c.resumeCompany=joined;c.paused=false;
        c.x=c.parties.get(joined).x;c.y=c.parties.get(joined).y;c.here=-1;
        dump(out,"attached",c);
        c=ranked(5);meet(c);dump(out,"battle",c);
        c=Campaign.create(143748);c.troops=new int[]{3,12,6,3};c.gold=550;c.renown=62;
        site(c,1);c.command("invest",0,0);c.command("ram",1,0);
        check(c.domain.siege==1&&c.domain.ram==1,"old siege");
        dump(out,"siege",c);
        for(int id=0;id<8;id++){
            sample="friend"+id;
            var who=Roadfolk.ALL[id];
            c=Campaign.create(143748);c.gold=550;c.cargo=new int[]{10,3,3,3,3,3};
            c.cargo[who.good()]+=who.amount();
            site(c,who.home());talk(c,id,VILLAGE);site(c,who.refuge());
            talk(c,id,PROOF);talk(c,id,PUBLIC);talk(c,id,INVITE);
            meet(c);c.finishBattle(true,new int[]{1,0,0,0},1,0,null,new FieldDeeds(1,1,1,1,-1,-1));
            check(c.tales.waiting()==id,"no battle question in 0.3.4");
            if(id%2==1)talk(c,id,LATER);
            dump(out,sample,c);
        }
        out.flush();check(!out.checkError(),"broken fixture stream");
    }

    // Loaded only by the new JVM. The writer must never resolve these classes.
    private static final class Upgrade {
        private static final int RECORD=317;
        private static int scalars,answered,replayed;
        private static void kept(JsonElement before,JsonElement now,String path){
            check(now!=null,"missing "+path);
            if(before.isJsonObject()){
                check(now.isJsonObject(),path);
                for(var e:before.getAsJsonObject().entrySet())
                    kept(e.getValue(),now.getAsJsonObject().get(e.getKey()),path+"."+e.getKey());
            }else if(before.isJsonArray()){
                var a=before.getAsJsonArray();
                check(now.isJsonArray()&&now.getAsJsonArray().size()==a.size(),"length "+path);
                for(int i=0;i<a.size();i++)kept(a.get(i),now.getAsJsonArray().get(i),path+"["+i+"]");
            }else{
                check(before.toString().equals(now.toString()),path+" "+before+" -> "+now);
                scalars++;
            }
        }
        private static void valid(Campaign c){
            check(c.war.valid(c)&&c.stories.valid(c)&&c.fronts.valid(c)&&c.compact.valid(c)&&
                c.mission.valid(c)&&c.roll.valid(c),"invalid default state");
        }
        /** Match the V3 JSON branch of CampaignData.load. The actual compressed
         * NBT boundary is covered separately in the Forge continuity test. */
        private static Campaign load(String json){
            Campaign c=JSON.fromJson(json,Campaign.class);
            valid(c);
            if(c.storyVersion==0)c.roll.migrate(c);
            valid(c);
            if(!Visage.valid(c.gear.visage))c.gear.visage=0;
            Chronicle.resume(c);c.paused=true;
            return c;
        }
        private static Campaign again(Campaign c){
            String saved=JSON.toJson(c);
            var restored=load(saved);
            restored.roll.migrate(restored);
            check(saved.equals(JSON.toJson(restored)),"repeated upgrade changed the ledger");
            return restored;
        }
        private static void troops(Campaign c){
            int assigned=0;
            for(int arm=0;arm<4;arm++){
                int ordinary=0;
                for(int seat=0;seat<c.troops[arm];seat++){
                    int id=c.roll.member(c,arm,seat);
                    if(assigned<3){
                        check(id==assigned&&c.roll.status(id)==0,"named soldier assigned to wrong seat");
                        assigned++;
                    }else{check(id<0,"duplicate soldier");ordinary++;}
                }
                check(c.roll.ordinary(c,arm)==ordinary,"ordinary soldiers counted twice");
            }
            while(assigned<3)check(c.roll.status(assigned++)==3,"missing soldier must be home");
        }
        private static void retained(Campaign c,JsonObject prior){
            var life=prior.getAsJsonObject("career");
            int rank=life.get("rank").getAsInt(),merit=life.get("merit").getAsInt();
            int fame=prior.get("renown").getAsInt(),realm=life.get("realm").getAsInt();
            if(realm>=0&&realm<CROWN&&rank>=1&&rank<=4&&merit>=MERIT[rank+1]&&fame>=FAME[rank+1]&&
                (rank!=4||life.get("distinctions").getAsInt()>0))rank++;
            int band=Math.min(rank,5);
            if(rank>=2){
                life.addProperty("rank",rank);
                life.addProperty("merit",Math.max(merit,Career.NEED[band]));
                prior.addProperty("renown",Math.max(fame,band==2?5:Career.STANDING[band]));
            }
            prior.addProperty("paused",true);
            check(c.storyVersion==1&&c.roll.urgent()==RECORD&&c.roll.battles==Math.max(c.battles,Career.BATTLES[band])
                &&c.roll.sieges==(rank>=5?3:0),"missing credit for prior service");
            kept(prior,JSON.toJsonTree(c),"c");
            troops(c);
            if(rank==7)check(c.compact.decrees.origins()==c.domain.lands(c,CROWN),"wrong crown lands");
        }
        private static int ticket(Campaign c,int action){
            var page=Council.page(c,RECORD);
            check(page!=null,"missing service record page");
            for(var option:page.options())if((option.packet()&31)==action&&option.available())return option.packet();
            throw new AssertionError(sample+" / missing record choice "+action);
        }
        private static String resources(Campaign c){
            return JSON.toJson(new Object[]{c.gold,c.renown,c.xp,c.morale,c.troops,c.cargo,c.company,c.gear,c.sites,
                c.career,c.battles,c.victories,c.roll.battles,c.roll.sieges,c.roll.cohort,c.tales});
        }
        private static Campaign record(Campaign c,boolean manual){
            var after=resources(c);
            for(int action:manual?new int[]{1,2,1,3}:new int[]{2}){
                int token=ticket(c,action);
                c.command("council",RECORD,token);
                c=again(c);
                String accepted=JSON.toJson(c);
                c.command("council",RECORD,token);
                check(accepted.equals(JSON.toJson(c)),"stale record choice was accepted");
                replayed++;
            }
            check(c.roll.urgent()!=RECORD&&c.roll.falseName()==manual&&c.roll.ghost()==manual,
                "wrong completed record");
            check(resources(c).equals(after),"record granted another reward or changed existing troops");
            return c;
        }
        private static void resume(Campaign c){
            if(sample.equals("letter")){
                int gold=c.gold;
                check(c.career.story==1,"old letter lost");
                c.command("reply",1,1);c.command("reply",1,1);
                check(c.gold==gold+24&&c.career.legacy==2&&c.career.story!=1,"old letter did not settle once");
            }
            if(sample.equals("attached"))check(c.career.support(c)>0&&c.career.attached==c.resumeCompany,
                "lost army appointment");
            if(sample.startsWith("friend")){
                int id=sample.charAt(6)-'0';
                check(c.tales.with(id)&&c.stories.ever(id)&&c.tales.pending(id)&&
                    c.tales.waiting()==(id%2==0?id:-1),"missing companion or pending question");
                if(id%2==1){
                    check(Aftermath.journal(c,id)!=null,"lost deferred bookmark");
                    talk(c,id,LATER);
                }
                check(c.tales.waiting()==id&&c.tales.links[id].aftermath.choice==0,"question cannot reopen");
                int token=Tales.token(c.tales.links[id],ALTERNATIVE);
                talk(c,id,ALTERNATIVE);c=again(c);
                String answer=JSON.toJson(c);
                c.command("talk",id,token);
                check(answer.equals(JSON.toJson(c))&&c.tales.links[id].aftermath.choice==ALTERNATIVE&&
                    Aftermath.journal(c,id)!=null,
                    "answer lost or applied twice");
                answered++;
            }
        }
        static void read()throws IOException{
            var in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
            var names=new HashSet<String>();
            for(String line;(line=in.readLine())!=null;){
                int tab=line.indexOf('\t');
                check(tab>0,"malformed fixture");
                sample=line.substring(0,tab);
                check(names.add(sample),"duplicate fixture");
                String json=line.substring(tab+1);
                JsonObject prior=JsonParser.parseString(json).getAsJsonObject();
                for(String key:new String[]{"war","compact","roll","fronts","mission","stories","storyVersion"})
                    check(!prior.has(key),"fixture already contains "+key);
                Campaign c=load(json);
                retained(c,prior);c=again(c);
                if(c.encounter>=0||c.domain.siege>=0){
                    String state=JSON.toJson(c);
                    c.command("council",RECORD,ticket(c,2));
                    check(state.equals(JSON.toJson(c)),"record bypassed battle or siege");
                    c.command(c.encounter>=0?"auto":"lift",0,0);
                    check(c.encounter<0&&c.domain.siege<0&&c.roll.urgent()==RECORD,"lost battle or record");
                }
                // Both routes start from the same upgraded state, with a reload
                // between each reply. Late packets cannot answer the next step.
                record(again(c),true);
                resume(record(c,false));
            }
            check(names.size()==27&&answered==8&&replayed==135,"incomplete run");
            System.out.println("MILITARY_UPGRADE_OK ledgers="+names.size()+" ranks=8 friends="+answered+
                " stale="+replayed+" scalars="+scalars);
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length==1&&"write".equals(args[0]))write();
        else if(args.length==1&&"read".equals(args[0]))Upgrade.read();
        else throw new IllegalArgumentException("write | read");
    }
}
