package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Arrays;
import java.util.Set;
import java.util.HashSet;
import java.util.function.Predicate;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_U;

/** Council, charters and treaties in a disposable local campaign. Fixtures only
 * prepare meetings. All index turns, reviews, payments and laws use the real UI. */
final class SurveyDiplomacy {
    private static int opened,turns,indices,aligned,formats,portraits,locked,reviewed,signed;
    private static int variant,columns;
    private static Campaign previous,current;
    private static volatile String failure;
    private static CompoundTag initial;
    private static final Set<Integer> pages=new HashSet<>();

    private enum Scene { COUNCIL, INDEPENDENT, HALL, CRISIS, WINTER, CEDED, COLUMN }

    private static Stories.Option offer(Campaign c,int id,int action){
        return Arrays.stream(Council.page(c,id).options()).filter(o->(o.packet()&31)==action)
            .findFirst().orElseThrow(()->new AssertionError("missing offer "+id+"/"+action));
    }
    private static void take(Campaign c,int id,int action){
        var option=offer(c,id,action);check(option.available(),"fixture "+option.blocked());
        c.command("council",id,option.packet());
    }
    private static void office(Campaign c,int side,int rank,int hero){
        c.career.realm=c.gear.color=side;c.career.rank=rank;c.career.patron=hero;
    }
    private static void go(Campaign c,int site){
        var p=Realm.PLACES[site];c.setFoot(p.bx(),p.bz(),true);
        check(c.here==site,"not present "+site);
    }
    private static void prepare(Campaign c,Scene scene){
        switch(scene){
            case COUNCIL->{
                go(c,16);office(c,2,5,4);c.renown=37;c.gold=0;
                c.audience.bonds[4].trust=c.audience.bonds[5].trust=10;
                var n=c.war.nations[2];n.food=20;n.discord=86;n.morale=83;
                n.top=new int[]{11,1,0};
                c.compact.estates.week(c);
            }
            case INDEPENDENT->{
                office(c,0,2,0);
                c.sites.get(0).lord=c.sites.get(1).lord=Dominion.HOLDER;
                c.command("rebel",0,0);take(c,MusterRoll.BANNER,2);
                c.gold=2400;c.renown=60;
            }
            case HALL->{
                go(c,21);c.renown=60;c.gold=396;
                for(int i=0;i<6;i++)c.compact.copy(i);
                take(c,650,1);
                for(int i=0;i<7;i++){c.time+=Campaign.PER_DAY;c.compact.congress.day(c);}
            }
            case CRISIS->{
                c.gold=90;c.war.peace(c,0,2,112);c.war.relate(5,6,-45);
                c.war.nations[5].food=20;go(c,39);
                var crisis=c.compact.congress.crises;crisis.arrived(c);
                c.time=21*Campaign.PER_DAY+60;crisis.day(c);crisis.week(c,true);
            }
            case CEDED->{
                office(c,0,3,0);c.war.cede(c,1,2);go(c,1);
                check(c.sites.get(1).guards()==0,"an empty gate was expected");
            }
            case COLUMN->{
                ColumnStage.muster(c);
                check(c.career.attached>=0&&c.domain.campSupport(c,25)==24,"column absent");
            }
            case WINTER->{
                c.time=84*Campaign.PER_DAY+60;
                c.gold=120;c.compact.congress.week(c);
            }
        }
        c.paused=true;
        check(c.encounter<0&&!c.mission.active()&&c.domain.siege<0,"unsafe chamber "+scene);
    }

    private static void stage(Scene scene){
        act("prepare "+scene,v->{
            previous=v.c;
            SurveyTowns.drive(v.mc,p->{
                try{
                    var server=p.getServer();
                    check(server!=null&&"diplomacy".equals(System.getProperty("blockcrown.survey"))&&
                        Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                        server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                        p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not the survey world");
                    var original=CampaignData.get(p);
                    check(original!=null&&original.state.seed==143748L&&original.state.paused&&
                        original.state.encounter<0&&!original.state.mission.active(),"unsafe operation");
                    if(initial==null){
                        check(original.state.time==60&&original.state.career.realm<0,"not a fresh ledger");
                        initial=original.save(new CompoundTag()).copy();
                    }
                    var staged=CampaignData.load(initial.copy());prepare(staged.state,scene);
                    var loaded=CampaignData.load(staged.save(new CompoundTag()));
                    for(int section:new int[]{0,1,3})
                        check(Council.entries(staged.state,section).equals(Council.entries(loaded.state,section)),
                            "directory lost on reload "+section+" "+scene);
                    server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),loaded);
                    check(CampaignData.get(p)==loaded,"save not restored");
                    loaded.setDirty();Net.sendView(p,loaded.state,0);
                }catch(RuntimeException|AssertionError e){failure=e.toString();}
            });
        });
        waitFor("fresh snapshot "+scene,v->{
            check(failure==null,failure);if(v.c==previous)return false;
            current=v.c;press(v.map,scene==Scene.COLUMN?org.lwjgl.glfw.GLFW.GLFW_KEY_K:GLFW_KEY_U);return true;
        });
    }
    private static void end(){
        act("close",v->{unchanged(v);v.click("×");});
        act("atlas",v->check(tab(v.map,"MAP")&&v.c==current,"stale page"));
    }
    private static void unchanged(View v){
        check(v.c==current&&tab(v.map,"REALM")&&number(v.court,"landPage")==3,"left U or committed while reading");
    }
    private static String mode(View v){return read(v.council,"view").toString();}
    private static boolean narrow(View v){return (boolean)read(v.council,"narrow");}
    private static int textLeft(View v){return narrow(v)?number(v.council,"x"):number(v.council,"split")+8;}
    private static String clean(String t){return t.replaceAll("[\\s　]+","");}
    private static String style(){return ((variant&1)==1?"small":"wide")+((variant&2)==0?"-mc":"-book");}
    private static Box link(View v,Predicate<Ink> key){
        Box result=null;
        for(Box b:v.buttons)for(Ink row:v.ink)if(key.test(row)&&b.contains(row.box())){
            check(result==null||b.equals(result),"duplicate target "+row.text());result=b;
        }
        return result;
    }
    private static void tabAt(int section){
        act("tab "+section,v->{
            unchanged(v);
            var button=link(v,i->i.box().y()<number(v.council,"top")&&Council.TABS[section].equals(i.text()));
            check(button!=null,"missing tab "+section);button.hit(v.map);
        });
    }
    private static boolean matches(String title,String label){
        return title.equals(label)||label.endsWith("…")&&label.length()>2&&title.startsWith(label.substring(0,label.length()-1));
    }
    private static void find(int section,int id){
        tabAt(section);
        waitFor("index "+id,v->{
            unchanged(v);check(number(v.council,"section")==section,"wrong register");
            var list=Council.entries(v.c,section);
            var entry=list.stream().filter(e->e.id()==id).findFirst()
                .orElseThrow(()->new AssertionError("not in register "+id+" "+list));
            if(narrow(v)&&!mode(v).equals("LIST")){v.click("目录");return false;}
            int limit=number(v.council,narrow(v)?"right":"split"),top=number(v.council,"top");
            var hit=link(v,i->i.box().x()<limit&&i.box().y()>top+13&&matches(entry.title(),i.text()));
            if(hit!=null){hit.hit(v.map);return true;}
            var back=link(v,i->i.box().x()<limit&&i.text().equals("<"));
            var next=link(v,i->i.box().x()<limit&&i.text().equals(">"));
            // Landing can focus the last urgent item in a wide directory.
            // Compare actual row order before choosing a direction.
            int first=list.size();
            for(int i=0;i<list.size();i++){
                String title=list.get(i).title();
                if(link(v,k->k.box().x()<limit&&k.box().y()>top+13&&matches(title,k.text()))!=null){first=i;break;}
            }
            var button=list.indexOf(entry)<first?back:next;
            check(button!=null,"unreachable "+entry+" page="+number(v.council,"indexPage"));
            button.hit(v.map);indices++;return false;
        });
    }
    private static void turn(View v){
        var next=link(v,i->i.box().x()>=textLeft(v)&&(i.text().equals("下页")||i.text().equals(">")));
        check(next!=null,"no next page");next.hit(v.map);turns++;
    }
    private static void checkAt(View v,int id,String screen){
        unchanged(v);
        check(Integer.valueOf(id).equals(read(v.council,"selected"))&&mode(v).equals(screen),
            "not at "+id+"/"+screen+" got "+read(v.council,"selected")+"/"+mode(v));
    }
    private static boolean picture(int id){
        return id==209||id==667||((variant==0||variant==3)&&
            (id==103||id==602||id==400||id==401||id==650||id==642||id==225||id==830));
    }
    private static void open(int section,int id){
        find(section,id);
        var text=new StringBuilder();
        waitFor("read "+id,v->{
            checkAt(v,id,"LETTER");
            var sheet=Council.page(v.c,id);
            int leaf=number(v.council,"leaf"),right=number(v.council,"right");
            int x=textLeft(v),w=right-x;
            if(sheet.speaker()>=0){
                int cw=(boolean)read(v.council,"tight")?Math.min(79,w*3/10):Math.min(108,Math.max(98,w*34/100));
                x+=cw+9;
                var actor=(Soldier)read("ConversationActor","current");
                check(actor!=null&&actor.face()==sheet.speaker()&&actor.getId()<0&&
                    v.mc.level.getEntity(actor.getId())==null,"wrong speaker "+id+" "+sheet.speaker());
                portraits++;
            }
            if(leaf==0&&picture(id))photo(id+"-"+style());
            for(var row:v.ink)if(row.box().x()==x+1){
                String s=row.text();text.append(s);
                if(s.contains("    ")&&s.matches(".*[0-9].*")&&!s.matches(".*[「」“”].*")){
                    int inset=right-x-3-row.box().w();
                    check(inset>=0&&inset<9,"ragged field "+id+" inset="+inset+" "+s);
                    aligned++;formats|=1<<variant;
                }
            }
            if(leaf+1<number(v.council,"leaves")){turn(v);return false;}
            String full=clean(sheet.subtitle()+String.join("",sheet.lines()));
            check(clean(text.toString()).contains(full),"missing line "+id+" expected "+full+" saw "+text);
            pages.add(id);opened++;
            Survey.trace("DIPLOMACY_READ id="+id+" view="+style()+" leaves="+(leaf+1)+
                " main="+full.length()+" speaker="+sheet.speaker()+" options="+sheet.options().length);
            return true;
        });
    }
    private static void review(int id,int action,int deficit,boolean sign){
        act("review "+id+"/"+action,v->{
            checkAt(v,id,"LETTER");
            int n=(int)Arrays.stream(Council.page(v.c,id).options()).filter(Stories.Option::available).count();
            v.click(n==0?"查看条件":"可选 "+n+" 项");
        });
        waitFor("choice "+id+"/"+action,v->{
            checkAt(v,id,"ACTIONS");
            var o=offer(v.c,id,action);
            int x=textLeft(v);
            var choice=link(v,k->k.box().x()>=x+16&&matches(o.label(),k.text()));
            if(choice!=null){choice.hit(v.map);return true;}
            check(number(v.council,"choicePage")+1<number(v.council,"choicePages"),"missing option "+o);
            turn(v);return false;
        });
        var print=new StringBuilder();
        waitFor("terms "+id+"/"+action,v->{
            checkAt(v,id,"CHECK");var o=offer(v.c,id,action);
            check(o.equals(read(v.council,"review")),"wrong option "+id);
            for(var r:v.ink)if(r.box().x()==textLeft(v)+1)print.append(r.text());
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                check(v.find("确认执行")==null,"premature signature");turn(v);return false;
            }
            String all=clean(print.toString());
            check(all.contains(clean(o.label()+o.hint()+o.blocked()))&&
                all.contains("声望"+v.c.renown+"点")&&all.contains("余银"+v.c.gold+"银"),
                "missing cost or condition "+id+" "+o+" in "+print);
            boolean protectedGate=id==202&&action==6;
            if(!protectedGate&&(id==202||id==642||id==222)&&(variant==1||variant==2))photo(id+"-cost-"+style());
            reviewed++;
            if(protectedGate){
                check(!o.available()&&all.contains("96小时才能进攻")&&v.find("确认执行")==null,
                    "new flag exposed "+print);
                v.require("条件未足");locked++;
            }else if(deficit>0){
                check(!o.available()&&all.contains("尚缺"+deficit+"银")&&v.find("确认执行")==null,
                    "bad shortfall "+deficit+" "+print);
                v.require("条件未足");locked++;
            }else{
                check(o.available(),"unexpectedly blocked "+o);
                v.button("确认执行");
            }
            if(!sign)v.click("返回选项");
            else{previous=v.c;v.click("确认执行");}
            return true;
        });
        if(!sign){
            act("unchanged "+id,v->{checkAt(v,id,"ACTIONS");v.click("返回详情");});
            return;
        }
        waitFor("ratify "+id,v->{
            if(v.c==previous)return false;
            current=v.c;unchanged(v);
            if(id==220){
                check(v.c.career.rank==7&&v.c.career.realm==Dominion.CROWN&&Council.page(v.c,220)==null&&
                    Council.page(v.c,222)!=null&&Council.page(v.c,225)!=null,"throne not granted");
            }else if(id==222){
                var sheet=Council.page(v.c,222);
                check(sheet!=null&&sheet.title().equals("现行法令")&&v.c.gold==previous.gold&&
                    Arrays.stream(sheet.options()).noneMatch(Stories.Option::available),"law failed or charged twice");
            }
            signed++;return true;
        });
    }
    private static void column(boolean withdraw){
        stage(Scene.COLUMN);
        act("column at the wall",v->v.click("驻地与围城"));
        act("join the one camp",v->{
            var c=v.c;
            var claim=c.domain.control(c,25);
            check(c==current&&c.domain.campSupport(c,25)==24&&claim.contains("主攻 16 人")&&
                claim.contains("协攻 8 人")&&claim.endsWith("主将接管，本队不留守"),"wrong column "+claim);
            v.require(claim);
            photo("camp-"+style());v.click("随军围攻"+c.sites.get(25).name);
        });
        waitFor("marshal acknowledges",v->{
            if(v.c==current)return false;
            var c=v.c;
            check(c.domain.siege==25&&c.domain.marshal==c.career.attached&&c.domain.marshal>=0&&
                c.time==current.time&&c.domain.sieges==current.domain.sieges&&
                Dominion.lord(c,10).readyAt==Dominion.lord(current,10).readyAt,"reset camp or changed authority");
            current=c;v.click("发起强攻");return true;
        });
        waitFor("account for actual columns",v->{
            if(v.c==current)return false;
            var c=v.c;var site=c.sites.get(25);
            check(c.encounter>=0&&c.career.support(c)==24&&c.career.reinforcement(c)==Dominion.lord(c,11)&&
                c.parties.get(c.encounter).origin==25&&c.opposition()==site.guards(),"missing troops at the walls");
            v.require("我军 "+(c.count()+1+24)+" 人");v.require("敌军 2 人");
            v.require(c.domain.control(c,25));v.button("随主将上阵");v.button("撤离");v.button(c.roll.tactic(c));
            photo("muster-"+style());current=c;v.click(withdraw?"撤离":c.roll.tactic(c));return true;
        });
        waitFor("ownership after "+(withdraw?"departure":"victory"),v->{
            if(v.c==current)return false;
            var c=v.c;var town=c.sites.get(25);var first=Dominion.lord(c,10);
            check(c.domain.siege<0&&c.encounter<0&&c.paused&&c.count()==current.count()&&
                Dominion.lord(c,11).count==19,"wrong casualties or no exit");
            if(withdraw)check(c.career.attached<0&&c.here!=25&&town.faction==4&&town.guards()==2&&
                town.lord==current.sites.get(25).lord&&first.camp==25&&first.count==23,"withdrawal changed ownership");
            else check(town.faction==5&&town.lord==10&&town.guards()==4&&first.count==19&&first.camp<0,
                "wrong owner or double garrison charge");
            Survey.trace("DIPLOMACY_COLUMN withdraw="+withdraw+" support=24 guards="+town.guards()+
                " owner="+town.lord+" chief="+first.count+" wing="+Dominion.lord(c,11).count+" party="+c.count());
            columns++;current=c;return true;
        });
    }
    private static void round(int layout){
        size((layout&1)!=0,(layout&2)!=0);
        act("format "+layout,v->{
            variant=layout;
            check(v.map.width==((layout&1)!=0?320:720)&&serif()==((layout&2)!=0),"wrong type");
        });
        stage(Scene.COUNCIL);
        open(0,103);
        open(1,202);review(202,1,120,false);
        open(1,209);review(209,1,120,false);
        open(1,210);
        open(0,602);review(602,1,120,false);
        end();
        stage(Scene.INDEPENDENT);
        open(1,220);review(220,1,0,true);
        open(1,222);review(222,2,0,true);
        open(1,225);open(1,830);
        end();
        stage(Scene.HALL);
        open(0,650);review(650,3,0,false);
        open(0,651);review(651,17,0,false);
        open(0,660);open(0,667);
        open(3,400);open(3,401);open(3,410);open(3,417);
        end();
        stage(Scene.CRISIS);
        open(0,642);review(642,1,150,false);end();
        stage(Scene.WINTER);
        open(0,620);end();
        if((layout&1)!=0){
            stage(Scene.CEDED);
            open(1,202);review(202,6,0,false);end();
            act("K protected town",v->press(v.map,org.lwjgl.glfw.GLFW.GLFW_KEY_K));
            act("camp",v->v.click("驻地与围城"));
            act("protected offer",v->{
                String delay=Dominion.assaultDelay(v.c,1);
                check(v.c==current&&v.c.here==1&&delay.contains("96 小时")&&
                    v.find("扎营包围"+v.c.sites.get(1).name)==null&&v.find("查看军籍")==null,"premature camp");
                v.require(delay);v.require("易主保护期间不能发起新的围攻。");photo("ceded-"+style());v.click("×");
            });
            column(layout==3);
        }
    }
    private static void plan(){
        opened=columns=turns=indices=aligned=formats=portraits=locked=reviewed=signed=0;
        initial=null;previous=current=null;failure=null;pages.clear();
        for(int format=0;format<4;format++)round(format);
        act("coverage",v->check(formats==15&&opened==78&&pages.size()==19&&turns>=8&&indices>0&&
            aligned>=100&&portraits>=20&&reviewed==34&&locked==18&&signed==8&&columns==2,"incomplete reach "+pages));
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"diplomacy",SurveyDiplomacy::plan,()->"formats="+formats+" opened="+opened+
            " unique="+pages.size()+" turns="+turns+" indices="+indices+" aligned="+aligned+
            " portraits="+portraits+" locked="+locked+" reviewed="+reviewed+" signed="+signed+" columns="+columns);
    }
}
