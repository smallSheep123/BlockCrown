package cn.blockcrown.sim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Campaign.PER_HOUR;
import static cn.blockcrown.sim.StoryWork.*;

/** Standalone JDK 17 check. Use the actual sim classes, either compiled locally or
 * loaded from the mod jar. Supply the UTF-8 manuscript and, optionally, a TSV path.
 * The middle member of each choice triple contains private design directions,
 * not spoken dialogue. Keep it beside the actual task in the optional review file. */
public final class CheckManuscript {
    private record Choice(String label,String direction,String start,String reply){}
    private record Scene(String id,int key,int act,String title,String speech,String goal,List<Choice> choices){}
    // Locations named in the manuscript. Keep this independent of the runtime
    // plans so an internally consistent change in battle order is detectable.
    private record Engagement(String site,String delivery){}
    private static final Map<String,Engagement> engagements=Map.of(
        "C2-2/2",new Engagement("鹿角村",""),
        "C7-1/2",new Engagement("渡鸦驿",""),
        "C7-2/2",new Engagement("牧鹿村",""),
        "K1-1/3",new Engagement("鸦岭关",""),
        "K2-2/3",new Engagement("磨坊湾","石泉村"),
        "K3-2/1",new Engagement("鸦岭关","荒钟堡"),
        "K4-3/3",new Engagement("旧矿营",""),
        "G6-3/4",new Engagement("日轮城",""),
        "G7-1/3",new Engagement("红栎寨",""));
    // In these four scenes the manuscript reply is spoken before the soldiers
    // move. Victory has its own line in 九场剧情战斗设计.md.
    private static final Map<String,String> openingReply=Map.of(
        "C2-2/2","绳子松一点。勒坏了，他怎么说话。",
        "C7-1/2","瞧，蹄印在这儿！牛就是从这儿赶走的。",
        "K4-3/3","都领到了？那就好。往后仓里空了，你可别来问我拿什么过冬。",
        "G6-3/4","回琥珀关。今晚就把关门闩上，防着日轮城那边。");
    private static final Map<String,Scene> scenes=new LinkedHashMap<>();
    private static final List<String> report=new ArrayList<>();
    private static int fields,quotes,branches,staged,locations,contracts,receiptChecks,combat;
    private static String context="";
    private static int requested;
    private static boolean stopBeforeSignature;
    private static void reset(){
        edition.clear();alternatives.clear();ambiguous.clear();byBranch.clear();
        chapters.clear();scenes.clear();report.clear();supplements.clear();revised.clear();context="";stopBeforeSignature=false;
        requested=fields=quotes=branches=staged=locations=contracts=receiptChecks=combat=0;
    }
    private static boolean atConfirmation(Campaign c){
        return requested!=0&&c.mission.active()&&c.mission.chapter!=null&&c.mission.chapter.code==requested;
    }
    private static Scene liveScene(int code){
        for(int k=0;k<StoryText.ALL.length;k++){
            String who=k<8?"C"+k:(Stories.ruler(k)?"K":"G")+((k-8)/2);
            for(int act=1;act<=Stories.size(k);act++){
                var ch=StoryText.ALL[k].chapters()[act-1];
                var answers=new ArrayList<Choice>();
                for(var a:ch.answers())answers.add(new Choice(a.label(),"",a.undertaking(),a.reply()));
                String id=who+"-"+act;
                scenes.put(id,new Scene(id,k,act,ch.title(),ch.speech(),ch.objective(),answers));
            }
        }
        int k=code/100,act=code/10%10;
        return scenes.values().stream().filter(s->s.key==k&&s.act==act).findFirst().orElseThrow();
    }
    /** Start a survey at the live offer, or after its last signed step.
     * Previous chapters also run through the campaign command dispatcher. */
    public static synchronized Campaign openChoice(int code,boolean completed){
        reset();
        requested=-1;
        stopBeforeSignature=!completed;
        try{
            Scene scene=liveScene(code);
            int n=code%10;
            if(n<1||n>scene.choices.size())throw new IllegalArgumentException("Unknown choice "+code);
            Campaign c=opening(scene,n);
            read(c,scene,n,true);
            require(!c.mission.active()&&c.stories.valid(c)&&c.stories.stage(scene.key)==scene.act-(completed?0:1),
                "invalid story fixture");
            return c;
        }finally{reset();}
    }
    /** Development client fixture. No manuscript file or working directory
     * dependency: replay real signed choices from the game's own dialogue table.
     * The returned field ticket is live and has not been confirmed or settled. */
    public static synchronized Campaign openEngagement(int code){
        if(!ChapterBattle.known(code))throw new IllegalArgumentException("Unknown chapter battle "+code);
        reset();
        requested=code;
        try{
            int k=code/100,act=code/10%10,n=code%10;
            var scene=liveScene(code);
            Campaign c=opening(scene,n);
            int count=code==ChapterBattle.CONVOY?24:code==ChapterBattle.SEAL?14:12;
            c.troops[0]=count-6;c.troops[1]=3;c.troops[2]=2;c.troops[3]=1;
            read(c,scene,n,true);
            require(atConfirmation(c)&&c.mission.valid(c)&&c.stories.valid(c)&&c.mission.action==k&&
                (code==1013||code==1322||c.here==c.mission.site)&&c.stories.stage(k)==act-1&&
                c.stories.busy(k),"missing live ticket");
            if(code==ChapterBattle.CONVOY)require(c.mission.chapter.peaceful(c),"no peaceful passage");
            return c;
        }finally{reset();}
    }

    private static void require(boolean ok,String reason){
        if(!ok)throw new AssertionError(context+" · "+reason);
    }
    private static void same(String name,Object expected,Object actual){
        if(!Objects.equals(expected,actual))
            throw new AssertionError(context+" · "+name+" expected ["+expected+"] got ["+actual+"]");
    }
    private record Revision(String before,String start,String after){}
    private static final Map<String,Revision> chapters=new LinkedHashMap<>();
    private static final String DIALOGUE="人物对白_定稿.tsv";
    private static void dialogue(Path script)throws Exception{
        int index=0;
        var ids=new java.util.HashSet<String>();
        Map<String,String[]> changes=new LinkedHashMap<>();
        var corrections=Files.readAllLines(script.resolveSibling("36/人物对白_时序校勘.tsv"));
        same("number of signed corrections",49,corrections.size());
        for(String row:corrections.subList(1,corrections.size())){
            String[] rev=row.split("\\t",-1);
            require(rev.length==4&&changes.put(rev[0],rev)==null,"invalid correction "+row);
        }
        var supplement=Files.readString(script.resolveSibling("36/全书三审旅途实景.md"));
        var approval=(Files.readString(script.resolveSibling("36/全书一审与触发定稿.md"))+"\n"+supplement).replace('「','‘').replace('」','’');
        for(String row:Files.readAllLines(script.resolveSibling(DIALOGUE))){
            if(++index==1)continue;
            String[] f=row.split("\\t",-1);
            require(f.length==7&&ids.add(f[0])&&!f[6].isBlank(),"invalid line "+index+" in "+DIALOGUE);
            supplements.add(new Source(DIALOGUE+" "+f[0],f[6].replace("\\n","\n")));
            String[] revised=changes.remove(f[0]);
            String start="";
            if(revised!=null){
                same("revision base "+f[0],revised[1],f[6]);
                start=revised[2];
                if(f[0].equals("SA096"))require(!start.isEmpty()&&supplement.contains(start),"bell foundry promise");
                else if(!start.isEmpty())same("original undertaking "+f[0],f[6].replace('「','‘').replace('」','’'),start);
                if(f[0].equals("SD045"))same("guard order",f[6].replace("卫兵！把人带走！出去！","卫兵！把人轰出去！"),revised[3]);
                else require(approval.contains(revised[3]),"missing signed reply "+f[0]);
                supplements.add(new Source("时序校勘 "+f[0],revised[3]));
                f[6]=revised[3];
            }
            if(!f[1].equals("StoryText"))continue;
            String[] where=f[4].split(" ");
            require(where.length==3,"invalid chapter tag "+f[4]);
            String[] id=where[1].split("/");
            String key=id[0]+"/"+switch(where[2]){
                case "开场"->"speech";
                case "选项"->"choice "+id[1];
                case "答话"->"reply "+id[1];
                default->throw new IllegalStateException(f[4]);
            };
            require(chapters.put(key,new Revision(f[5],start,f[6].replace('「','‘').replace('」','’')))==null,"duplicate revision "+key);
        }
        require(changes.isEmpty(),"unknown corrections "+changes.keySet());
        same("chapter revisions",540,chapters.size());
    }
    // Preserve every check on the earlier manuscript. A replacement must
    // identify the original words and the exact published chapter/choice.
    // Its text must also occur at that row in the author's original receipt.
    private record Approved(String base,String words,String credit){}
    private static final Map<String,Approved> edition=new LinkedHashMap<>();
    private static final Map<String,String> alternatives=new LinkedHashMap<>();
    private static final java.util.Set<String> ambiguous=new java.util.HashSet<>();
    private static final Map<String,String> byBranch=new LinkedHashMap<>();
    private static void edition(Path script)throws Exception{
        Path file=script.toAbsolutePath().getParent().getParent().resolve("agy/36/改稿.tsv");
        if(!Files.isRegularFile(file))return;
        var receipts=new LinkedHashMap<String,java.util.Set<String>>();
        var seen=new java.util.HashSet<String>();
        int total=0;
        for(String line:Files.readAllLines(file)){
            if(total++==0)continue;
            var f=line.split("\t",-1);
            require(f.length==6&&f[0].matches("[A-Z][0-9]+")&&f[1].matches("[1-9][0-9]*")&&
                seen.add(f[1])&&!f[5].isBlank()&&!f[4].equals(f[5]),"invalid author revision "+total);
            var receipt=receipts.get(f[0]);
            if(receipt==null){
                receipt=new java.util.HashSet<>();
                for(String row:Files.readAllLines(file.resolveSibling("逐卷").resolve(f[0]+".txt"))){
                    int pipe=row.indexOf('|');
                    // The packer's parse_verdict keeps whitespace at the edge of
                    // the original code fragment. Match that same body here.
                    if(pipe>0&&row.substring(0,pipe).matches("[0-9]+"))
                        row=row.substring(0,pipe+1)+row.substring(pipe+1).strip();
                    require(receipt.add(row),"duplicate receipt row "+f[0]);
                }
                require(receipt.stream().anyMatch(row->row.startsWith("审定|"+f[0]+"|")),"unconfirmed packet "+f[0]);
                receipts.put(f[0],receipt);
            }
            require(receipt.contains(f[1]+"|"+f[5].strip()),"missing author line "+f[0]+"/"+f[1]);
            String prior=f[4].replace("\\n","\n"),words=f[5].replace("\\n","\n"),credit="agy "+f[0]+" #"+f[1];
            supplements.add(new Source(credit,words));
            if(!f[2].equals("StoryText")){
                String last=alternatives.putIfAbsent(prior,words);
                if(last!=null&&!last.equals(words))ambiguous.add(prior);
                continue;
            }
            var tag=f[3].split("/");
            String id=tag[0].split(" ")[0];
            require(id.matches("[CGK][0-7]")&&tag.length>=2,"chapter key "+f[3]);
            if(tag[1].equals("卷名")){
                same("profile title "+id,words,StoryText.ALL[person(id)].title());
                continue;
            }
            String chapter=id+"-"+tag[1];
            String name=switch(tag[tag.length-1]){
                case "章名"->"title";
                case "目标"->"objective";
                case "引语"->"speech";
                case "选择"->"choice "+tag[2];
                case "应下"->"start "+tag[2];
                case "结果"->"reply "+tag[2];
                default->throw new AssertionError(f[3]);
            };
            require(edition.put(chapter+"/"+name,new Approved(prior,words,credit))==null,"repeated "+f[3]);
            byBranch.merge(tag.length==4?chapter+"/"+tag[2]:chapter,credit,(a,b)->a+" / "+b);
        }
        require(total>0,"empty editorial index");
    }
    private static String finalText(String key,String before){
        Approved edit=edition.remove(context+"/"+key);
        if(edit==null)return before;
        same(key+" preceding text",edit.base,before);
        return edit.words;
    }
    private static String alternate(String words){
        require(!ambiguous.contains(words),"specify variant source for "+words);
        return alternatives.getOrDefault(words,words);
    }
    private static String original(String name,String source,String compiled){
        fields++;
        Revision edit=chapters.remove(context+"/"+name);
        if(edit!=null){
            same(name+" original",source.replace('“','「').replace('”','」'),edit.before());
            same(name+" approved",finalText(name,edit.after()),compiled);
            if(!source.equals(edit.before()))quotes++;
            return compiled;
        }
        if(source.equals(compiled)&&!edition.containsKey(context+"/"+name))return source;
        // Dialogue nested inside the UI's quotation marks uses corner quotes.
        String preceding=source.replace('“','「').replace('”','」');
        same(name,finalText(name,preceding),compiled);
        if(preceding.equals(source))return compiled;
        quotes++;
        System.out.println("MANUSCRIPT_QUOTES "+context+" "+name);
        return compiled;
    }
    private static int person(String id){
        int side=id.charAt(1)-'0';
        return switch(id.charAt(0)){
            case 'C'->side;
            case 'G'->Stories.key(true,Council.GENERAL[side]);
            case 'K'->Stories.key(true,Council.KING[side]);
            default->throw new AssertionError(id);
        };
    }
    private record Source(String reference,String line){}
    private static final List<Source> supplements=new ArrayList<>();
    private static final Map<String,String> revised=new LinkedHashMap<>();
    private static void loadReview(Path script,String name)throws Exception{
        int line=0;
        String section="";
        for(String row:Files.readAllLines(script.resolveSibling(name))){
            line++;
            if(row.startsWith("## "))section=row.substring(3);
            if(!row.isBlank())supplements.add(new Source(name+" §"+section+" L"+line,row));
        }
    }
    /** Validate the additional words against the actual review manuscripts. A line
     * can combine two dated facts and the original speech. Never accept a
     * paraphrase assembled out of fragments from unrelated lines. */
    private static String source(String addition){
        String known=revised.get(addition);
        if(known!=null)return known;
        for(Source part:supplements)if(part.line.contains(addition)){
            revised.put(addition,part.reference);return part.reference;
        }
        throw new AssertionError(context+" · 未见于复审原稿 "+addition);
    }
    /** Check both the author's intact note and its numerical UI rendering. */
    private static void clarified(String note,String expected,String shown){
        String origin=source(note);
        same("label explained in full",alternate(expected),shown);
        revised.put(shown,origin+"（数值说明）");
    }
    private static String provenance(String original,String changed){
        if(original.equals(changed)||requested!=0)return "";
        String addition=changed.replace(original,"");
        for(Source part:supplements)if(part.line.contains(addition))return source(addition);
        // A few chapters have both a preface and a replacement. Require both
        // complete lines, split only at the end of a sentence.
        for(int i=1;i<addition.length();i++)if("。！？".indexOf(addition.charAt(i-1))>=0){
            String first=addition.substring(0,i),second=addition.substring(i);
            if(supplements.stream().anyMatch(s->s.line.contains(first))&&
               supplements.stream().anyMatch(s->s.line.contains(second)))return source(first)+" / "+source(second);
        }
        return source(addition);
    }
    private static Scene actual(Campaign c,Scene base){
        var changed=c.stories.script(c,base.key,base.act);
        var answers=new ArrayList<Choice>();
        for(int i=0;i<changed.answers().length;i++){
            var typed=changed.answers()[i];
            var original=base.choices.get(i);
            answers.add(new Choice(typed.label(),original.direction,typed.undertaking(),typed.reply()));
        }
        return new Scene(base.id,base.key,base.act,base.title,changed.speech(),changed.objective(),answers);
    }
    private static void continuity(Path script)throws Exception{
        loadReview(script,"36/全书一审与触发定稿.md");
        loadReview(script,"36/全书二审战线国事.md");
        loadReview(script,"36/全书三审旅途实景.md");
        loadReview(script,"驿信联动_对照项目定稿.md");
        loadReview(script,"五个实景_对照项目定稿.md");
        loadReview(script,"跨线裁定_对照项目复审.md");
        loadReview(script,"驿站与和议补充对白.md");
        loadReview(script,"八位伙伴_对照项目复审.md");
        loadReview(script,"八国战线_对照项目复审.md");
        loadReview(script,"实机战报与伙伴成长_复审定稿.md");
        // Check conditional passages not encountered in the 230 standard playthroughs too.
        for(Scene s:scenes.values()){
            context=s.id;
            for(int mask=1;mask<(s.key<8?32:64);mask++){
                var chapter=StoryVariants.chapter(s.key,s.act,mask);
                provenance(s.speech,chapter.speech());
                same("variant answer count",s.choices.size(),chapter.answers().length);
                for(int i=0;i<s.choices.size();i++){
                    var a=s.choices.get(i);
                    provenance(a.label,chapter.answers()[i].label());
                    var candidate=chapter.answers()[i];
                    if(!candidate.undertaking().isEmpty())provenance(a.start,candidate.undertaking());
                    provenance(a.reply,candidate.reply());
                }
            }
        }
        for(int k=0;k<8;k++){
            source(CompanionLines.warning(k,false));
            source(CompanionLines.warning(k,true));
        }
        context="战后与回访";
        source(CompanionLines.failedReply(31));
        source(ChapterTasks.STOCK_NOTE);source(ChapterTasks.CONNECTION);
        clarified("弥罗同行时，驿信签前直接念原话 · 信任小升",
            "弥罗的信任增加 1 点。他同行时，签驿信前会直接念原话。",ChapterTasks.LITERAL);
        clarified("弥罗同行时，国家提案接受值 +10 · 驿信只说大意，签前可问原话",
            "弥罗同行时，国家提案接受值增加 10 点。他只说驿信大意，签字前可问原话。",ChapterTasks.SELECTIVE);
        clarified("弥罗同行 · 提案接受值 +10 · 驿信可问原话",
            "弥罗同行时，提案接受值增加 10 点。签驿信前可问原话。",ChapterTasks.SELECTIVE_ENTRY);
        for(int failure=0;failure<3;failure++){
            String line=ChapterTasks.ledgerFailure(failure);
            String premise=switch(failure){
                case 1->"没跑过巡夜的吧？还好账本没丢。";
                case 2->"手脚倒是轻，就是拿错了本。";
                default->"偷东西不行，跑得倒挺快。";
            };
            String ending="得，咱们还是老实抄一份吧。";
            source(premise);source(ending);
            same("ledger failure "+failure,alternate(premise+ending),line);
            if(!line.equals(premise+ending))source(line);
        }
        source(ChapterTasks.inkReply(true));source(ChapterTasks.inkReply(false));
        source(ChapterTasks.loftReply(3));source(ChapterTasks.loftReply(2));
        source(ChapterTasks.pathNote(1));source(ChapterTasks.pathNote(2));
        source(ChapterTasks.HIDDEN_KEYS);clarified("九户各持一钥 · 钥匙暂藏 · 赫娅在雪脂村守账 · 不能调粮",
            "九户各持一钥，钥匙暂藏。赫娅在雪脂村守账，不能调粮。",ChapterTasks.HIDDEN_NOTE);
        for(int code:new int[]{122,123,232,423,441}){
            int hours=code==123?1:code==122||code==423?3:2;
            String line=ChapterTasks.departure(code,hours,1);
            String elapsed="，已过去 "+hours+" 小时";
            require(line.endsWith(elapsed),"missing departure time "+code);
            if(code==122){
                require(line.endsWith("」\n约定保留"+elapsed),"ledger promise missing");
                source(line.substring(line.indexOf('「')+1,line.indexOf('」')));
            }else source(line.substring(0,line.length()-elapsed.length()).replace("\n"," · "));
            if(code==441){
                String none=ChapterTasks.departure(code,hours,0);
                require(none.endsWith("」\n约定保留"+elapsed),"keys promise missing");
                source(none.substring(none.indexOf('「')+1,none.indexOf('」')));
            }
        }
        for(int code=541;code<=542;code++)provenance("",ChapterTasks.failedTranslation(code));
        for(String line:ChapterDocket.GRAIN)source(line);
        for(String line:ChapterDocket.ENDING)source(line);
        source(ChapterDocket.LOST);source(Stories.LAST_CART);
        source(ChapterDocket.PLEA);source(ChapterDocket.FLIGHT);source(ChapterDocket.FISHER);
        for(String line:ChapterDocket.REMARKS)provenance("",line);
        for(String line:ChapterDocket.WORDS)source(line);
        for(String line:ChapterDocket.GENTLE)source(line);
        for(String line:ChapterDocket.BLUNT)source(line);
        require(!revised.isEmpty(),"no continuity revisions exercised");
    }
    private static void manuscript(Path path)throws Exception{
        int count=0;
        for(String line:Files.readAllLines(path)){
            if(line.isBlank())continue;
            String[] f=line.replace("\ufeff","").split("[|]",-1);
            context=f[0];
            require(context.matches("[CGK][0-7]-[1-4]"),"unrecognized manuscript line");
            for(String field:f)require(!field.isBlank(),"missing text");
            int k=person(context),act=context.charAt(3)-'0';
            require(act<=Stories.size(k)&&!scenes.containsKey(context),"duplicate or extra chapter");
            StoryText.Chapter chapter=StoryText.ALL[k].chapters()[act-1];
            same("column count",4+chapter.answers().length*3,f.length);
            String title=original("title",f[1],chapter.title());
            String speech=original("speech",f[2],chapter.speech());
            String goal=original("objective",f[3],chapter.objective());
            var list=new ArrayList<Choice>();
            for(int i=0;i<chapter.answers().length;i++){
                var answer=chapter.answers()[i];
                String label=original("choice "+(i+1),f[4+3*i],answer.label());
                Revision edit=chapters.get(context+"/reply "+(i+1));
                String start=finalText("start "+(i+1),edit==null?"":edit.start);
                same("acceptance "+(i+1),start,answer.undertaking());
                String reply=original("reply "+(i+1),f[6+3*i],answer.reply());
                list.add(new Choice(label,f[5+3*i],start,reply));count++;
            }
            scenes.put(context,new Scene(context,k,act,title,speech,goal,list));
        }
        same("cast",24,StoryText.ALL.length);
        same("chapters",80,scenes.size());
        same("choices",230,count);
        for(int k=0;k<24;k++){
            same("chapter count for "+Stories.name(k),Stories.size(k),StoryText.ALL[k].chapters().length);
            for(int act=1;act<=Stories.size(k);act++){
                int who=k,number=act;
                same("one manuscript row per chapter",1L,
                    scenes.values().stream().filter(s->s.key==who&&s.act==number).count());
            }
        }
    }

    private static void visit(Campaign c,int id){
        if(id<0)return;
        int before=c.here;
        var place=Realm.PLACES[id];
        c.setFoot(place.bx(),place.bz(),true);
        same("travel",id,c.here);
        if(before==id)c.stories.arrive(c);
    }
    private static void elapse(Campaign c,int ticks){
        for(int t=0;t<ticks;t++){c.time++;c.stories.tick(c);}
    }
    private static void talk(Campaign c,int k,int answer){
        var l=c.tales.links[k];int before=l.revision;
        c.command("talk",k,Tales.token(l,answer));
        same("ordinary reply "+answer,before+1,l.revision);
    }
    // Prepare only campaign facts. The same signed commands lead to the
    // earlier chapters and the audited branch. No story ledger is injected.
    private static Campaign opening(Scene s,int n){
        var c=Campaign.create(requested==1013||requested==1322?143749:143748);
        c.gold=6000;c.renown=70;c.troops[0]=18;
        Arrays.fill(c.cargo,10);c.cargo[0]=24;
        for(var b:c.audience.bonds)b.trust=20;
        int k=s.key;
        String target=s.id+"/"+n;
        if(k<8){
            boolean sold=switch(target){case "C1-3/4","C1-4/3","C4-2/2"->true;default->false;};
            var who=Roadfolk.ALL[k];
            visit(c,who.home());talk(c,k,Tales.VILLAGE);
            visit(c,who.refuge());talk(c,k,Tales.PROOF);talk(c,k,sold?Tales.SELL:Tales.PUBLIC);
            if(c.tales.links[k].trust<3)talk(c,k,Tales.MAKE_GOOD);
            talk(c,k,Tales.INVITE);
            var band=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
            band.x=c.x;band.y=c.y;band.count=4;c.meet(c.parties.indexOf(band));
            c.roll.fieldLoss(0);
            c.finishBattle(true,new int[]{1,0,0,0});
            same("post-battle speaker",k,c.tales.waiting());
            talk(c,k,target.equals("C0-2/2")?Tales.ALTERNATIVE:Tales.AID);
            c.tales.links[k].trust=20;
        }
        if(Stories.ruler(k)&&k<16)c.compact.trace((k-8)/2,2);
        switch(target){
            case "C6-4/3"->c.sites.get(41).lord=Dominion.HOLDER;
            case "K0-1/3"->read(c,scenes.get("G0-1"),1,false);
            case "G0-3/2"->c.war.nations[0].authority=39;
            case "G1-3/3","G5-3/3"->c.sites.get(4).lord=Dominion.HOLDER;
            case "G3-3/1"->{
                c.compact.trace(3,2);
                for(int a=1;a<=3;a++)read(c,scenes.get("K3-"+a),1,false);
            }
            case "G3-3/2"->c.war.nations[3].authority=49;
        }
        for(int act=1;act<s.act;act++){
            int pick=act==3&&target.equals("C0-4/3")?3:(act==2||act==3)&&target.equals("C2-4/3")?2:1;
            read(c,scenes.get(s.id.substring(0,3)+act),pick,false);
        }
        if(target.equals("C2-4/3")){
            c.compact.trace(0,2);visit(c,21);
            c.command("council",401,Council.page(c,401).options()[0].packet());
            require(c.compact.publicCase(0),"hearing");
        }
        return c;
    }

    private static Stories.Option task(Campaign c,Scene s,Choice a,String[] prior,int site,boolean ready){
        var page=c.stories.page(c,s.key);
        require(page.chapter().endsWith("《"+s.title+"》"),"wrong active chapter");
        same("before the encounter",openingReply.containsKey(context)?a.reply:a.start,page.speech());
        require(page.guide().startsWith(a.label+"\n"),"missing signed choice");
        require(Arrays.equals(prior,page.history()),"premature history");
        same("task actions",1,page.options().length);
        var action=page.options()[0];
        require(!action.hint().isBlank(),"missing action hint");
        same("action available",ready,action.available());
        if(!ready)require(!action.blocked().isBlank()&&page.guide().contains(action.blocked()),"lock disagrees with task");
        if(site>=0){
            same("current destination",site,page.place());
            require(page.guide().contains(c.sites.get(site).name),"unnamed destination "+page.guide());
            locations++;
        }
        return action;
    }
    private static String engage(Campaign c,Scene s,Choice a,String[] prior,Engagement order){
        var fight=task(c,s,a,prior,c.here,true);
        same("battle ticket",12,fight.packet()&31);
        c.command("story",s.key,fight.packet());
        require(c.mission.active()&&c.mission.action==s.key&&c.mission.valid(c),"wrong mission");
        String where=c.sites.get(c.mission.site).name;
        same("battlefield",order.site,where);
        require(c.mission.chapter!=null,"expected a chapter encounter");
        same("physical encounter code",100*s.key+10*s.act+(s.choices.indexOf(a)+1),c.mission.chapter.code);
        if(atConfirmation(c))return where;
        int target=switch(context){
            case "K1-1/3","K3-2/1"->2;
            case "G7-1/3","K2-2/3"->3;
            case "C7-2/2"->4;
            default->1;
        };
        c.mission.chapter.alarm=true;
        c.mission.chapter.breached=context.equals("K1-1/3");
        c.mission.settle(c,FieldMission.SUCCESS,target,false,new int[4],0);
        require(!c.mission.active(),"mission failed to settle");
        if(context.equals("K4-3/3")){
            var after=c.stories.page(c,s.key);
            same("storehouse choices",3,after.options().length);
            same("share decision",ChapterResults.SHARE,after.options()[0].packet()&31);
            if(requested==0)same("distribute",alternate("分给矿工和村民"),after.options()[0].label());
            c.command("story",s.key,after.options()[0].packet());
        }
        if(!order.delivery.isEmpty()){
            var page=c.stories.page(c,s.key);
            require(c.stories.busy(s.key)&&page.place()>=0,"cargo delivered before the journey");
            same("after the battle",order.delivery,c.sites.get(page.place()).name);
        }
        return where;
    }
    private static void action(Campaign c,int k,int id){
        var page=c.stories.page(c,k);
        for(var o:page.options())if((o.packet()&31)==id){
            require(o.available(),o.label()+" blocked "+o.blocked());
            c.command("story",k,o.packet());return;
        }
        throw new AssertionError(context+" · missing action "+id+" · "+page.guide());
    }
    private static String expedition(Campaign c,Scene s,Choice choice,String[] prior){
        int k=s.key,code=100*k+10*s.act+s.choices.indexOf(choice)+1;
        var page=c.stories.page(c,k);
        same("signed expedition",code,c.stories.taskCode(k));
        require(Arrays.equals(prior,page.history()),"premature expedition history");
        if(code==123||!choice.start.isEmpty())same("acceptance speech",code==123?choice.reply:choice.start,page.speech());
        if(code==423){
            same("acceptance speech",requested==0?alternate("别点灯，伸手摸就是了。"):ChapterDocket.LANTERN,page.speech());
            if(requested==0)source(page.speech());
        }
        if(ChapterTasks.translation(code)){
            int t=c.time;
            for(int round=0;round<3;round++){
                page=c.stories.page(c,k);
                same("translation at the ford",21,page.place());
                same("topic",ChapterDocket.WORDS[round],page.speech());
                same("translation choices",code<=542?1:2,page.options().length);
                action(c,k,code<=542?ChapterDocket.HARD:ChapterDocket.SOFT);
            }
            same("talks duration",4*PER_HOUR,c.time-t);
            return "白石渡";
        }
        if(code==1221){
            same("load wheat",0,page.place());visit(c,0);
            same("grain delivery",2,c.stories.page(c,k).place());visit(c,2);
            require(c.routes.opened()&&!c.routes.active(code),"grain not delivered");
            return "青禾村 → 石泉村";
        }
        if(code==1013||code==1322){
            require(c.routes.active(code),"missing convoy");
            if(code==1322){
                // Half-way along a real route. Do not teleport a completed
                // captive to the castle merely to obtain an ambush scene.
                var a=c.sites.get(16);var b=c.sites.get(8);
                var road=c.route(a.x,a.y,b.x,b.y);
                for(int tile:road){
                    c.x=tile%Terrain.W;c.y=tile/Terrain.W;c.here=-1;
                    c.time++;c.stories.tick(c);c.routes.tick(c);
                    if(c.routes.pauseQuestion())action(c,k,ChapterDocket.FIRST+2);
                    if(c.routes.engagement(k)==code)break;
                }
            }else sail(c);
            if(c.routes.engagement(k)==code){
                action(c,k,ChapterDocket.ENTER);
                require(c.mission.active()&&c.mission.valid(c)&&c.mission.chapter!=null&&
                    c.mission.chapter.code==code,"missing convoy skirmish");
                if(atConfirmation(c))return c.sites.get(c.mission.site).name;
                c.mission.settle(c,FieldMission.SUCCESS,1,false,new int[4],0,0,null);
            }
            if(code==1013)sail(c);
            visit(c,code==1013?23:8);
            require(!c.routes.active(code),"convoy stalled");
            return code==1013?"双桅镇 → 海崖村":"银杉镇 → 雾峡堡";
        }
        int site=switch(code){
            case 122,123->19;case 232->9;case 423,441->24;case 521->32;
            case 721->46;case 1311->18;case 1412->15;default->throw new AssertionError("expedition "+code);
        };
        same("expedition site",site,page.place());
        visit(c,site);
        int open=switch(code){case 122->22;case 1412->21;default->c.hour();};
        elapse(c,Math.floorMod(open*PER_HOUR-c.time,PER_DAY));
        action(c,k,ChapterDocket.ENTER);
        var b=c.mission.chapter;
        require(c.mission.active()&&b!=null&&b.code==code&&c.mission.valid(c),"wrong scene "+code);
        same("field site",site,c.mission.site);locations++;
        String name=c.sites.get(site).name;
        if(atConfirmation(c))return name;
        int target=switch(code){case 441->9;case 721->7;case 123->1;default->3;};
        if(code==521||code==1311)b.flags=7;
        if(code==123)b.stage=2;
        if(code==232)b.extra=1;
        if(code==721)b.extra=7;
        c.mission.settle(c,FieldMission.SUCCESS,target,false,new int[4],0);
        require(!c.mission.active(),"active after settlement");
        if(code==1412)elapse(c,Math.floorMod(6*PER_HOUR-c.time,PER_DAY));
        return name;
    }
    private static void sail(Campaign c){
        for(int i=0;i<3000&&c.routes.shipVisible()&&c.routes.engagement(10)==0;i++){
            c.x=c.routes.shipX();c.y=c.routes.shipY();c.here=-1;
            var to=c.sites.get(23);
            if(Math.hypot(c.x-to.x,c.y-to.y)<.01)c.here=23;
            c.time++;c.stories.tick(c);c.routes.tick(c);
        }
    }
    private static String complete(Campaign c,Scene s,Choice a,Plan plan,String[] prior,Engagement order){
        if(plan.event==TASK)return expedition(c,s,a,prior);
        int k=s.key;
        String field="";
        for(int destination:plan.route){
            task(c,s,a,prior,destination,false);
            if(plan.event==FOREST)c.stories.onFoot(c,false,true);
            visit(c,destination);
            if(order!=null){
                if(field.isEmpty())field=engage(c,s,a,prior,order);
                else field+=" → "+c.sites.get(c.here).name;
                if(atConfirmation(c))return field;
            }
        }
        if(plan.event==TAKE){
            task(c,s,a,prior,9,false);
            c.war.cede(c,9,0);visit(c,9);
        }
        if(plan.wait>0){
            int site=plan.hold==-1?c.here:plan.hold;
            task(c,s,a,prior,site,false);
            if(plan.event==WALK){
                var p=Realm.PLACES[44];
                for(int i=0;i<plan.wait;i++){
                    c.stories.onFoot(c,false,false);
                    c.setFoot(p.bx()+((i&1)==0?1:-1),p.bz(),true);elapse(c,1);
                }
            }else{
                if(site>=0&&site!=c.here)visit(c,site);
                elapse(c,plan.wait-1);task(c,s,a,prior,site,false);elapse(c,1);
            }
        }
        switch(plan.event){
            case WIN->{
                task(c,s,a,prior,-1,false);
                c.stories.battle(c,Dominion.lord(c,7),true,-1,-1,null,0,0);
            }
            case NIGHTS->{task(c,s,a,prior,40,false);elapse(c,34*PER_HOUR);}
            case SWORN->{task(c,s,a,prior,-1,false);elapse(c,28*PER_DAY);}
        }
        if(order!=null&&order.delivery.isEmpty())return engage(c,s,a,prior,order);
        var finish=task(c,s,a,prior,-1,true);
        same("report ticket",10,finish.packet()&31);
        require(finish.label().contains(Stories.name(k)),"wrong report recipient");
        c.command("story",k,finish.packet());
        return field;
    }
    private static void terms(Campaign c,Plan p,String hint){
        require(!hint.isBlank(),"empty choice hint");
        if(p.purse>p.price)require(hint.contains(p.purse+" 银"),"undisclosed wealth gate");
        if(p.price>0)require(hint.contains("支付 "+p.price+" 银"),"undisclosed cost");
        if(p.units>0)require(hint.contains("交付 "+p.units+" 份"+Campaign.GOODS[p.good]),"undisclosed cargo");
        if(p.fame>0)require(hint.contains("声望须满 "+p.fame+" 点"),"undisclosed renown gate");
        if(p.deadline>0)require(hint.contains("限 "+(p.deadline%PER_DAY==0?p.deadline/PER_DAY+" 天":p.deadline/PER_HOUR+" 小时")+" 内办妥"),"undisclosed deadline");
        if(p.wait>0)require(hint.contains(p.wait/PER_HOUR+" 小时"),"undisclosed duration");
        int start=0;
        for(int site:p.route){
            String name=c.sites.get(site).name;
            int at=hint.indexOf(name,start);
            require(at>=0,"missing waypoint "+name+" in "+hint);
            start=at+name.length();
        }
    }
    // A live survey has no access to the manuscript files. Construct the
    // independently expected outcome from the scenario and the chosen route.
    // Full manuscript checks also verify the exact signed words below.
    private static String victory(Scene scene,int n,String initial){
        int code=scene.key*100+scene.act*10+n;
        require(ChapterResults.early(code),"wrong victory for "+code);
        var sample=new ChapterResults(code,0);
        sample.report=new ChapterBattle();sample.report.code=code;
        sample.outcome=FieldMission.SUCCESS;
        if(code==ChapterBattle.STORE)sample.decision=ChapterResults.SHARE;
        String message=sample.response(initial);
        require(!message.isBlank()&&!message.equals(initial),"victory line absent");
        if(requested==0)same("post-battle script",alternate(openingReply.get(context)),message);
        return message;
    }
    private static String signedVariant(Campaign c,Scene scene,int pick,boolean alternateRoute,String expected){
        int variant=c.stories.context(c,scene.key,scene.act);
        require((variant&StoryVariants.SETTLED)!=0&&((variant&StoryVariants.THIRD)!=0)==alternateRoute,
            "missing alternate conclusion");
        String words=StoryVariants.chapter(scene.key,scene.act,variant).answers()[pick-1].reply();
        if(requested==0)same("alternate conclusion",expected,words);
        return words;
    }
    private static void read(Campaign c,Scene s,int n,boolean main){
        int k=s.key;
        context=s.id+"/"+n;
        if(s.act>1)elapse(c,k<8?Stories.DAYS:6*PER_HOUR);
        elapse(c,Math.floorMod((context.equals("C1-2/3")?10:20)*PER_HOUR-c.time,PER_DAY));
        int site=k<8?partnerSite(k,s.act):courtSite(c,k,s.act,Stories.seat(c,k));
        visit(c,site);
        var page=c.stories.page(c,k);
        same("prior progress",s.act-1,c.stories.stage(k));
        same("earlier history",s.act-1,page.history().length);
        require(page.chapter().endsWith("《"+s.title+"》"),"chapter mismatch "+page.chapter());
        Scene original=s;
        s=actual(c,original);
        same("spoken line",s.speech,page.speech());
        same("displayed objective",s.goal,page.guide());
        same("line title",StoryText.ALL[k].title(),page.title());
        require(page.options().length>=s.choices.size(),"missing answers");
        for(int i=0;i<page.options().length;i++){
            var o=page.options()[i];
            if(i<s.choices.size()){
                same("choice order",s.choices.get(i).label,o.label());
                same("choice ticket",i+1,o.packet()&31);
            }else require((o.packet()&31)==11||(o.packet()&31)>=ChapterDocket.ENTER,"unexpected extra answer");
        }
        var selected=page.options()[n-1];
        var a=s.choices.get(n-1);
        require(selected.available(),"unavailable "+selected.blocked());
        var obligation=plan(c,k,s.act,n);
        terms(c,obligation,selected.hint());
        Engagement order=engagements.get(context);
        same("physical encounter",order!=null,obligation.event==FIGHT);
        if(order!=null){
            if(requested==0)require((s.goal+a.direction).contains(order.site),"battlefield not named in manuscript");
            require(selected.hint().contains(order.site),"battlefield missing from terms");
            same("delivery stages",order.delivery.isEmpty()?0:2,obligation.route.length);
            if(!order.delivery.isEmpty()){
                int start=a.direction.indexOf(order.site);
                if(requested==0)require(start>=0&&a.direction.indexOf(order.delivery)>start,"manuscript delivery order");
                int strike=selected.hint().indexOf(obligation.how);
                require(strike>selected.hint().indexOf(order.site)&&strike<selected.hint().indexOf(order.delivery),
                    "battle hidden or advertised after delivery");
            }
        }
        if(main&&stopBeforeSignature)return;
        int before=c.gold;
        c.command("story",k,selected.packet());
        boolean pending=c.stories.busy(k);
        String signed=c.stories.page(c,k).guide();
        String field="";
        require(pending||order==null,"field operation skipped");
        if(!a.start.isEmpty()){
            require(pending,"acceptance line was skipped");
            same("spoken before completing",a.start,c.stories.page(c,k).speech());
        }
        if(pending){
            same("advance payment",before-obligation.price,c.gold);
            field=complete(c,s,a,obligation,page.history(),order);
            if(atConfirmation(c))return;
            if(order!=null)same("battle and delivery",order.site+
                (order.delivery.isEmpty()?"":" → "+order.delivery),field);
        }
        var result=c.stories.page(c,k);
        same("one signed choice",n,c.stories.choice(k,s.act));
        same("completed chapter",s.act,c.stories.stage(k));
        // The original table and acceptance speech are audited separately.
        // This runner signs the confession, escapes with the warehouse seal
        // and hands out all nine keys. Compare the appropriate final words.
        String recorded=switch(context){
            case "C1-2/3"->ChapterTasks.inkReply(true);
            case "C4-2/3"->ChapterTasks.loftReply(3);
            case "C4-4/1"->ChapterTasks.heldPass(c)?a.reply:ChapterTasks.HIDDEN_KEYS;
            case "G1-3/3"->{
                require(c.career.realm!=Dominion.CROWN&&(c.compact.decrees.pledged&(1<<2))!=0,"missing fleet pledge");
                yield signedVariant(c,s,n,true,alternate("行，我跟你。可你还没自己的旗，船先停在双桅镇。哪天你立了旗，捎个话，我当天就起锚。"));
            }
            case "G5-3/3"->{
                require(c.career.realm!=Dominion.CROWN&&(c.compact.decrees.pledged&(1<<11))!=0,"missing accounts pledge");
                yield signedVariant(c,s,n,false,alternate("行，哪天你立了门户，叫人来接我。账册我先抱着。丑话说在前头，我头一个查的就是你的账。"));
            }
            case "G3-2/2"->signedVariant(c,s,n,c.war.nations[3].ruler==7,a.reply+(c.war.nations[3].ruler==7?
                alternate("……冠都塞我手里了，还能怎么着？别喊，城里人还睡着呢。"):alternate("没闹成也好。那几个动刀的得连夜走，我去送送。")));
            default->a.reply;
        };
        String reply=openingReply.containsKey(context)?victory(s,n,recorded):recorded;
        same("reply",reply,result.speech());
        require(result.chapter().contains(s.title)&&Arrays.stream(result.options()).allMatch(o->
            (o.packet()&31)>=ChapterDocket.ENTER),"reply already replaced");
        String title=Stories.name(k)+"《"+s.title+"》";
        var log=c.chronicle.pages.stream().filter(e->e.title.equals(title)&&e.answer.equals(a.label)).toList();
        same("dated chronicle entry",1,log.size());
        var entry=log.get(0);
        boolean receipt=order!=null||obligation.event==TASK;
        require((entry.day==c.day()||obligation.event==TASK&&entry.day==c.day()-1)&&
            (receipt?entry.detail.startsWith(recorded)&&entry.detail.contains(reply):entry.detail.equals(recorded)),
            "wrong reply "+entry.detail);
        var expected=Arrays.copyOf(page.history(),s.act);
        expected[s.act-1]="第 "+entry.day+" 日，《"+s.title+"》\n"+Stories.name(k)+"：“"+s.speech+"”\n我选了「"+a.label+"」。\n"+recorded;
        if(receipt){
            String note=result.history()[s.act-1];
            require(note.startsWith(expected[s.act-1])&&note.contains(reply),"lost encounter dialogue");
            expected[s.act-1]=note;
        }
        require(Arrays.equals(result.history(),expected),"mismatched memory "+Arrays.toString(result.history()));
        receiptChecks++;
        if(!main)return;
        branches++;
        if(pending)staged++;
        if(obligation.event==FIGHT)combat++;
        if(obligation.price>0||obligation.units>0)contracts++;
        var draft=original.choices.get(n-1);
        String sources=java.util.stream.Stream.of(byBranch.getOrDefault(original.id,""),byBranch.getOrDefault(context,""),
            provenance(original.speech,s.speech),provenance(draft.label,a.label),
            provenance(draft.reply,a.reply),provenance(a.reply,recorded)).filter(line->!line.isEmpty()).distinct().collect(java.util.stream.Collectors.joining(" / "));
        report.add(String.join("\t",context,Stories.name(k),s.title,s.goal,a.label,a.direction,
            selected.hint(),pending?signed:"",a.reply,field,reply,s.speech,sources));
        int since=c.time-((entry.day-1)*PER_DAY+entry.hour*PER_HOUR+entry.minute/6);
        elapse(c,Math.max(0,(k<8?Stories.DAYS:6*PER_HOUR)-since-1));
        same("reply before next chapter",reply,c.stories.page(c,k).speech());
        elapse(c,1);
        require(Arrays.equals(c.stories.page(c,k).history(),expected),"lost earlier entry");
    }
    public static synchronized void main(String[] args)throws Exception{
        reset();
        try{audit(args);}finally{reset();}
    }
    private static void audit(String[] args)throws Exception{
        if(args.length>2)throw new IllegalArgumentException("CheckManuscript [script.txt] [review.tsv]");
        Path script=args.length>0?Path.of(args[0]):Path.of("design","claude","八十章人物台词.txt");
        Path output=args.length<2?null:Path.of(args[1]);
        if(output!=null&&Files.exists(output)&&Files.isSameFile(script,output))
            throw new IllegalArgumentException("Refusing to overwrite the manuscript");
        dialogue(script);
        edition(script);
        manuscript(script);
        require(edition.isEmpty(),"unmatched approved text "+edition.keySet());
        require(chapters.isEmpty(),"unmatched dialogue revision "+chapters.keySet());
        continuity(script);
        report.add("id\t人物\t章节\t目标\t选项\t原稿设计注\t签字前提示\t待办事项\t回话\t实测战场及交付地\t结算时回话\t开场\t复审稿出处");
        for(var s:scenes.values())for(int n=1;n<=s.choices.size();n++)read(opening(s,n),s,n,true);
        same("visited choices",230,branches);
        same("physical encounters",engagements.size(),combat);
        if(output!=null)Files.write(output,report);
        System.out.println("MANUSCRIPT_OK scenes="+scenes.size()+" fields="+fields+" quoteChanges="+quotes+
            " branches="+branches+" pending="+staged+" battles="+combat+" paid="+contracts+
            " destinationChecks="+locations+" receiptChecks="+receiptChecks+" reviewTexts="+revised.size());
    }
}
