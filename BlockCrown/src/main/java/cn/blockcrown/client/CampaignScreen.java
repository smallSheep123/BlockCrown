package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Net;
import cn.blockcrown.Armoury;
import cn.blockcrown.SmithSteel;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.CampVoices;
import cn.blockcrown.sim.TradeGuide;
import cn.blockcrown.sim.ChapterTasks;
import cn.blockcrown.sim.TradeRoutes;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.MusterRoll;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Practice;
import cn.blockcrown.sim.Wardrobe;
import cn.blockcrown.sim.Strategy;
import cn.blockcrown.sim.Raid;
import cn.blockcrown.sim.Roadfolk;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.EquipmentSlot;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.ReportLines;
import cn.blockcrown.sim.LocalTrade;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Terrain;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Server snapshots own the simulation. Only the camera and the selected ledger live here. */
public final class CampaignScreen extends Screen {
    private static final int INK = 0xFF3B2C20, DEEP = 0xFF251E1A, WALNUT = 0xFF4A3427;
    private static final int COPPER = 0xFF996A3D, BRASS = 0xFFC79B5C, GOLD = 0xFFF4CC76;
    private static final int PAPER = 0xFFE6D5AC, LIGHT = 0xFFFFEEC8, MUTED = 0xFF755438;
    private static final int GREEN = Heraldries.GREEN, RED = Heraldries.RED;
    private static final int TOP = 40, FOOT = 37;
    private static final String[] TABS = {"舆图", "军伍", "市场", "差事", "战报","行装","军役","领地","人物","风土"};
    static final int MAP = 0, ARMY = 1, TRADE = 2, QUEST = 3, LOG = 4, GEAR=5,SERVICE=6,REALM=7,PEOPLE=8,ATLAS=9,SCHOOL=10,TALENTS=36,TOURNEY=37,FIELD_RECORD=38,FORGE=Net.FORGE_PAGE;
    private final ForgeBook forge=new ForgeBook(this);
    private final FieldRecordBook fieldRecord=new FieldRecordBook(this);
    private final TourneyBook tourney=new TourneyBook(this);
    private final TalentsBook talents=new TalentsBook(this);
    private final PeopleBook people=new PeopleBook(this);
    private final BattleBrief brief=new BattleBrief(this);
    private final HarbourBook harbour=new HarbourBook(this);
    private final EnterpriseBook enterprise=new EnterpriseBook(this);
    private final Gazetteer atlas=new Gazetteer(this);
    private Campaign quotedSupply;
    private TradeGuide.Supply provision;
    private final CrownAtlas crown=new CrownAtlas(this);
    private int located=-1,locatedParty=-1;
    private final ArmyBook army=new ArmyBook(this);
    private final CourtBook court=new CourtBook(this);
    private CouncilBook petition;
    private void desk(){
        petition=null;actions.clear();scroll=0;
    }
    private void hearPetition(){
        petition=new CouncilBook(this);petition.petition(this::desk);actions.clear();
    }
    private VisageEditor editor;

    private record Box(int x, int y, int w, int h) {
        boolean has(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }

        boolean overlaps(int a,int b,int width,int height) {
            return x<a+width&&a<x+w&&y<b+height&&b<y+h;
        }
    }

    private record Button(Box box, Runnable action) {}
    private record Pin(Box box, int index) {}
    private record RoadMark(Box box,int sign,int site,double x,double y){}
    private final List<RoadMark> waymarks=new ArrayList<>(10);
    private record PlaceLabel(int index,int x,int y,int size,boolean hover,boolean errand,boolean sought){}
    private final List<Button> actions = new ArrayList<>();
    private final List<Pin> labels = new ArrayList<>();
    private final List<Pin> units = new ArrayList<>();
    private final List<Box> occupied = new ArrayList<>();
    private final List<PlaceLabel> names = new ArrayList<>();
    private Campaign c;
    private Campaign lastStep;
    private long stepStart;
    private double travelX, travelY, blend;
    private boolean followShip;
    private ChartRaster chart;
    private ReliefMap relief;
    private boolean raised;
    private int heading,requested=-1;
    private boolean reliefBroken;
    private ResourceLocation paper;
    private long chartSeed;
    private boolean closed;
    private int tab, scroll, scrollLimit, mx, my;
    private long typeSwitchedAt=-1000;
    private String[] tip;
    private Box map, panel;
    private double zoom = 1, centerX = Terrain.W * .5, centerY = Terrain.H * .5;
    private double dragX, dragY, startX, startY;
    private int dragButton = -1;
    private boolean dragged;
    private int left, top, chartW, chartH;

    public CampaignScreen(Campaign campaign) {
        super(Component.literal("方块与王冠　战役舆图"));
        c = campaign;
        Horizon.colors(campaign);
        travelX = c.x;
        travelY = c.y;
        followShip=c.naval.sailing();
    }

    void careerPath(){showPage(SERVICE);court.openCareer(c);}
    public void showPage(int page) {
        if(page==GEAR)fittingChoice=-1;
        fiveGoods=false;
        petition=null;
        army.clearEvent();
        editor=null;
        tab = battle() ? MAP : clamp(page, MAP, SCHOOL);
        int key=FieldMission.chapterKey(page);
        if(!battle()&&page==Net.RECRUIT_PAGE){
            tab=ARMY;army.enlist();
        }else if(!battle()&&page==FORGE){
            tab=FORGE;forge.open();
        }else if(!battle()&&page==FIELD_RECORD){
            tab=FIELD_RECORD;fieldRecord.open();
        }else if(!battle()&&page==TOURNEY){
            tab=TOURNEY;
        }else if(!battle()&&page==TALENTS){
            tab=TALENTS;talents.open();
        }else if(!battle()&&(page==720||page==cn.blockcrown.sim.FamilyPages.HOUSE||page==732||
                CouncilBook.child(page)||page==cn.blockcrown.sim.FamilyPages.ELDER)){
            familyPage(page);
        }else if(!battle()&&page>=710&&page<718){
            tab=PEOPLE;people.openFamily(page-710);
        }else if(!battle()&&page>=800&&page<816){
            tab=PEOPLE;people.openParley(page-800);
        }else if(!battle()&&page>Net.SOLDIER_PAGE){
            tab=ARMY;army.focus(page-Net.SOLDIER_PAGE);
        }else if(!battle()&&key>=0){
            tab=PEOPLE;people.resumeChapter(key);
        }else if(!battle()&&page>=350&&page<353){
            court.servicePage(page);
        }else if(!battle()&&page==11){
            tab=REALM;court.openCouncil();
        }else if(!battle()&&page>=20&&page<20+Dominion.LORDS.length){
            tab=PEOPLE;people.open(true,page-20);
        }else if(!battle()&&page>=12&&page<12+Roadfolk.ALL.length){
            tab=PEOPLE;people.open(false,page-12);
        }else if(tab==PEOPLE)peopleStart();
        else if(tab==ATLAS)atlas.open(c);
        dragButton = -1;
        scroll = 0;
        actions.clear();
    }

    void inspectLoot(int slot,int item){showPage(GEAR);fittingSlot=slot;fittingChoice=item;}
    void medical(){showPage(ARMY);army.medical();}
    void inspect(int id){showPage(Net.SOLDIER_PAGE+id);}
    void enlist(){showPage(ARMY);army.enlist();}
    void muster(int event,boolean train){showPage(ARMY);army.muster(event,train);}
    void service(int id){court.servicePage(id);}
    void parleyGate(){court.affairs(1,cn.blockcrown.sim.Relations.GATES);}
    void peaceTable(int side){court.affairs(1,cn.blockcrown.sim.Relations.DRAFT+side);}
    void enterFeast(){if(!battle()&&c.household.ceremony(c,c.here))send("feast");}
    void governors(int place,int man){showPage(REALM);court.governors(place,man);}
    void familyPage(int id){court.affairs(cn.blockcrown.sim.Council.personalSection(id),id);}
    void familyContacts(){
        int id=c.household.partner();
        showPage(cn.blockcrown.sim.FamilyPages.KIN+Math.max(0,id));
        if(id<0)people.returnDirectory();
    }
    void familyAffairs(int id){
        if(id>=0&&id<8)familyPage(cn.blockcrown.sim.FamilyPages.KIN+id);
        else court.affairs(cn.blockcrown.sim.Council.KINSHIP,-1);
    }

    public void update(Campaign campaign) {
        if(campaign!=c)brief.close();
        if(campaign.here!=c.here||campaign.encounter>=0)fiveGoods=false;
        if(campaign.encounter!=c.encounter||!campaign.relations.mayParley(campaign))people.leaveEncounter();
        if (campaign.encounter >= 0 && c.encounter < 0) {
            sound(SoundEvents.HORSE_ANGRY, .8f);
            editor=null;
            dragButton = -1;
            tab = MAP;
            actions.clear();
        } else if (campaign.here >= 0 && c.here != campaign.here) sound(SoundEvents.BELL_BLOCK,.95f);
        else if (campaign.count() > c.count()) sound(SoundEvents.ARMOR_EQUIP_CHAIN, .9f);
        else if (!campaign.residing()&&campaign.gold != c.gold && c.here >= 0) sound(SoundEvents.ITEM_PICKUP, 1.2f);
        if(campaign.residing()&&!c.residing()){showPage(MAP);actions.clear();}
        if (campaign.paused||campaign.residing()) lastStep = null;
        else if (campaign.time != c.time) {
            lastStep = c;
            stepStart = Util.getMillis();
        }
        if(campaign.naval.sailing()&&!c.naval.sailing()){
            followShip=true;located=locatedParty=-1;dragButton=-1;
            zoom=Math.max(zoom,3.75);
        }else if(!campaign.naval.sailing()&&c.naval.sailing()){
            if(followShip){centerX=campaign.x+.5;centerY=campaign.y+.5;}
            followShip=false;
        }
        if(petition!=null&&c.here!=campaign.here)desk();
        int returned=c.mission.active()&&!campaign.mission.active()?c.mission.returnPage():-1;
        c = campaign;
        Horizon.colors(campaign);
        if(!battle()){
            if(returned>=0)showPage(returned);
            else court.received(c);
        }
    }

    private void sound(SoundEvent sound,float pitch) {
        if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound,pitch,.45f));
    }

    @Override public boolean isPauseScreen() { return false; }

    private void notifyClose() {
        if (!closed) {
            closed = true;
            if (minecraft != null && minecraft.getConnection() != null) send("close");
        }
    }

    @Override public void onClose() {
        notifyClose();
        super.onClose();
    }

    @Override public void removed() {
        notifyClose();
        editor=null;
        relief=null;
        if (paper != null) {
            // The chart belongs to this world and is reused on the next return from the field.
            paper = null;
            chart = null;
        }
        super.removed();
    }

    private void ensureChart() {
        if (paper != null && chartSeed == c.seed) return;
        relief=null;
        chartSeed = c.seed;
        raised=false;reliefBroken=false;heading=0;requested=-1;
        relief=ReliefMap.forSeed(chartSeed);
        chart = ChartRaster.forSeed(chartSeed);
        paper = chart.bind();
        zoom = 2.48;
        centerX=c.x+.5;centerY=c.y+.5;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(v, max));
    }

    private static double limit(double v, double min, double max) {
        return Math.max(min, Math.min(v, max));
    }

    private void send(String op) { Net.send(op, 0, 0); }
    private void send(String op, int a) { Net.send(op, a, 0); }
    private String decimal(double v) { return String.format(Locale.ROOT, "%.1f", v); }
    private String padded(int v) { return v < 10 ? "0" + v : Integer.toString(v); }
    private Campaign.Site here() { return c.here >= 0 ? c.sites.get(c.here) : null; }
    private boolean battle() { return c.encounter >= 0; }

    private void layout() {
        int body = height - TOP - FOOT;
        int w = tab==QUEST&&petition!=null?Math.min(338,width-12):Math.min(254, Math.max(207, width / 3));
        if(tab==TRADE)w=Math.min(width-12,Math.max(234,w));
        int h = Math.min(312, body - 4);
        boolean dock = width >= 480 && tab>ARMY && tab<GEAR;
        panel = new Box(dock ? width - w - 4 : (width - w) / 2, TOP + (body - h) / 2, w, h);
        map = new Box(4, TOP + 2, width - (dock ? w + 12 : 8), body - 4);
        project();
    }

    private void project() {
        if (raised) {
            double dx = Terrain.W / (2 * zoom), dy = Terrain.H / (2 * zoom);
            centerX = limit(centerX, dx, Terrain.W - dx);
            centerY = limit(centerY, dy, Terrain.H - dy);
            return;
        }
        double scale = Math.min(map.w / (double)Terrain.W, map.h / (double)Terrain.H) * zoom;
        chartW = (int)Math.round(Terrain.W * scale);
        chartH = (int)Math.round(Terrain.H * scale);
        double halfX = .5 * Terrain.W * Math.min(1, map.w / (double)chartW);
        double halfY = .5 * Terrain.H * Math.min(1, map.h / (double)chartH);
        centerX = limit(centerX, halfX, Terrain.W - halfX);
        centerY = limit(centerY, halfY, Terrain.H - halfY);
        left = map.x + (int)Math.round(map.w * .5 - centerX * chartW / Terrain.W);
        top = map.y + (int)Math.round(map.h * .5 - centerY * chartH / Terrain.H);
    }

    private int px(double x, double y) {
        return raised ? relief.projectX(x, y) : left + (int)Math.round((x + .5) * chartW / Terrain.W);
    }
    private int py(double x, double y) {
        return raised ? relief.projectY(x, y) : top + (int)Math.round((y + .5) * chartH / Terrain.H);
    }
    private int tileAt(double x, double y) {
        if (raised) return relief.pick((int)x, (int)y);
        int u = (int)Math.floor((x - left) * Terrain.W / chartW);
        int v = (int)Math.floor((y - top) * Terrain.H / chartH);
        return Terrain.valid(u, v) ? v * Terrain.W + u : -1;
    }
    private void toggleView() {
        sound(SoundEvents.BOOK_PAGE_TURN,.82f);
        dragButton = -1;
        if(raised||requested>=0){
            raised=false;requested=-1;
        }else requested=heading;
        if (map != null) project();
    }
    private void turn(int step) {
        requested = Math.floorMod((requested<0?heading:requested)+step,4);
        dragButton = -1;
    }
    private boolean onMap(double x, double y) {
        return !battle() && map != null && map.has(x, y) && tab!=ARMY && tab<GEAR && (tab == MAP || width >= 480);
    }

    private void scale(double factor, double x, double y) {
        if (raised) {
            double nextZoom = limit(zoom * factor, 1, 24);
            double[] offset = relief.worldDelta(x - map.x - map.w * .5, y - map.y - map.h * .5);
            centerX += offset[0] * (1 - zoom / nextZoom);
            centerY += offset[1] * (1 - zoom / nextZoom);
            zoom = nextZoom;
            project();
            return;
        }
        double a = (x - left) * Terrain.W / chartW;
        double b = (y - top) * Terrain.H / chartH;
        zoom = limit(zoom * factor, 1, 24);
        project();
        centerX = a - (x - map.x - map.w * .5) * Terrain.W / chartW;
        centerY = b - (y - map.y - map.h * .5) * Terrain.H / chartH;
        project();
    }

    private void focus() {
        followShip=c.naval.sailing();
        located=locatedParty=-1;
        centerX = c.x + .5;
        centerY = c.y + .5;
        zoom = Math.max(zoom, 3.75);
        project();
    }

    void comrades(){court.servicePage(MusterRoll.SERVICE);}
    void locateParty(int id){
        if(id<0||id>=c.parties.size())return;
        var p=c.parties.get(id);
        if(p.count<=0)return;
        followShip=false;showPage(MAP);located=-1;locatedParty=id;
        centerX=p.x+.5;centerY=p.y+.5;zoom=Math.max(4.5,zoom);
        if(map!=null)project();
    }
    void locateCarrier(){
        var t=c.enterprise.freight();if(t==null)return;
        followShip=false;showPage(MAP);located=locatedParty=-1;
        centerX=t.x()+.5;centerY=t.y()+.5;zoom=Math.max(4.5,zoom);
        if(map!=null)project();
    }
    void go(int place){showPage(MAP);send("visit",place);}
    void locate(int place){
        followShip=false;showPage(MAP);located=place;locatedParty=-1;
        var s=c.sites.get(place);
        centerX=s.x+.5;centerY=s.y+.5;zoom=Math.max(4.5,zoom);
        if(map!=null)project();
    }
    void tip(String... words){tip=words;}
    boolean over(int a,int b,int w,int h){return mx>=a&&mx<a+w&&my>=b&&my<b+h;}
    void info(int a,int b,int w,int h,String... words){
        if(over(a,b,w,h))tip=words;
    }
    /** The badge, hover text and keyboard shortcut all select the same ledger entry. */
    private void peopleStart(){
        int person=c.tales.preferred(c);
        if(c.tales.active>=0||c.tales.waiting()>=0||c.tales.links[person].phase==cn.blockcrown.sim.Tales.VERDICT&&c.tales.present(c,person)){
            people.open(false,person);return;
        }
        int story=c.stories.urgent(c);
        if(story>=0){people.resumeChapter(story);return;}
        int wagon=c.wagon.preferred(c);
        if(wagon>=0)people.openWagon(wagon);else people.open(false,person);
    }
    private String peopleHint(){
        if(c.tales.active>=0||c.tales.waiting()>=0)return c.tales.tracker(c);
        String story=c.stories.tracker(c);
        if(!story.isEmpty())return story;
        String talk=c.wagon.tracker(c);
        return talk.isEmpty()?c.tales.tracker(c):talk;
    }
    private void select(int id) {
        if(id==GEAR)fittingChoice=-1;
        fiveGoods=false;
        petition=null;
        army.clearEvent();
        if (id!=tab || tab!=MAP) sound(SoundEvents.BOOK_PAGE_TURN,1.1f);
        tab = tab == id ? MAP : id;
        if(tab==PEOPLE)peopleStart();
        if(tab==ATLAS)atlas.open(c);
        if(tab==TALENTS)talents.open();
        if(tab==FORGE)forge.open();
        if(tab==FIELD_RECORD)fieldRecord.open();
        scroll = 0;
        dragButton = -1;
        actions.clear();
    }

    void toggleType(){
        long now=Util.getMillis();
        if(now-typeSwitchedAt<240)return;
        typeSwitchedAt=now;
        CampaignType.toggle();
        sound(SoundEvents.BOOK_PAGE_TURN,.95f);
        // The two typefaces have different advances. Rebuild labels, buttons and tooltips
        // together on the next paint, so the old nameplate cannot catch a click.
        labels.clear();actions.clear();tip=null;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if(key==GLFW.GLFW_KEY_ESCAPE&&battle()&&brief.active(c)){brief.close();actions.clear();return true;}
        if(key==GLFW.GLFW_KEY_ESCAPE&&battle()&&people.inParley()){people.leaveEncounter();actions.clear();return true;}
        if(editor!=null&&key==GLFW.GLFW_KEY_ESCAPE){
            closeEditor();
            return true;
        }
        if(key==GLFW.GLFW_KEY_ESCAPE&&tab==QUEST&&petition!=null){desk();return true;}
        if (ClientEvents.mapKey(key,scan,mods) || key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if(key==GLFW.GLFW_KEY_F7){
            toggleType();
            return true;
        }
        if(editor!=null){editor.key(key,mods);return true;}
        if (!battle()) {
            if(tab==SCHOOL&&key>=GLFW.GLFW_KEY_1&&key<=GLFW.GLFW_KEY_3){
                if(Practice.allowed(c))send("practice",key-GLFW.GLFW_KEY_1);
                return true;
            }
            switch (key) {
                case GLFW.GLFW_KEY_L -> select(SCHOOL);
                case GLFW.GLFW_KEY_B -> select(ARMY);
                case GLFW.GLFW_KEY_UP,GLFW.GLFW_KEY_DOWN -> {
                    if(tab==ARMY)army.step(key==GLFW.GLFW_KEY_UP?-1:1);
                    else return super.keyPressed(key,scan,mods);
                }
                case GLFW.GLFW_KEY_P -> select(PEOPLE);
                case GLFW.GLFW_KEY_G -> select(ATLAS);
                case GLFW.GLFW_KEY_R -> { if(tab==MAP&&c.resumeX>=0)Net.send("resume",c.resumeX,c.resumeY); }
                case GLFW.GLFW_KEY_LEFT,GLFW.GLFW_KEY_RIGHT -> {
                    int turn=key==GLFW.GLFW_KEY_LEFT?-1:1;
                    if(tab==ARMY)army.spin(turn);
                    else if(tab==PEOPLE)people.rotate(turn);
                    else if(tab==ATLAS)atlas.turn(turn);
                    else if(tab==TALENTS)talents.turn(turn);
                    else if(tab==FIELD_RECORD)fieldRecord.turn(turn);
                    else if(tab==FORGE)forge.turn(turn);
                    else if(tab==QUEST&&petition!=null)petition.turn(-turn);
                    else return super.keyPressed(key,scan,mods);
                }
                case GLFW.GLFW_KEY_I -> select(GEAR);
                case GLFW.GLFW_KEY_Y -> select(FORGE);
                case GLFW.GLFW_KEY_J -> select(SERVICE);
                case GLFW.GLFW_KEY_K -> select(REALM);
                case GLFW.GLFW_KEY_U -> {
                    if(tab!=REALM)select(REALM);
                    court.openCouncil();
                    actions.clear();
                }
                case GLFW.GLFW_KEY_SPACE -> send("pause");
                case GLFW.GLFW_KEY_1 -> send("speed", 1);
                case GLFW.GLFW_KEY_2 -> send("speed", 2);
                case GLFW.GLFW_KEY_4 -> send("speed", 4);
                case GLFW.GLFW_KEY_F -> { if (map != null) focus(); }
                case GLFW.GLFW_KEY_V -> toggleView();
                case GLFW.GLFW_KEY_Q -> { if (raised||requested>=0) turn(-1); }
                case GLFW.GLFW_KEY_E -> { if (raised||requested>=0) turn(1); }
                default -> { return super.keyPressed(key, scan, mods); }
            }
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if(button>1&&ClientEvents.mapMouse(button)){onClose();return true;}
        // A dimension change can deliver a click on the same tick as showPage,
        // before that book has rendered its panel or registered its buttons.
        if(panel==null||actions.isEmpty())return false;
        if (button == 0) {
            for (int i = actions.size() - 1; i >= 0; i--) {
                Button b = actions.get(i);
                if (b.box.has(x, y)) {
                    b.action.run();
                    return true;
                }
            }
        }
        if(editor!=null)return true;
        if (onMap(x, y) && button <= 2) {
            dragButton = button;
            dragX = x; dragY = y;
            startX = centerX; startY = centerY;
            dragged = false;
            return true;
        }
        if (!battle() && tab != MAP && !panel.has(x, y) && y >= TOP && y < height - FOOT) {
            select(MAP);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if(editor!=null){if(button==0)editor.drag(dx);return true;}
        if (dragButton != button) return false;
        if (Math.hypot(x - dragX, y - dragY) > 2) dragged = true;
        if (dragged) {
            followShip=false;
            if (raised) {
                double[] offset = relief.worldDelta(x - dragX, y - dragY);
                centerX = startX - offset[0];
                centerY = startY - offset[1];
            } else {
                centerX = startX - (x - dragX) * Terrain.W / chartW;
                centerY = startY - (y - dragY) * Terrain.H / chartH;
            }
            project();
        }
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if(editor!=null){if(button==0)editor.release();return true;}
        if (dragButton != button) return false;
        dragButton = -1;
        if(!dragged&&onMap(x,y)){
            if(button==0)contact(x,y);
            if(button==1)clickMap(x,y);
        }
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double amount) {
        if(panel==null||actions.isEmpty())return false;
        if(editor!=null){editor.scroll(x,y,amount);return true;}
        if(battle()&&people.inParley()&&panel.has(x,y)){people.scroll(amount>0?-1:1);return true;}
        if(tab==ARMY&&panel.has(x,y)){
            army.scroll(x,y,amount);
            return true;
        }
        if(tab==FIELD_RECORD&&panel.has(x,y)){fieldRecord.turn(amount>0?-1:1);return true;}
        if(tab==FORGE&&panel.has(x,y)){forge.turn(amount>0?-1:1);return true;}
        if(tab==TALENTS&&panel.has(x,y)){talents.turn(amount>0?-1:1);return true;}
        if((tab==PEOPLE||tab==ATLAS)&&panel.has(x,y)){
            int delta=amount>0?-1:1;
            if(tab==PEOPLE)people.scroll(delta);else atlas.turn(delta);
            return true;
        }
        if(tab==SERVICE&&panel.has(x,y)&&court.turnJournal(amount))return true;
        if(tab==REALM&&panel.has(x,y)&&court.turnCouncil(amount))return true;
        if(tab==QUEST&&petition!=null&&panel.has(x,y))return petition.turn(amount);
        if(tab==GEAR&&panel.has(x,y)&&x<panel.x+panel.w*.38){portraitYaw+=(float)amount*.86f;return true;}
        if (tab == LOG && panel.has(x, y)) {
            scroll = clamp(scroll - (int)Math.signum(amount) * 2, 0, scrollLimit);
            return true;
        }
        if (onMap(x, y)) {
            scale(Math.pow(1.25, amount), x, y);
            return true;
        }
        return false;
    }

    private int siteAt(double x, double y) {
        for (Pin label : labels) if (label.box.has(x, y)) return label.index;
        for (int i = 0; i < c.sites.size(); i++) {
            Campaign.Site s = c.sites.get(i);
            int size=fortSize(s.town),cx=px(s.x,s.y),cy=py(s.x,s.y)-size/3;
            if(x>=cx-size/2&&x<cx+size/2+1&&y>=cy-size/2&&y<cy+size/2+1)return i;
        }
        return -1;
    }

    private int partyAt(double x, double y) {
        for (Pin pin : units) if (pin.box.has(x, y)) return pin.index;
        return -1;
    }

    private boolean playerAt(double x, double y) {
        return Math.hypot(x-px(travelX,travelY)+playerOffset(),y-py(travelX,travelY)+(c.here>=0?3:0))<=9;
    }

    private void contact(double x,double y){
        if(c.naval.sailing()){select(TRADE);return;}
        if(playerAt(x,y)){send("enter");return;}
        if(visitMark(x,y,true))return;
        int party=partyAt(x,y);
        if(party>=0){send("inspect",party);return;}
        int site=siteAt(x,y);
        if(site>=0){
            var p=Realm.PLACES[site];
            if(site==c.here)send("enter");
            else Net.send("foot",p.bx(),p.bz());
            return;
        }
        if(tileAt(x,y)<0)return;
        double[] pos=raised?relief.point(x,y):new double[]{
            (x-left)*Terrain.W/chartW-.5,(y-top)*Terrain.H/chartH-.5};
        if(pos==null)return;
        int bx=Terrain.blockX(pos[0]),bz=Terrain.blockZ(pos[1]);
        int gridX=Terrain.cellX(bx),gridY=Terrain.cellY(bz);
        var map=Terrain.atlas(c.seed);
        if(map.kind(gridX,gridY)==Terrain.BRIDGE){
            int center=Terrain.blockX(map.crossingX(gridY));
            bx=clamp(bx,center-64,center+64);
            if(Math.abs(bz-Terrain.blockZ(gridY))>=4)bz=Terrain.blockZ(gridY);
        }
        Net.send("foot",bx,bz);
    }
    private void clickMap(double x, double y) {
        if (playerAt(x, y)) {
            select(ARMY);
            return;
        }
        if(visitMark(x,y,false))return;
        int target=partyAt(x,y);
        if(target>=0){send("chase",target);return;}
        int site = siteAt(x, y);
        if (site >= 0) {
            if (site == c.here) select(TRADE);
            else travel(site);
            return;
        }
        int tile = tileAt(x, y);
        if (tile < 0) return;
        int u = tile % Terrain.W, v = tile / Terrain.W;
        if (chart.cell(u, v) != Terrain.WATER) Net.send("move", u, v);
    }

    private void travel(int site) {
        select(MAP);
        send("visit", site);
    }

    int measure(String words){return CampaignType.width(font,words);}
    private String crop(String words,int width){return CampaignType.crop(font,words,width);}
    String fit(String s,int width){return CampaignType.fit(font,s,width);}
    void text(GuiGraphics g,String s,int x,int y,int color){CampaignType.draw(g,font,s,x,y,color);}

    void middle(GuiGraphics g, String s, int x, int y, int color) {
        text(g, s, x - measure(s) / 2, y, color);
    }

    private void frame(GuiGraphics g, Box r, int edge, int fill) {
        g.fill(r.x, r.y, r.x + r.w, r.y + r.h, edge);
        g.fill(r.x + 1, r.y + 1, r.x + r.w - 1, r.y + r.h - 1, fill);
    }

    boolean link(int x,int y,int w,int h,Runnable action){
        Box box=new Box(x,y,w,h);
        actions.add(new Button(box,action));
        return box.has(mx,my);
    }

    void button(GuiGraphics g, int x, int y, int w, int h, String s,
                        boolean active, String hint, Runnable action) {
        Box box = new Box(x, y, w, h);
        boolean hover = box.has(mx, my);
        int edge=hover?GOLD:active?BRASS:0xFF745839;
        g.fill(x+1,y,x+w-1,y+h,edge);
        g.fill(x,y+1,x+w,y+h-1,edge);
        g.fillGradient(x+1,y+1,x+w-1,y+h-1,hover?0xff89673d:active?0xff465447:0xff503c2e,hover?0xff573c25:active?0xff26332c:0xff31251e);
        g.fill(x+2,y+1,x+w-2,y+2,0x33fff3ae);
        if (active) g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, BRASS);
        if(s.equals("−")||s.equals("＋")){
            int a=x+w/2,b=y+h/2;
            g.fill(a-4,b,a+5,b+1,GOLD);
            if(s.equals("＋"))g.fill(a,b-4,a+1,b+5,GOLD);
        }else middle(g, fit(s, w - 3), x + w / 2, y + (h - 10) / 2, hover || active ? LIGHT : GOLD);
        if (hover && hint != null) tip = new String[]{hint};
        actions.add(new Button(box, action));
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        mx = mouseX; my = mouseY;
        ensureChart();
        if(requested>=0&&dragButton<0){
            try{
                if(relief.ready(requested)){
                    raised=true;heading=requested;requested=-1;reliefBroken=false;
                }
            }catch(java.util.concurrent.CompletionException ex){
                requested=-1;raised=false;reliefBroken=true;
                com.mojang.logging.LogUtils.getLogger().error("Relief generation failed",ex);
                ReliefMap.release();relief=ReliefMap.forSeed(chartSeed);
            }
        }
        // Only interpolate visible motion. The server owns the route, time and encounters.
        blend = lastStep == null ? 1 : limit((Util.getMillis() - stepStart) /
                (c.speed == 1 ? 250.0 : 150.0), 0, 1);
        travelX = lastStep == null ? c.x : lastStep.x + (c.x - lastStep.x) * blend;
        travelY = lastStep == null ? c.y : lastStep.y + (c.y - lastStep.y) * blend;
        // Use the ship's interpolated coordinates for the camera and the pin.
        // Projection still clamps the viewport at the edges of the chart.
        if(followShip&&dragButton<0){centerX=travelX+.5;centerY=travelY+.5;}
        layout();
        tip = null;
        actions.clear();
        labels.clear();
        units.clear();waymarks.clear();
        occupied.clear();
        names.clear();
        g.fill(0, 0, width, height, DEEP);
        if(editor!=null){
            // Keep the editor modal, including at the edges of the window. No map
            // hot spots, relief mesh or inventory preview need drawing behind it.
            flatMap(g);
            g.fill(0,0,width,height,0xDA170F0A);
            editor.draw(g);
            return;
        }
        drawMap(g);
        header(g);
        footer(g);
        if(tab==SCHOOL&&!battle())school(g);
        else if(tab==ARMY&&!battle()){
            int w=Math.min(width-12,552),h=Math.min(height-TOP-FOOT-6,302);
            panel=new Box((width-w)/2,TOP+(height-TOP-FOOT-h)/2,w,h);
            g.fill(0,TOP,width,height-FOOT,0x8d160e0a);
            army.draw(g,c,panel.x,panel.y,w,h);
        }else if(tab>=PEOPLE&&!battle()){
            int w=Math.min(width-12,536),h=Math.min(height-TOP-FOOT-6,298);
            panel=new Box((width-w)/2,TOP+(height-TOP-FOOT-h)/2,w,h);
            g.fill(0,TOP,width,height-FOOT,0x8d160e0a);
            if(tab==FIELD_RECORD)fieldRecord.draw(g,c,panel.x,panel.y,w,h);
            else if(tab==TOURNEY)tourney.draw(g,c,panel.x,panel.y,w,h);
            else if(tab==FORGE)forge.draw(g,c,panel.x,panel.y,w,h);
            else if(tab==TALENTS)talents.draw(g,c,panel.x,panel.y,w,h);
            else if(tab==PEOPLE)people.draw(g,c,panel.x,panel.y,w,h);
            else atlas.draw(g,c,panel.x,panel.y,w,h);
        }else if(tab>=SERVICE&&!battle()){
            boolean service=tab==REALM&&court.showingService();
            int w=Math.min(width-12,service?544:462),h=Math.min(height-TOP-FOOT-6,service?322:277);
            panel=new Box((width-w)/2,TOP+(height-TOP-FOOT-h)/2,w,h);
            g.fill(0,TOP,width,height-FOOT,0x77160e0a);
            court.draw(g,c,panel.x,panel.y,w,h,tab==SERVICE);
        }else if(tab==GEAR&&!battle())wardrobe(g);
        else if (tab != MAP && !battle()) ledger(g);
        if (battle()) encounter(g);
        else if(tab==MAP||tab==TRADE)harbour.speech(g,c,tab==TRADE?panel.x:width);
        if (tip != null && dragButton == -1) tooltip(g);
    }

    private void flatMap(GuiGraphics g){
        g.fill(left-2,top-2,left+chartW+2,top+chartH+2,0xff6d5030);
        g.blit(paper,left,top,chartW,chartH,0f,0f,ChartRaster.WIDTH,ChartRaster.HEIGHT,
                ChartRaster.WIDTH,ChartRaster.HEIGHT);
    }
    private int primaryGood(Campaign.Site s,boolean produced){
        int n=0;
        for(int i=1;i<s.production.length;i++)
            if(produced?s.production[i]>s.production[n]:s.production[i]<s.production[n])n=i;
        return n;
    }

    // When the atlas has a wide paper border, replace the legend while a
    // settlement is under the pointer. Keep roads, targets and units in view.
    private void townIndex(GuiGraphics g,int id,int cx,int cy,int margin){
        Campaign.Site s=c.sites.get(id);
        int w=Math.min(margin-16,148),x=cx-w/2,y=cy-133;
        int dye=Heraldries.color(s.faction);
        g.fill(x+1,y+2,x+w+2,y+268,0x55291a0f);
        frame(g,new Box(x,y,w,266),COPPER,0xffeddcb2);
        g.fill(x+1,y+1,x+w-1,y+19,dye);
        middle(g,fit(s.name,w-8),cx,y+5,LIGHT);
        Heraldries.fort(g,cx,y+39,s.town,s.faction,35);
        crown.index(g,id,cx,y+39,w);
        middle(g,fit(c.country(s.faction),w-8),cx,y+58,dye);
        middle(g,fit(Realm.landmark(id),w-8),cx,y+71,MUTED);
        g.fill(x+6,y+84,x+w-6,y+85,0x6686603a);
        String[] detail={"领主 "+Dominion.owner(s),"驻军 "+s.guards()+" 人，可募 "+s.recruits+" 人","市场 "+s.cash+" 银"};
        for(int i=0;i<detail.length;i++)middle(g,fit(detail[i],w-7),cx,y+90+i*13,INK);
        g.fill(x+5,y+131,x+w-5,y+145,0x29532c0e);
        middle(g,"当地收购价",cx,y+133,MUTED);
        int made=primaryGood(s,true),lack=primaryGood(s,false);
        for(int i=0;i<Campaign.GOODS.length;i++){
            int row=y+148+i*13;
            text(g,Campaign.GOODS[i],x+7,row,INK);
            if(i==made||i==lack)middle(g,i==made?"主产":"消耗",cx,row,i==made?GREEN:RED);
            String price=Integer.toString(s.sell(i));
            text(g,price,x+w-7-measure(price),row,INK);
        }
        g.fill(x+6,y+229,x+w-6,y+230,0x6686603a);
        middle(g,id==c.here?"左键随军进城":"左键实地察看",cx,y+236,INK);
        middle(g,id==c.here?"右键打开市场":"右键行军",cx,y+249,INK);
    }
    private void margins(GuiGraphics g,int margin,int index){
        int mid=map.x+margin/2,right=map.x+map.w-margin/2;
        if(margin<65||raised)return;
        int y=map.y+map.h/2;
        if(!crown.margin(g,mid,y,margin))Heraldries.stamp(g,3,5,mid,y-42,Math.min(72,margin-8));
        middle(g,"北",mid,y-89,INK);
        String[] hints={"左键察看","右键行军","拖动平移","滚轮缩放","F 定位我军"};
        for(int i=0;i<hints.length;i++)middle(g,hints[i],mid,y+9+i*13,MUTED);
        if(index>=0){townIndex(g,index,right,y,margin);return;}
        int gap=Math.min(52,map.h/5);
        for(int i=0;i<4;i++){
            int ly=y+gap*(i-2)+gap/3;
            Heraldries.party(g,right,ly,i,i%2,Math.min(gap-13,25));
            middle(g,new String[]{"商队","游匪","巡骑","军团"}[i],right,ly+gap/3,INK);
        }
    }
    private void scrollName(GuiGraphics g,String name,Box box,int dye,boolean active,boolean big){
        int x=box.x,y=box.y,w=box.w,h=box.h;
        if(big||active){
            for(int i=0;i<4;i++){
                int span=i==0?1:3;
                g.fill(x-3+i,y+span,x-2+i,y+h-span+1,dye);
                g.fill(x+w+2-i,y+span,x+w+3-i,y+h-span+1,dye);
            }
            g.fill(x,y,x+w,y+h+1,0x7f1b140d);
            g.fill(x,y,x+w,y+h-1,active?0xff613c20:dye);
            g.fill(x+1,y,x+w-1,y+1,active?GOLD:0xb6d0b783);
            g.fill(x+1,y+h-2,x+w-1,y+h-1,0xff4b2d1a);
            middle(g,name,x+w/2,y+1,active?GOLD:LIGHT);
        }else{
            int cx=x+w/2;
            middle(g,name,cx+1,y+1,0xFFf1e2b9);
            middle(g,name,cx-1,y+1,0xFFE6D6AC);
            middle(g,name,cx,y,0xFFE6D6AC);
            middle(g,name,cx,y+2,0xFFE6D6AC);
            middle(g,name,cx,y+1,0xFF322014);
        }
    }
    // Reserve all fort silhouettes first. A nameplate always owns exactly its painted
    // rectangle, even when the long name moves above the town in a crowded valley.
    private boolean free(int x,int y,int w,int h){
        for(Box b:occupied)if(b.overlaps(x,y,w,h))return false;
        return true;
    }
    private Box nameplate(PlaceLabel mark,int width){
        int inset=!raised&&left-map.x>=65?left-map.x-7:0;
        int pad=mark.sought?7:3,min=map.x+pad+inset,max=map.x+map.w-pad-inset-width;
        if(max<min)return null;
        int radius=mark.size/2,cx=mark.x,cy=mark.y,x=clamp(cx-width/2,min,max);
        int below=cy+radius+1+(mark.index==c.here?4:0),above=cy-radius-15,nudge=width/3;
        for(int i=0;i<8;i++){
            int a=switch(i){
                case 2->cx+radius+pad+2;case 3->cx-radius-pad-2-width;
                case 4,6->Math.min(max,x+nudge);case 5,7->Math.max(min,x-nudge);
                default->x;
            };
            int b=switch(i){case 0,4,5->below;case 1,6,7->above;default->cy-7;};
            if(a<min||a>max||b<map.y||b+14>map.y+map.h)continue;
            if(free(a-pad,b,width+pad*2,14)){
                occupied.add(new Box(a-pad,b,width+pad*2,14));
                return new Box(a,b,width,14);
            }
        }
        return null;
    }
    private void placeNames(GuiGraphics g){
        for(int pass=0;pass<3;pass++)for(PlaceLabel mark:names){
            var site=c.sites.get(mark.index);
            int priority=mark.index==c.here||mark.sought?0:site.town?1:2;
            if(pass!=priority)continue;
            Box area=nameplate(mark,measure(site.name)+10);
            if(area==null)continue;
            labels.add(new Pin(area,mark.index));
            boolean active=mark.hover||area.has(mx,my)||priority==0;
            scrollName(g,site.name,area,Heraldries.color(site.faction),active,site.town);
            if(mark.errand)Heraldries.shine(g,area.x-4,area.y+6,4,RED);
            if(mark.sought)Heraldries.shine(g,area.x+area.w+3,area.y+6,3,GOLD);
        }
    }
    private int playerOffset(){return c.here<0?0:zoom>=2.2?18:13;}
    // Keep geometric markers distinct on compact overviews without ever scaling
    // the pixel font. At local zoom the village art and party counts return.
    private int projectedHeight(){return raised?(int)Math.round(map.h*zoom):chartH;}
    private int markerRadius(){
        int extent=projectedHeight();
        return extent<235?4:extent<450?5:extent<685||zoom<2.1?6:9;
    }
    private int fortSize(boolean town){
        int extent=projectedHeight();
        if(extent<200)return town?11:7;
        if(extent<265)return town?15:9;
        if(extent<385)return town?17:11;
        if(extent<595||zoom<=2)return town?21:13;
        return town?27:19;
    }
    private void markers(GuiGraphics g) {
        crown.update(c);
        if (!c.path.isEmpty()) {
            int fromX = px(travelX, travelY), fromY = py(travelX, travelY);
            double offset = 0;
            for (int tile : c.path) {
                int u = tile % Terrain.W, v = tile / Terrain.W;
                int x = px(u, v), y = py(u, v);
                double length = Math.hypot(x - fromX, y - fromY);
                for (; offset < length; offset += 4) {
                    int dx = (int)Math.round(fromX + offset * (x - fromX) / length);
                    int dy = (int)Math.round(fromY + offset * (y - fromY) / length);
                    if (!map.has(dx, dy)) continue;
                    Heraldries.shine(g, dx, dy, 1, INK);
                    g.fill(dx, dy, dx + 1, dy + 1, GOLD);
                }
                offset -= length;
                fromX = x; fromY = y;
            }
            Heraldries.shine(g, px(c.targetX, c.targetY), py(c.targetX, c.targetY), 5, RED);
            Heraldries.shine(g, px(c.targetX, c.targetY), py(c.targetX, c.targetY), 3, GOLD);
        }
        int playerX=px(travelX,travelY)-playerOffset(),playerY=py(travelX,travelY)-(c.here<0?0:3);
        occupied.add(new Box(playerX-10,playerY-12,21,22));
        for(int pass=0;pass<2;pass++)for(int i=0;i<c.sites.size();i++){
            var s=c.sites.get(i);
            if(s.town!=(pass==0))continue;
            int x=px(s.x,s.y),y=py(s.x,s.y);
            if(x<map.x-14||x>map.x+map.w+14||y<map.y-14||y>map.y+map.h+17)continue;
            int size=fortSize(s.town),cy=y-size/3;
            Box icon=new Box(x-size/2,cy-size/2,size,size);
            boolean hover=icon.has(mx,my);
            boolean errand=c.tales.active>=0&&c.tales.destination(c.tales.active)==i;
            boolean sought=i==located||errand||i==c.questTo;
            if(sought){
                int r=size/2+3;
                for(int dir:new int[]{-1,1}){
                    for(int sign:new int[]{-1,1}){
                        int fx=x+sign*r,fy=cy+dir*r;
                        g.fill(fx-1,fy,fx+2,fy-dir*5,0xff663520);
                        g.fill(fx,fy,fx-sign*5,fy+dir,0xffffe285);
                    }
                }
            }
            Heraldries.fort(g,x,cy,s.town,s.faction,size);
            if(s.town&&c.tourney.open(c,i)){
                int fx=x+size/3,fy=cy-size/2-3;
                g.fill(fx-1,fy-1,fx+2,fy+9,0xff452c1b);
                g.fill(fx,fy,fx+1,fy+8,0xffefd897);
                for(int j=0;j<6;j++)g.fill(fx+j+1,fy+j/3,fx+j+2,fy+5-j/3,j<2?0xffb03621:0xfff6bd4a);
            }
            if(c.domain.siege==i||c.domain.besieger(c,i)>=0)
                Heraldries.stamp(g,5,6,x-size/2,cy-4,15);
            if(s.lord==Dominion.HOLDER)Heraldries.stamp(g,4,5,x,cy-size/2,14);
            if(s.town&&zoom>=2&&size>=21)Heraldries.shield(g,x+size/3,y,s.faction,12);
            crown.mark(g,i,x,cy,size);
            occupied.add(icon);
            if(!s.town&&!sought&&zoom<1.55&&i!=c.here&&!hover&&projectedHeight()<480)continue;
            names.add(new PlaceLabel(i,x,cy,size,hover,errand,sought));
        }
        placeNames(g);
        harbour.fleets(g,c,this::px,this::py);
        enterprise.fleets(g,c,this::px,this::py);
        for (int i = 0; i < c.parties.size(); i++) {
            Campaign.Party p = c.parties.get(i);
            if (p.count <= 0 || c.mission.type==FieldMission.NAVAL && c.mission.slot==i) continue;
            Campaign.Party old = lastStep == null||lastStep.parties.size()<=i ? p : lastStep.parties.get(i);
            double t = old.count <= 0 || Math.abs(old.x - p.x) + Math.abs(old.y - p.y) > 4 ? 1 : blend;
            double u0 = old.x + (p.x - old.x) * t, v0 = old.y + (p.y - old.y) * t;
            int x = px(u0, v0), y = py(u0, v0);
            if (!map.has(x, y)) continue;
            String count=zoom>3.2?Integer.toString(p.count):"";
            int tag=count.isEmpty()?0:measure(count)+3;
            Box marker=placeMarker(x,y,tag);
            int dx = marker.x+markerRadius(),dy=marker.y+markerRadius();
            if (dx != x || dy != y) {
                for (int j = 1; j < 5; j++) {
                    int u = x + (dx - x) * j / 5, v = y + (dy - y) * j / 5;
                    g.fill(u, v, u + 1, v + 1, 0x9F573626);
                }
            }
            occupied.add(marker);
            units.add(new Pin(marker, i));
            if(i==locatedParty&&i==c.career.duty){
                int tipY=dy-markerRadius()-4;
                Heraldries.shine(g,dx,tipY,4,INK);
                Heraldries.shine(g,dx,tipY,3,GOLD);
            }
            Heraldries.party(g,dx,dy,p.kind,p.faction,2*markerRadius()+1+(p.kind==3?3:0));
            if(p.denUntil!=0&&Raid.hours(c,p)>0)campfire(g,dx+markerRadius()-2,dy-markerRadius()+3);
            if(tag>0){
                g.fill(dx+4,dy+1,dx+4+tag,dy+12,0xe63b2e20);
                text(g,count,dx+6,dy+1,LIGHT);
            }
        }
        waymarks(g);
        if(c.naval.sailing())harbour.chart(g,c,playerX,playerY,this::px,this::py);
        else Heraldries.player(g, playerX, playerY);
    }
    private static void campfire(GuiGraphics g,int x,int y){
        g.fill(x-4,y+2,x+5,y+4,0xff39261c);
        g.fill(x-3,y-3,x+4,y+2,0xff4d211c);
        g.fill(x-1,y-5,x+2,y-2,0xff4d211c);
        g.fill(x-2,y-2,x+3,y+2,0xffdf531b);
        g.fill(x,y-4,x+1,y-1,0xffffb034);
        g.fill(x-1,y,x+2,y+2,0xffffe587);
    }
    private void waymarks(GuiGraphics g){
        if(tab!=MAP||battle())return;
        var routes=c.routes;
        if(routes.shipVisible()){
            double x=routes.shipX(),y=routes.shipY();
            if(lastStep!=null&&lastStep.routes.shipVisible()){
                double t=limit((Util.getMillis()-stepStart)/(c.speed==1?250.0:150.0),0,1);
                x=lastStep.routes.shipX()+(x-lastStep.routes.shipX())*t;
                y=lastStep.routes.shipY()+(y-lastStep.routes.shipY())*t;
            }
            placeMark(g,2,-1,x,y);
        }
        for(int i=0;i<routes.patrols();i++){
            int x=routes.seenX(i),y=routes.seenY(i);
            if(Terrain.valid(x,y))placeMark(g,3,-1,x,y);
        }
        var story=c.stories.tasks;
        if(routes.mill(c))localMark(g,4,2);
        if(routes.launched(c))localMark(g,2,4);
        if(story.keys())localMark(g,5,ChapterTasks.heldPass(c)?24:27);
        if(story.taught())localMark(g,6,32);
        if(story.talks())localMark(g,7,21);
        if(story.doubled(c))localMark(g,9,24);
    }
    private void localMark(GuiGraphics g,int sign,int site){
        if(projectedHeight()<255&&c.here!=site&&located!=site&&sign!=7)return;
        Campaign.Site p=c.sites.get(site);
        placeMark(g,sign,site,p.x,p.y);
    }
    private void placeMark(GuiGraphics g,int sign,int site,double gridX,double gridY){
        int x=px(gridX,gridY),y=py(gridX,gridY);
        if(!map.has(x,y))return;
        Box b=placeMarker(x,y,0);
        if(!free(b.x,b.y,b.w,b.h))return;
        int r=markerRadius(),u=b.x+r,v=b.y+r;
        occupied.add(b);waymarks.add(new RoadMark(b,sign,site,gridX,gridY));
        if(x!=u||y!=v){
            for(int j=1;j<5;j++){
                int a=x+(u-x)*j/5,d=y+(v-y)*j/5;
                g.fill(a,d,a+1,d+1,0xae563217);
            }
        }
        if(b.has(mx,my)){
            Heraldries.shine(g,u,v,r+2,INK);
            Heraldries.shine(g,u,v,r+1,GOLD);
        }
        Heraldries.stamp(g,sign,7,u,v,2*r+2);
    }
    private RoadMark markAt(double x,double y){
        for(var mark:waymarks)if(mark.box.has(x,y))return mark;
        return null;
    }
    private String[] markInfo(RoadMark mark){
        if(mark.site<0){
            if(mark.sign==3)return new String[]{"巡兵上次现身处","只记最后看见的地点，巡兵仍会移动","左键实地察看，右键前往旧址"};
            return new String[]{"护航商船上有 20 名水手",c.routes.progress(c,TradeRoutes.SHIP),
                c.routes.next(c,TradeRoutes.SHIP)>=0?"左键察看，右键沿岸护送":"左键察看，右键查看战况"};
        }
        String name=c.sites.get(mark.site).name;
        var detail=switch(mark.sign){
            case 2->"商船在船台下水";
            case 4->"村南的风磨";
            case 5->mark.site==24?"九户人家守着第九仓":"九户人家熬粥处";
            case 6->"村北学堂的潮表";
            case 7->"两国使者会谈，共三轮，现为第 "+(c.stories.tasks.topic()+1)+" 轮";
            default->"北仓的岗哨加倍";
        };
        return new String[]{name,detail,mark.site==c.here?"左键步行进城，右键打开市场":"左键实地察看，右键行军"};
    }
    private boolean visitMark(double x,double y,boolean foot){
        RoadMark mark=markAt(x,y);
        if(mark==null)return false;
        if(foot){
            if(mark.site>=0&&mark.site==c.here)send("enter");
            else if(mark.site>=0){
                var p=Realm.PLACES[mark.site];Net.send("foot",p.bx(),p.bz());
            }else Net.send("foot",Terrain.blockX(mark.x),Terrain.blockZ(mark.y));
        }else if(mark.site>=0){
            if(c.here==mark.site)select(TRADE);else travel(mark.site);
        }else if(mark.sign==3)Net.send("move",(int)mark.x,(int)mark.y);
        else{
            int coast=c.routes.next(c,TradeRoutes.SHIP);
            if(coast>=0)travel(coast);else showPage(410);
        }
        return true;
    }


    // Try the party's real position, then up to four rings around a crowded
    // settlement. No allocations for failed candidates. A leader line points
    // back to the true campaign coordinate, and the entire count is clickable.
    private static final double[] BEARING={1,.8660254,.5,0,-.5,-.8660254,-1,-.8660254,-.5,0,.5,.8660254};
    private Box placeMarker(int x,int y,int tag){
        int d=markerRadius(),w=d+Math.max(d+1,4+tag),h=d+(tag>0?12:d+1);
        int marginX=raised?0:Math.max(0,left-map.x-3),marginY=raised?0:Math.max(0,top-map.y-3);
        for(int ring=0;ring<=4;ring++){
            int r=switch(ring){case 0->0;case 1->2*d+2;case 2->3*d+4;case 3->4*d+7;default->5*d+10;};
            for(int i=0;i<(ring==0?1:12);i++){
                int a=x-d+(int)Math.round(r*BEARING[i]);
                int b=y-d+(int)Math.round(r*BEARING[(i+3)%12]);
                if(a<map.x+marginX||b<map.y+marginY||a+w>map.x+map.w-marginX||b+h>map.y+map.h-marginY)continue;
                if(free(a,b,w,h))return new Box(a,b,w,h);
            }
        }
        return new Box(x-d,y-d,w,h);
    }

    @SuppressWarnings("deprecation") // Batch the many small colored quads in Forge 1.20.1.
    private void drawMap(GuiGraphics g) {
        frame(g, new Box(map.x - 1, map.y - 1, map.w + 2, map.h + 2), BRASS, raised ? INK : 0xFFC5A36F);
        g.enableScissor(map.x, map.y, map.x + map.w, map.y + map.h);
        int margin = left - map.x;
        if(raised||left>map.x||top>map.y)Heraldries.vellum(g,map.x,map.y,map.w,map.h);
        if (raised) {
            double scale = relief.fitScale(map.w, map.h, heading) * zoom;
            relief.draw(g, map.x, map.y, map.w, map.h, centerX - .5, centerY - .5, scale, heading);
            margin=0;
        } else flatMap(g);
        markers(g);
        if(requested>=0||reliefBroken){
            frame(g,new Box(map.x+map.w/2-46,map.y+4,92,15),COPPER,INK);
            middle(g,reliefBroken?"沙盘未就绪，按 V 重试":"正在绘制沙盘…",map.x+map.w/2,map.y+7,GOLD);
        }
        g.disableScissor();
        boolean pointing=onMap(mx,my)&&dragButton<0;
        RoadMark track=pointing?markAt(mx,my):null;
        int party=pointing?partyAt(mx,my):-1;
        int site=pointing&&track==null&&party<0&&!playerAt(mx,my)?siteAt(mx,my):-1;
        boolean sideIndex=tab==MAP&&!raised&&site>=0&&margin>=108&&map.h>=278;
        if(tab==MAP&&!battle())margins(g,margin,sideIndex?site:-1);
        if(tab==MAP&&!battle()&&(c.tales.active>=0||c.tales.waiting()>=0)){
            int id=c.tales.active>=0?c.tales.active:c.tales.waiting();
            String badge=Roadfolk.ALL[id].name()+"（"+c.tales.status(c,id)+"）";
            int span=Math.min(map.w-95,measure(badge)+17);
            button(g,map.x+(map.w-span)/2,map.y+map.h-18,span,16,badge,true,c.tales.tracker(c),()->showPage(12+id));
        }else if(tab==MAP&&!battle()&&c.tales.seats()>0&&!raised){
            String lead=c.stories.tracker(c);
            if(lead.isEmpty())lead=c.wagon.tracker(c);
            if(!lead.isEmpty()){
                int span=Math.min(map.w-95,measure(lead)+17);
                button(g,map.x+(map.w-span)/2,map.y+map.h-18,span,16,lead,true,lead,()->select(PEOPLE));
            }
        }
        if (raised && tab!=ARMY && tab<GEAR&&(width >= 480 || tab == MAP)) {
            button(g, map.x + 3, map.y + 3, 37, 15, "Q 左转", false, "逆时针旋转", () -> turn(-1));
            button(g, map.x + map.w - 40, map.y + 3, 37, 15, "E 右转", false, "顺时针旋转", () -> turn(1));
            String north = "北东南西".substring(heading, heading + 1);
            frame(g, new Box(map.x + 3, map.y + map.h - 17, 38, 14), COPPER, INK);
            middle(g, "朝" + north, map.x + 22, map.y + map.h - 14, GOLD);
            if (my < map.y + 19 && (mx < map.x + 41 || mx > map.x + map.w - 41)) return;
        }
        if(!pointing||sideIndex)return;
        if(track!=null&&!playerAt(mx,my)){tip=markInfo(track);return;}
        if (playerAt(mx, my)) {
            tip=c.naval.sailing()?new String[]{c.naval.status(c),"左键查看海务，右键整编","按空格暂停航行"}:
                new String[]{"我军可战 "+c.count()+" 人","养伤 "+c.company.injured(c)+" 人",
                    "左键随军行走，右键整编"};
        } else if (site >= 0) {
            Campaign.Site s = c.sites.get(site);
            int made=primaryGood(s,true),lack=primaryGood(s,false);
            var info=new ArrayList<String>();
            info.add(s.name+"（"+c.country(s.faction)+"）");
            info.add(Realm.landmark(site));
            info.add("领主 "+Dominion.owner(s));
            info.add("驻军 "+s.guards()+" 人，可招新兵 "+s.recruits+" 人");
            info.add("市场余款 "+s.cash+" 银");
            info.add("主产"+Campaign.GOODS[made]+"，日常消耗"+Campaign.GOODS[lack]);
            if(s.town)info.add(c.tourney.hint(c,site)+" [L]");
            info.add(crown.note(site));
            info.add("卖给本地商人，每件可收");
            for(int i=0;i<Campaign.GOODS.length;i+=3){
                var prices=new java.util.StringJoiner("   ");
                for(int j=i;j<Math.min(i+3,Campaign.GOODS.length);j++)prices.add(Campaign.GOODS[j]+" "+s.sell(j)+" 银");
                info.add(prices.toString());
            }
            info.add(site==c.here?"左键随军进城，右键打开市场":"左键实地察看，右键行军");
            tip=info.toArray(String[]::new);
            if(raised||margin<65)crown.inspect(site,tip);
        } else if (party >= 0) {
            Campaign.Party p = c.parties.get(party);
            tip = new String[]{p.name + "（" + p.count + " 人）",p.hero>=0?c.country(p.faction)+"的"+Dominion.TITLES[p.hero]:p.kind==0?"行商":p.kind==2?"巡逻队":"敌对部队",p.denUntil!=0&&Raid.hours(c,p)>0?Raid.status(c,p):Strategy.plan(c,p),Strategy.reason(c,p),c.domain.enemy(c,p) ? "左键察看，右键追击" : "左键察看，右键跟踪"};
        } else if(hasShiftDown()) {
            int tile = tileAt(mx, my);
            if (tile >= 0) {
                int x = tile % Terrain.W, y = tile / Terrain.W;
                int type = chart.cell(x, y);
                tip = new String[]{Terrain.name(type) + "  " + x + ", " + y,
                        type == Terrain.WATER ? "需经石桥渡河" : "右键行军，地形移速为平地的 " + Math.round(c.groundRate(type,true) * 100) + "%"};
            }
        }
    }

    List<String> lines(String content, int max) {
        ArrayList<String> rows = new ArrayList<>();
        if(content.indexOf('\n')>=0){
            for(String paragraph:content.split("\\n",-1)){
                if(paragraph.isEmpty())rows.add("");
                else rows.addAll(lines(paragraph,max));
            }
            return rows;
        }
        while (!content.isEmpty()) {
            String line = crop(content, max);
            if (line.isEmpty()) break;
            int end=ReportLines.cut(content,line.length());
            if(end==0)break;
            if(end!=line.length())line=line.substring(0,end);
            rows.add(line);
            content = content.substring(line.length());
        }
        return rows;
    }

    /** Keep the line count and glyph sequence. A short final orphan can usually
     * travel with the preceding clause, even in the narrow company ledger. */
    List<String> spokenLines(String content,int width){
        if(content.indexOf('\n')>=0){
            List<String> paragraphs=new ArrayList<>();
            for(String paragraph:content.split("\\n",-1)){
                if(paragraph.isEmpty())paragraphs.add("");
                else paragraphs.addAll(spokenLines(paragraph,width));
            }
            return paragraphs;
        }
        List<String> rows=lines(content,width);
        int last=rows.size()-1;
        if(last<1||measure(rows.get(last))*4>=width)return rows;
        String previous=rows.get(last-1),pair=previous+rows.get(last);
        int best=previous.length(),cost=Integer.MAX_VALUE;
        for(int i=best;i>0;){
            i=pair.offsetByCodePoints(i,-1);
            if(i==0||i*3<pair.length())break;
            int left=pair.codePointBefore(i),right=pair.codePointAt(i);
            if(right=='…'||!ReportLines.safe(pair,i))continue;
            int b=measure(pair.substring(i));
            if(b>width)break;
            if(4*b<width)continue;
            int a=measure(pair.substring(0,i));
            int score=(width-a)+("。？！；".indexOf(left)>=0?0:"，、".indexOf(left)>=0?width/8:width/2);
            if(score<cost){best=i;cost=score;}
        }
        rows.set(last-1,pair.substring(0,best));
        rows.set(last,pair.substring(best));
        return rows;
    }

    private void tooltip(GuiGraphics g) {
        List<String> rows = new ArrayList<>();
        int w = 0;
        for (String s : tip) rows.addAll(lines(s, Math.min(235, width - 25)));
        int inset=crown.inset(tip);
        int room=TooltipPlacement.room(height,FOOT);
        boolean bar=my>=height-FOOT;
        if(bar&&width-25>235&&8+rows.size()*12+inset>room){
            rows.clear();
            for(String s:tip)rows.addAll(lines(s,width-25));
        }
        for (String row : rows) w = Math.max(w, measure(row));
        w += 12;
        int pitch=bar&&!rows.isEmpty()?clamp((room-8-inset)/rows.size(),10,12):12;
        int h=8+rows.size()*pitch+inset;
        var at=TooltipPlacement.at(width,height,FOOT,mx,my,w,h,
            battle()&&c.mission.chapter==null&&!brief.active(c)&&!people.inParley());
        int x=at.x(),y=at.y();
        boolean scaled=at.scale()<1;
        if(scaled){
            g.pose().pushPose();
            g.pose().translate(x,y,0);
            g.pose().scale(at.scale(),at.scale(),1);
            x=y=0;
        }
        try{
            frame(g, new Box(x, y, w, h), BRASS, 0xF5261D19);
            for (int i = 0; i < rows.size(); i++) text(g, rows.get(i), x + 6, y + 5 + pitch * i, i == 0 ? GOLD : LIGHT);
            if(inset>0)crown.inset(g,x+w/2,y+h-inset);
        }finally{
            if(scaled)g.pose().popPose();
        }
    }

    private void openEditor(){
        dragButton=-1;
        actions.clear();
        tip=null;
        editor=new VisageEditor(this,c.gear.visage);
        sound(SoundEvents.BOOK_PAGE_TURN,1.1f);
    }
    void closeEditor(){
        editor=null;
        actions.clear();
        tip=null;
        sound(SoundEvents.BOOK_PAGE_TURN,.95f);
    }
    private final net.minecraft.world.item.ItemStack[] loans=new net.minecraft.world.item.ItemStack[3];
    private void school(GuiGraphics g){
        int w=Math.min(472,width-12),h=Math.min(234,height-TOP-FOOT-6);
        int x=(width-w)/2,y=TOP+(height-TOP-FOOT-h)/2;
        boolean allowed=Practice.allowed(c),compact=w<378;
        panel=new Box(x,y,w,h);
        g.fill(0,TOP,width,height-FOOT,0x8d160e0a);
        frame(g,panel,COPPER,PAPER);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        Heraldries.wood(g,x+1,y+1,w-2,20);
        Heraldries.shine(g,x+12,y+11,4,BRASS);
        text(g,"演武场",x+23,y+6,GOLD);
        text(g,fit("借用兵器，不计战损",w-165),x+75,y+6,LIGHT);
        button(g,x+w-82,y+4,57,14,"大会",c.tourney.open(c,c.here),"查看各城比武日程、参赛和观战",()->select(TOURNEY));
        button(g,x+w-22,y+4,17,14,"×",false,"按 L 收起演武簿",()->select(MAP));
        String notice=allowed?"教头：“别光盯着刀。看我肩膀，肩膀先动。”":"军中有令，围城期间不得离阵。";
        text(g,fit(notice,w-22),x+11,y+25,allowed?INK:RED);
        int from=y+39,span=h-60;
        for(Practice kind:Practice.values()){
            int i=kind.ordinal(),a=from+i*span/3,b=from+(i+1)*span/3,mid=(a+b)/2;
            int pad=compact?35:48,ty=h>=197?mid-17:mid-12;
            boolean tall=h>=197;
            g.fill(x+9,a,x+w-9,a+1,0x778d633b);
            if(over(x+6,a,w-12,b-a))g.fill(x+7,a+1,x+w-7,b,0x1b77411d);
            int icon=x+(compact?20:26);
            g.fill(icon-11,mid-11,icon+11,mid+11,0xff805d38);
            g.fill(icon-10,mid-10,icon+10,mid+10,0xff35291f);
            if(loans[i]==null)loans[i]=Armoury.weapon(kind.blade);
            g.renderItem(loans[i],icon-8,mid-8);
            text(g,kind.title,x+pad,ty,INK);
            String numbers=(kind.count(true)+1)+" 人对 "+kind.count(false)+" 人";
            text(g,(compact?"":kind.weapon+"，")+numbers,x+pad+54,ty,MUTED);
            text(g,fit(compact?kind.cue:kind.hint,w-pad-80),x+pad,ty+(tall?18:13),GREEN);
            int bx=x+w-67;
            if(allowed)button(g,bx,mid-9,56,18,"入场 "+(i+1),true,kind.hint,()->send("practice",i));
            else middle(g,"暂闭",bx+28,mid-5,RED);
            if(over(x+8,a,w-80,b-a))tip=new String[]{kind.title+"（"+kind.weapon+"）",kind.hint,
                "临时队伍，不消耗军粮、时间和部下"};
        }
        g.fill(x+1,y+h-20,x+w-1,y+h-1,INK);
        String note=Practice.debrief(c.message);
        if(note.isEmpty())note=ClientEvents.key('M')+" 收操。工具栏可换兵器，负伤不计入战役";
        middle(g,fit(note,w-14),x+w/2,y+h-15,GOLD);
        info(x+2,y+h-20,w-4,19,note);
    }
    private int fittingSlot=1,fittingChoice=-1,previewKey=-1,previewVisage=-1;
    private RemotePlayer mannequin;
    private float portraitYaw=-1.07f;
    private String equipmentLine(String text,int room){
        return measure(text)<=room?text:text.replace(" ","");
    }
    private void wardrobe(GuiGraphics g){
        int w=Math.min(487,width-12),h=Math.min(300,height-TOP-FOOT-6);
        int x=(width-w)/2,y=TOP+(height-TOP-FOOT-h)/2;
        panel=new Box(x,y,w,h);
        g.fill(0,TOP,width,height-FOOT,0x79100D08);
        frame(g,panel,COPPER,0xFFDED0AB);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        g.fill(x+1,y+1,x+w-1,y+20,INK);
        Heraldries.shine(g,x+11,y+10,4,BRASS);
        text(g,w<360?"行装":"军械与行装",x+21,y+6,GOLD);
        int tools=x+Math.max(w<360?47:82,w/2-134);
        button(g,tools,y+3,42,15,"演武 L",false,"借用兵器，不计战损",()->select(SCHOOL));
        button(g,tools+44,y+3,52,15,"角色捏脸",true,"预设或自定义面容",this::openEditor);
        button(g,tools+98,y+3,37,15,"成长",c.talents.available()||c.professions.available(),"查看武艺、实务熟练与专长",()->select(TALENTS));
        if(c.talents.available()||c.professions.available())Heraldries.shine(g,tools+131,y+5,3,GOLD);
        button(g,tools+137,y+3,43,15,"锻造 Y",c.smithy.offer(c)!=null,"开炉、接活、查看兵器架和账簿",()->select(FORGE));
        int purseRoom=x+w-22-(tools+184);
        String silver=c.gold+" 银";
        text(g,fit(measure("现银 "+silver)<=purseRoom?"现银 "+silver:silver,purseRoom),tools+184,y+6,LIGHT);
        info(tools+184,y+2,purseRoom,16,"现有 "+silver);
        button(g,x+w-19,y+3,16,14,"×",false,"收起",()->select(MAP));
        int portraitWidth=(int)(w*.38),pw=portraitWidth-10,ph=h-49;
        frame(g,new Box(x+6,y+24,pw,ph),COPPER,0xFF393230);
        g.fillGradient(x+7,y+25,x+5+pw,y+23+ph,0xFF1B2627,0xFF645747);
        int mid=x+6+pw/2;
        int slot=fittingSlot;
        var gear=c.gear;
        int id=fittingChoice<0?gear.worn[slot]:fittingChoice;
        var made=slot==4&&fittingChoice<0?c.smithy.held():null;
        int key=3+gear.color+slot*9;
        for(int t=0;t<5;t++)key=key*9+(t==slot?id:gear.worn[t]);
        key=key*73+(made==null?0:1+made.form()+made.grade()*24);
        if(mannequin==null){
            mannequin=new RemotePlayer(minecraft.level,minecraft.player.getGameProfile());
            mannequin.setId(-16017);
        }
        if(key!=previewKey||gear.visage!=previewVisage){
            Wardrobe preview=new Wardrobe();
            preview.color=gear.color;
            preview.visage=gear.visage;
            preview.worn=gear.worn.clone();
            preview.worn[slot]=id;
            Armoury.dress(mannequin,preview);
            mannequin.setItemSlot(EquipmentSlot.MAINHAND,made!=null?SmithSteel.issue(made):slot==4?Armoury.weapon(preview.worn[4]):net.minecraft.world.item.ItemStack.EMPTY);
            previewKey=key;
            previewVisage=gear.visage;
        }
        int scale=(int)Math.min(pw*.54,(ph-14)*.421);
        // Keep the entire 3D pass above the caption and turn buttons.
        int shoeLine=y+ph+3;
        g.enableScissor(x+7,y+25,x+pw+5,y+ph+6);
        boolean longShaft=made!=null?made.type()==2:slot==4&&id==2;
        InventoryScreen.renderEntityInInventoryFollowsAngle(g,longShaft?mid+pw/8:mid,shoeLine,
            longShaft?(int)(scale*.85f):scale,portraitYaw+(longShaft?2.15f:0),.025f,mannequin);
        g.disableScissor();
        button(g,x+9,y+ph+6,18,14,"‹",false,"转身",()->portraitYaw+=2.25f);
        button(g,x+pw-15,y+ph+6,18,14,"›",false,"转身",()->portraitYaw-=2.25f);
        int worn=slot==4?c.smithy.blade(c):gear.worn[slot];
        int fitId=made!=null?worn:id;
        int armour=gear.armor()+Wardrobe.DEFENCE[slot][fitId]-Wardrobe.DEFENCE[slot][worn];
        int weight=c.smithy.weight(c)+Wardrobe.MASS[slot][fitId]-Wardrobe.MASS[slot][worn];
        boolean same=id==gear.worn[slot]&&(slot!=4||c.smithy.held()==null);
        boolean preview=made==null&&!same;
        if(preview)middle(g,slot==4?"试用":"试穿",mid,y+ph+9,GOLD);
        String totals=equipmentLine("护甲 "+armour+" 点，负重 "+weight+" 点",pw-1);
        middle(g,totals,mid,y+h-17,INK);
        info(x+5,y+h-20,pw,16,preview?"预览换装后的全身属性":"当前全身属性",
            "全身护甲 "+armour+" 点","装备总重 "+weight+" 点","行囊的载货量另算");
        int left=x+portraitWidth+3,wide=x+w-8-left,cell=wide/5;
        for(int i=0;i<5;i++){
            int k=i;
            button(g,left+i*cell,y+24,cell-1,16,Wardrobe.SLOTS[i],slot==i,
                k==4?"已佩带"+c.smithy.weaponName(c):"已穿戴"+Wardrobe.PIECES[k][gear.worn[k]],()->{fittingSlot=k;fittingChoice=-1;});
        }
        int start=y+44,end=y+h-30;
        int stride=Math.min(29,(end-start)/6);
        boolean icons=stride>=20&&wide>=218;
        for(int i=0;i<Wardrobe.PIECES[slot].length;i++){
            int piece=i,by=start+stride*i;
            boolean selected=made==null&&i==id,equipped=(slot!=4||c.smithy.held()==null)&&gear.worn[slot]==i;
            Box row=new Box(left,by,wide,stride);
            boolean hover=row.has(mx,my);
            if(selected||hover)g.fill(left,by,left+wide,by+stride-1,selected?0xFF705037:0x32B0814B);
            else g.fill(left,by+stride-1,left+wide,by+stride,0x39866336);
            int color=selected?LIGHT:INK,ty=by+(stride-9)/2;
            int price=Wardrobe.PRICE[slot][i];
            String state=equipped?(slot==4?"佩带中":"穿戴中"):gear.owns(slot,i)?"已收藏":price<0?"加冕":price+" 银";
            int ix=left+5;
            if(icons&&slot<4&&(i>0||slot==1)){
                g.blit(BlockCrown.id("textures/item/kit_"+slot+"_"+i+".png"),ix,by+(stride-18)/2,18,18,0,0,32,32,32,32);
                ix+=23;
            }else if(icons){
                if(slot==4&&i==2)g.blit(BlockCrown.id("textures/item/lance.png"),ix,by+(stride-18)/2,18,18,0,0,32,32,32,32);
                ix+=23;
            }
            text(g,Wardrobe.PIECES[slot][i],ix,ty,color);
            text(g,state,left+wide-measure(state)-5,ty,selected?GOLD:equipped?GREEN:MUTED);
            int begin=ix+measure(Wardrobe.PIECES[slot][i])+4;
            int stop=left+wide-measure(state)-9;
            String attributes=equipmentLine((slot==4?Wardrobe.STYLES[i]:"护甲 "+Wardrobe.DEFENCE[slot][i]+" 点")+
                "，重量 "+Wardrobe.MASS[slot][i]+" 点",stop-begin);
            int statX=Math.max(begin,Math.min(left+wide*38/100,stop-measure(attributes)));
            if(statX+measure(attributes)<=stop)
                text(g,attributes,statX,ty,color);
            if(hover){
                int change=Wardrobe.DEFENCE[slot][i]-Wardrobe.DEFENCE[slot][worn];
                int mass=Wardrobe.MASS[slot][i]-Wardrobe.MASS[slot][worn];
                String terms=equipped?"已在使用":gear.owns(slot,i)?"已收藏，换装免费":
                    price<0?"立国加冕时授予":"售价 "+price+" 银，"+(c.gold<price?"还差 "+(price-c.gold)+" 银":"购置后剩 "+(c.gold-price)+" 银");
                tip=new String[]{Wardrobe.PIECES[slot][i]+"（"+terms+"）",
                    slot==4?Wardrobe.STYLES[i]:"这件护甲提供 "+Wardrobe.DEFENCE[slot][i]+" 点防护",
                    "单件重量 "+Wardrobe.MASS[slot][i]+" 点",
                    equipped?"全身护甲 "+gear.armor()+" 点":"换装后护甲从 "+gear.armor()+" 点变为 "+(gear.armor()+change)+" 点",
                    equipped?"装备总重 "+c.smithy.weight(c)+" 点":"负重从 "+c.smithy.weight(c)+" 点变为 "+(c.smithy.weight(c)+mass)+" 点"};
            }
            actions.add(new Button(row,()->fittingChoice=piece));
        }
        boolean owns=gear.owns(slot,id);
        int price=Wardrobe.PRICE[slot][id];
        if(slot==4&&c.smithy.held()!=null){
            var weapon=c.smithy.held();
            button(g,left,start+4*stride+1,wide,Math.max(14,stride+2),weapon.name()+"（佩带中）",made!=null,
                weapon.details(),()->fittingChoice=-1);
        }
        if(made!=null){
            button(g,left,end+5,wide,19,"查看兵器架",true,made.details(),()->{
                select(FORGE);forge.rack(c.smithy.worn());
            });
        }else{
            String closed=owns||price<0?"":Wardrobe.merchant(c);
            if(!closed.isEmpty()){
                middle(g,fit(closed,wide-4),left+wide/2,end+10,RED);
                info(left,end+5,wide,19,closed);
                return;
            }
            String label=same?slot==4?"佩带中":"穿戴中":owns?slot==4?"佩带":"穿戴":price<0?"加冕授予":
                c.gold<price?"还差 "+(price-c.gold)+" 银":(slot==4?"购置并佩带 ":"购置并穿戴 ")+price+" 银";
            String detail=owns?"已收藏，换装免费":price<0?"立国加冕时授予":
                "售价 "+price+" 银，现有 "+c.gold+" 银"+(c.gold<price?"，"+label:"，购置后剩 "+(c.gold-price)+" 银");
            button(g,left,end+5,wide,19,label,!same&&(owns||price>=0&&c.gold>=price),detail+"。所选装备只在战役内生效",
                ()->Net.send("wear",slot,id));
        }
    }

    private void ledger(GuiGraphics g) {
        if(width>=480&&tab>ARMY&&tab<GEAR){
            Heraldries.wood(g,panel.x-4,TOP,panel.w+8,height-TOP-FOOT);
            g.fill(panel.x-3,TOP,panel.x-2,height-FOOT,0xff8b673c);
        }
        if(tab==TRADE&&harbour.show(g,c,panel.x,panel.y,panel.w,panel.h,()->select(MAP)))return;
        if(tab==TRADE&&enterprise.show(g,c,panel.x,panel.y,panel.w,panel.h,()->select(MAP)))return;
        if (width < 480) g.fill(0, TOP, width, height - FOOT, 0x7F140F0B);
        int x = panel.x, y = panel.y, w = panel.w, h = panel.h;
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0x6B1C140D);
        frame(g, panel, BRASS, PAPER);
        int bottom = y + h - 17;
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        g.fill(x+1,y+1,x+w-1,y+20,INK);
        Heraldries.shine(g, x + 10, y + 10, 4, GOLD);
        Heraldries.shine(g, x + 10, y + 10, 2, RED);
        String place = here() == null ? "野外" : here().name;
        String title = switch (tab) {
            case TRADE -> here() == null ? "行囊（尚未抵达据点）" : place + "市场余款 " + here().cash+" 银";
            case QUEST -> place + "差事";
            default -> "战报（参战 " + c.battles + " 场，胜 " + c.victories + " 场）";
        };
        if(tab==QUEST&&petition!=null){
            text(g,fit(place+"差事",w-115),x+19,y+6,LIGHT);
            button(g,x+w-84,y+3,61,14,"差事簿",false,"按 Esc 返回驿站差事",this::desk);
            button(g,x+w-19,y+3,16,14,"×",false,"回到舆图",()->select(MAP));
            petition.drawPetition(g,c,x,y,w,h);
            return;
        }
        String matter=tab==QUEST?c.compact.decrees.commons.current(c):"";
        int marketStep=Math.max(26,Math.min(38,(w-147)/3));
        int titleW=w-(tab==TRADE?43+marketStep*3:tab==LOG||!matter.isEmpty()?110:44);
        String display=title;
        if(tab==TRADE&&here()!=null&&measure(title)>titleW){
            display="市场余款 "+here().cash+" 银";
            if(measure(display)>titleW)display="市场有 "+here().cash+" 银";
        }
        if(!display.equals(title)||measure(title)>titleW)info(x+17,y+3,titleW+3,15,title);
        text(g,fit(display,titleW),x+19,y+6,LIGHT);
        if(!matter.isEmpty())button(g,x+w-84,y+3,61,14,"本地事务",true,matter+"，查看当地民心与酬劳",this::hearPetition);
        if(tab==LOG)button(g,x+w-84,y+3,61,14,"本战清册",c.fieldRecord.present(),"查看缴获、伤亡、军需和熟练",()->select(FIELD_RECORD));
        if(tab==TRADE)button(g,x+w-19-3*marketStep,y+3,marketStep-2,14,
            cn.blockcrown.sim.SideWords.HOUSE_BUTTON,false,cn.blockcrown.sim.SideWords.HOUSE_MARKET,
            ()->familyPage(cn.blockcrown.sim.FamilyPages.HOUSE));
        if(tab==TRADE)button(g,x+w-19-2*marketStep,y+3,marketStep-2,14,"商行",false,"工坊、车队与收支",enterprise::open);
        if(tab==TRADE)button(g,x+w-19-marketStep,y+3,marketStep-2,14,"海务",false,"船只、港口、运货与护航",harbour::open);
        button(g, x + w - 19, y + 3, 16, 14, "×", false, "收起", () -> select(MAP));
        int inner = w - 16;
        x += 8; y += 24;
        switch (tab) {
            case TRADE -> market(g, x, y, inner, bottom);
            case QUEST -> quests(g, x, y, inner, bottom);
            case LOG -> journal(g, x, y, inner, bottom);
        }
    }

    private boolean fiveGoods;
    private TradeGuide.Basket basket;
    private Campaign basketSent;

    /** Open a price comparison, never an order. Returning to the market at a
     * way station must not replace a consignment that is already paid for. */
    void marketOffer(TradeGuide.Quote offer){
        if(battle()||c.naval.sailing())return;
        harbour.leave();enterprise.leave();
        if(offer!=null&&offer.start()==c.here&&(basket==null||!basket.waiting()&&basket.left()==0))
            basket=new TradeGuide.Basket(c,offer);
        showPage(TRADE);
    }
    private void confirmLot(TradeGuide.Ticket ticket){
        if(basket!=null&&basket.submit(c,ticket)){
            basketSent=c;
            Net.send("quote",ticket.code(),ticket.stamp());
        }
    }
    private void lotRow(GuiGraphics g,int x,int y,int w){
        var note=basket;
        var q=note.route;
        String commodity=Campaign.GOODS[q.good()],destination=c.sites.get(q.end()).name;
        String journey=c.sites.get(q.start()).name+" → "+destination;
        int room=w-18;
        button(g,x+room+2,y,16,14,"×",false,"收起本单记录。已买的货留在行囊",()->{basket=null;basketSent=null;});
        if(note.waiting()){
            text(g,"正在核对成交数量和货款",x+1,y+2,MUTED);return;
        }
        if(note.bought()&&note.left()==0){
            int delta=note.difference();
            String amount="共售 "+note.sold()+" 份，共收 "+note.income()+" 银";
            String result=note.moved()>0?"另有变动 "+note.moved()+" 份，未计价":"买卖差价 "+(delta>0?"+":"")+delta+" 银";
            int color=note.moved()>0?MUTED:delta<0?RED:GREEN;
            int available=room-6-measure(result);
            if(measure(amount)>available)amount=amount.replace(" ","");
            if(measure(amount)>available)amount="累计收 "+note.income()+" 银";
            if(measure(amount)>available&&note.moved()>0)result="另有变动 "+note.moved()+" 份";
            text(g,amount,x+1,y+2,INK);text(g,result,x+room-measure(result),y+2,color);
            info(x,y,room,14,journey+"，"+commodity+" "+q.quantity()+" 份，货本 "+q.cost()+" 银",
                "累计售出 "+note.sold()+" 份，共收 "+note.income()+" 银",note.moved()>0?"另有消耗、转移或未核实的货物，不推算盈亏":
                result+"，不含军饷、路费和其他收支");
            return;
        }
        String title,label,help;
        Runnable action;
        if(!note.bought()){
            var ticket=note.purchase(c);
            if(ticket==null){
                title="报价已变，未成交";label="重新核价";help="回到风土查看当前商路和价格";
                action=()->{basket=null;showPage(ATLAS);};
            }else{
                title=commodity+"至"+destination;
                label="整单买 "+ticket.units()+" 份 "+ticket.total()+" 银";
                help=journey+"，按现价估收 "+ticket.expected()+" 银。仅买货，不自动出发";
                action=()->confirmLot(ticket);
            }
        }else if(c.here==q.start()||c.here<0){
            title=commodity+"已装 "+note.left()+" 份";
            label="去"+destination;
            help="整单购入时支付 "+q.cost()+" 银。到达后在市场卖货，按当地实价结算";
            action=()->go(q.end());
        }else{
            var ticket=note.sale(c,note.left());
            title=commodity+"余 "+note.left()+" 份";
            if(ticket==null){
                label=TradeGuide.order(c,q.good(),note.left(),false).stop();
                help="本地暂不能收购，可换个市场再卖";action=null;
            }else{
                label=(ticket.units()==note.left()?"全卖 ":"卖 ")+ticket.units()+" 份 "+ticket.total()+" 银";
                int diff=note.income()+ticket.total()-q.cost();
                help="卖给"+here().name+"。此前实收 "+note.income()+" 银，货本 "+q.cost()+" 银。"+
                    (ticket.units()==note.left()&&note.moved()==0?"卖后差价 "+(diff>0?"+":"")+diff+" 银":
                        "本次卖出后余 "+(note.left()-ticket.units())+" 份");
                action=()->confirmLot(ticket);
            }
        }
        int width=Math.min(room-48,Math.max(57,measure(label)+10));
        String shown=measure(title)<=room-width-5?title:commodity+" "+(note.bought()?note.left():q.quantity())+" 份";
        text(g,fit(shown,room-width-4),x+1,y+2,INK);
        info(x,y,room-width,14,title,journey,"整单货本 "+q.cost()+" 银，已收 "+note.income()+" 银",
            note.moved()>0?"另有变动 "+note.moved()+" 份，未计价":"到达前报价可能变化。收起本单不退货");
        if(action!=null)button(g,x+room-width,y,width,14,label,true,help,action);
        else{
            middle(g,fit(label,width-2),x+room-width/2,y+2,RED);
            info(x+room-width,y,width,14,label,help);
        }
    }
    private Campaign marketSnapshot;
    private int shownQuantity;
    private final TradeGuide.Order[] bids=new TradeGuide.Order[Campaign.GOODS.length],asks=new TradeGuide.Order[Campaign.GOODS.length];
    private int batch(){return fiveGoods||hasShiftDown()?5:1;}
    private void reprice(int count){
        if(marketSnapshot==c&&count==shownQuantity)return;
        marketSnapshot=c;shownQuantity=count;
        for(int i=0;i<Campaign.GOODS.length;i++){
            bids[i]=TradeGuide.order(c,i,count,true);
            asks[i]=TradeGuide.order(c,i,count,false);
        }
    }


    private String quote(int good, boolean buying) {
        Campaign.Site best = null;
        for (int id=0;id<c.sites.size();id++) {
            Campaign.Site other=c.sites.get(id);
            if (other == here()) continue;
            if (buying && (other.space(good) == 0 || other.cash < other.sell(good))) continue;
            if (!buying && other.stock[good] == 0) continue;
            if ((best == null || (buying ? other.sell(good) > best.sell(good) : other.buy(good) < best.buy(good)))&&TradeGuide.open(c,id))
                best = other;
        }
        if (best == null) return "暂无外地报价";
        return buying ? "卖给"+best.name+"，首份收 "+best.sell(good)+" 银" :
                "到"+best.name+"买，首份付 "+best.buy(good)+" 银";
    }

    private TradeGuide.Supply supply(){
        if(quotedSupply!=c){
            provision=TradeGuide.supply(c);
            quotedSupply=c;
        }
        return provision;
    }
    private void openSupply(){
        if(battle()||c.mission.active()||editor!=null)return;
        var offer=supply();
        sound(SoundEvents.BOOK_PAGE_TURN,1.1f);
        if(offer!=null&&offer.site()==c.here)showPage(TRADE);
        else{
            showPage(ATLAS);
            atlas.provisions(offer==null?-1:offer.site());
        }
    }

    private void market(GuiGraphics g, int x, int y, int w, int bottom) {
        Campaign.Site s = here();
        String closed=s==null?"":TradeGuide.block(c,c.here);
        if(basket!=null&&basketSent!=c){
            basket.observe(c);basketSent=null;
            if(!basket.bought()&&c.here!=basket.route.start())basket=null;
        }
        int count=batch();
        if(s!=null&&closed.isEmpty())reprice(count);
        text(g, "货物", x + 2, y, MUTED);
        text(g, "持有", x + 35, y, MUTED);
        if (s != null) {
            text(g, "库存", x + 65, y, MUTED);
            middle(g, count==1?"买一份":"批量买", x + w - 69, y, MUTED);
            middle(g, count==1?"卖一份":"批量卖", x + w - 22, y, MUTED);
        }
        y += 12;
        boolean noted=basket!=null&&closed.isEmpty()&&bottom-y>=102;
        int pitch = Math.min(33, (bottom - y - 1-(noted?17:0)) / Campaign.GOODS.length);
        for (int i = 0; i < Campaign.GOODS.length; i++,y+=pitch) {
            int id = i, mid = y + pitch / 2;
            if(noted&&basket.route.good()==i)g.fill(x-2,y,x+w+2,y+pitch,0x4655763f);
            else if (i % 2 == 0) g.fill(x - 2, y, x + w + 2, y + pitch, 0x22723F17);
            text(g, Campaign.GOODS[i], x + 2, mid - 4, INK);
            text(g, Integer.toString(c.cargo[i]), x + 37, mid - 4, c.cargo[i] > 0 ? GREEN : MUTED);
            if (s != null) {
                text(g, Integer.toString(s.stock[i]), x + 67, mid - 4, INK);
                if(!closed.isEmpty()){
                    middle(g,"—",x+w-69,mid-4,MUTED);
                    middle(g,"—",x+w-22,mid-4,MUTED);
                    info(x,mid-7,w,14,closed);
                    continue;
                }
                var buy=bids[i];
                var sell=asks[i];
                priceCell(g,x+w-91,mid,buy,true,id,count);
                priceCell(g,x+w-44,mid,sell,false,id,count);
                if(new Box(x,mid-7,w,14).has(mx,my)){
                    boolean buying=mx>=x+w-91&&mx<x+w-45,selling=mx>=x+w-44;
                    var lines=new ArrayList<String>();
                    lines.add(Campaign.GOODS[i]+"（"+here().name+"）");
                    if(!selling)lines.add(priceLine(buy,true,s.buy(i)));
                    if(!buying)lines.add(priceLine(sell,false,s.sell(i)));
                    if(count==1)lines.add("按住 Shift 可一次交易至多 5 份");
                    else lines.add("每成交一份，下一份按新库存计价");
                    lines.add(quote(i,false));lines.add(quote(i,true));
                    lines.add("外地报价在抵达前可能变化");
                    tip=lines.toArray(String[]::new);
                }
            }
        }
        if(noted)lotRow(g,x,bottom-16,w);
        String load="已装 "+c.load()+" 份，最多 "+c.capacity()+" 份";
        boolean trading=s!=null&&closed.isEmpty();
        String how=s==null?"到据点交易":closed;
        int avail=w-(trading?71:measure(how)+6);
        if(measure(load)>avail)load="已装 "+c.load()+" 份，上限 "+c.capacity();
        if(measure(load)<=avail)text(g,load,x,bottom+2,MUTED);
        info(x,bottom,avail,14,"行囊内有 "+c.load()+" 份货物","全队可装 "+c.capacity()+" 份",
            c.load()>c.capacity()?"超载会拖慢行军速度":"还可装 "+(c.capacity()-c.load())+" 份");
        if(trading)button(g,x+w-67,bottom,67,14,fiveGoods?"改为一份":count==5?"固定五份":"改为五份",
            count==5,count==1?"一次最多五份，也可按住 Shift":"显示整批总价，按库存和余款结算",()->fiveGoods=!fiveGoods);
        else text(g,how,x+w-measure(how),bottom+2,closed.isEmpty()?MUTED:RED);
    }
    private void priceCell(GuiGraphics g,int x,int mid,TradeGuide.Order o,boolean buy,int good,int count){
        String label=priceTag(o,count);
        if(o.units()==0){
            g.fill(x,mid-6,x+44,mid+6,0x19502b1b);
            middle(g,label,x+22,mid-4,MUTED);
            return;
        }
        if(measure(label)>41)label=label.replace(" ","");
        boolean tracked=basket!=null&&basket.route.good()==good;
        if(tracked&&basket.waiting()){middle(g,"核价中",x+22,mid-4,MUTED);return;}
        if(tracked&&!buy&&o.units()<=basket.left()){
            var t=basket.sale(c,o.units());
            if(t!=null){
                button(g,x,mid-7,44,14,label,true,null,()->confirmLot(t));
                return;
            }
        }
        button(g,x,mid-7,44,14,label,!buy,null,()->Net.send(buy?"buy":"sell",good,count));
    }
    private static String priceTag(TradeGuide.Order o,int count){
        if(o.units()==0)return switch(o.limit()){
            case STOCK->"售罄";case PACK->"满载";case EMPTY->"无货";case PURSE->"钱不够";
            case CASH->"商人缺钱";case STORE->"仓满";default->"停市";
        };
        if(count==1)return o.total()+"银";
        return o.units()+"份 "+o.total()+"银";
    }
    private static String priceLine(TradeGuide.Order o,boolean buy,int first){
        String action=buy?"买入":"卖出";
        if(o.units()==0)return "无法"+action+"，"+o.stop()+(o.limit()==TradeGuide.Limit.STOCK?"":"（首份 "+first+" 银）");
        return action+" "+o.units()+" 份，"+(buy?"共付 ":"共收 ")+o.total()+" 银"+
            (o.limit()==TradeGuide.Limit.NONE?"":"（"+(o.limit()==TradeGuide.Limit.STOCK?"只剩这几份":o.limit()==TradeGuide.Limit.EMPTY?"仅有这些":o.stop())+"）");
    }

    private void translated(GuiGraphics g,int x,int y,int w,int bottom,cn.blockcrown.sim.PostTerms.View post){
        int height=bottom-y;
        boolean active=c.questTo>=0,compact=height<169;
        boolean portrait=c.tales.with(5)&&height>=204&&w>=185;
        int pitch=compact?11:14;
        if(!compact){
            text(g,active?"驿路送信（已接取）":"驿路送信",x,y,GREEN);
            y+=18;
        }
        text(g,fit(c.questText(),w),x,y,INK);
        info(x,y,w,11,c.questText(),active?"抵达目的地自动交信":"送信酬金已含旅伴加成");
        y+=compact?13:18;
        int entry=y,cx=x,room=w;
        if(portrait){
            int pw=Math.min(71,w/3);
            ConversationPortrait.draw(g,c,false,5,x+2,y+2,pw-4,78,post.speech());
            cx=x+pw+8;room-=pw+8;
        }
        text(g,fit(post.title(),room),cx,y,RED);y+=pitch;
        for(String row:lines(post.speech(),room)){
            text(g,row,cx,y,INK);y+=pitch;
        }
        if(!post.effect().isEmpty())for(String row:lines(post.effect(),room)){
            text(g,row,cx,y,RED);y+=pitch;
        }
        if(portrait)y=Math.max(y,entry+84);
        info(x,entry,w,y-entry,post.title(),post.speech(),post.effect());
        y+=compact?2:5;
        int right=post.button().isEmpty()?0:Math.max(73,measure(post.button())+11);
        int first=right==0?w:w-right-3,packet=post.packet();
        String closed=here()==null?"抵达据点后接信":TradeGuide.block(c,c.here);
        boolean ask=post.canAsk()&&(active||closed.isEmpty());
        if(active){
            int to=c.questTo;
            button(g,x,y,first,16,"前往"+c.sites.get(to).name,true,"抵达目的地自动交信",()->travel(to));
        }else if(closed.isEmpty()){
            button(g,x,y,first,16,"接下委托",true,"签下当前驿信，抵达目的地自动交付",()->Net.send("quest",packet,0));
        }else text(g,fit(closed,w),x,y+3,RED);
        if(right>0&&(active||closed.isEmpty()))button(g,x+w-right,y,right,16,post.button(),ask,ask?post.hint():"弥罗不在队中",
            ()->{if(ask)Net.send("letter",packet,0);});
        y+=compact?22:28;
        g.fill(x,y-4,x+w,y-3,BRASS);
        if(bottom-y>=46){
            text(g,"短工（每日一次）",x,y,GREEN);y+=15;
            text(g,fit("做满 6 小时得 15 银，另给至多 2 份面包",w),x,y,INK);y+=15;
        }
        if(c.workSite>=0){
            text(g,"做工还剩 "+Math.max(0,(c.waitUntil-c.time)*6)+" 分钟",x,y+2,RED);
        }else if(here()!=null&&!closed.isEmpty()){
            text(g,fit(closed,w),x,y+2,RED);
        }else if(here()!=null&&c.lastWork!=c.day()){
            String hint=c.career.attached>=0&&!c.domain.underArms()?"接活将离开军团，停工无酬":"中途离开无酬";
            button(g,x,y,w,15,"留在"+here().name+LocalTrade.work(c.here),false,"做满 6 小时得 15 银，另给至多 2 份面包。"+hint,()->send("work"));
        }else text(g,here()==null?"到据点寻找短工":"今天已领工钱",x,y+2,MUTED);
        text(g,fit("按时送达信件还可获得 3 点声望",w),x,bottom+2,MUTED);
    }

    private void quests(GuiGraphics g, int x, int y, int w, int bottom) {
        var post=c.post();
        if(post!=null){translated(g,x,y,w,bottom,post);return;}
        boolean active = c.questTo >= 0;
        String closed=here()==null?"":TradeGuide.block(c,c.here);
        int row = Math.min(20, (bottom - y) / 8);
        text(g, active ? "驿路送信（已接取）" : "驿路送信", x, y, GREEN);
        text(g, fit(c.questText(), w), x, y + row, INK);
        info(x,y+row,w,11,c.questText(),active?"抵达后自动交信":"按时送达可获酬金");
        if (active) {
            int to = c.questTo;
            button(g, x, y + row * 2, w, 16, "前往" + c.sites.get(to).name, true, "抵达目的地自动交信", () -> travel(to));
        } else if (!closed.isEmpty()) {
            text(g,fit(closed,w),x,y+row*2+2,RED);
        } else if (here() != null && c.lastQuest != c.day()) {
            button(g, x, y + row * 2, w, 16, "接下委托", true, "路程越远期限越长，抵达目标后自动结算", () -> send("quest"));
        }
        y += row * 4;
        g.fill(x, y - 4, x + w, y - 3, BRASS);
        text(g, "短工（每日一次）", x, y, GREEN);
        text(g, "做满 6 小时得 15 银，另给至多 2 份面包", x, y + row, INK);
        if (c.workSite >= 0) {
            text(g, "做工还剩 " + Math.max(0, (c.waitUntil - c.time) * 6) + " 分钟", x, y + row * 2, RED);
        } else if (!closed.isEmpty()) {
            text(g, fit(closed,w),x,y+row*2+2,RED);
        } else if (here() != null && c.lastWork != c.day()) {
            String hint=c.career.attached>=0&&!c.domain.underArms()?"接活将离开军团，中途停工没有报酬":"中途离开将无法获得报酬";
            button(g, x, y + row * 2, w, 16, "留在" + here().name + LocalTrade.work(c.here), false, hint, () -> send("work"));
        } else text(g, here() == null ? "到据点寻找短工" : "今天已领工钱", x, y + row * 2, MUTED);
        text(g, "按时送达信件还可获得 3 点声望", x, bottom + 2, MUTED);
    }

    private void journal(GuiGraphics g, int x, int y, int w, int bottom) {
        List<String> entries = new ArrayList<>();
        List<Boolean> first = new ArrayList<>();
        for (String event : c.log) {
            boolean start = true;
            // Present old log stamps in the same style without mutating prior saves.
            String entry=event.replaceFirst("^(第[0-9]+日 [0-9]+时) · ","$1    ");
            for (String line : lines(entry, w - 10)) {
                entries.add(line);
                first.add(start);
                start = false;
            }
        }
        int visible = Math.max(1, (bottom - y) / 13);
        scrollLimit = Math.max(0, entries.size() - visible);
        scroll = clamp(scroll, 0, scrollLimit);
        for (int i = scroll; i < Math.min(entries.size(), scroll + visible); i++) {
            if (first.get(i)) Heraldries.shine(g, x + 2, y + 4, 2, RED);
            text(g, entries.get(i), x + 9, y, first.get(i) ? INK : MUTED);
            y += 13;
        }
        button(g, x, bottom - 1, 37, 15, "上页", false, null, () -> scroll = Math.max(0, scroll - visible));
        middle(g, "滚轮翻阅", x + w / 2, bottom + 2, MUTED);
        button(g, x + w - 37, bottom - 1, 37, 15, "下页", false, null, () -> scroll = Math.min(scrollLimit, scroll + visible));
    }

    /** Signed order. The player sees the consequences before any soldier is deployed. */
    private void decision(GuiGraphics g){
        FieldMission m=c.mission;
        var battle=m.chapter;
        var site=c.sites.get(m.site);
        int w=Math.min(374,width-16),h=202,x=(width-w)/2,y=(height-h)/2,mid=width/2;
        int enemySide=m.opposition(c);
        int banner=enemySide<0?RED:Heraldries.color(enemySide);
        frame(g,new Box(x,y,w,h),BRASS,PAPER);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        Heraldries.wood(g,x+1,y+1,w-2,27);
        g.fill(x+2,y+26,x+w-2,y+28,banner);
        g.fill(x+2,y+28,x+w-2,y+29,BRASS);
        Heraldries.shield(g,x+18,y+15,site.faction,23);
        Heraldries.shine(g,x+w-14,y+14,4,GOLD);
        Heraldries.shine(g,x+w-14,y+14,2,banner);
        middle(g,fit(battle.title()+"（"+site.name+"）",w-62),mid,y+10,LIGHT);
        middle(g,fit(m.goal(),w-18),mid,y+37,INK);
        int l=x+11,r=x+w-11;
        g.fill(l,y+52,r,y+71,0x23714726);
        g.fill(l,y+52,r,y+53,0x886a4128);
        g.fill(l,y+70,r,y+71,0x886a4128);
        boolean personal=battle.cap()==0,peaceful=personal&&battle.foes==0;
        String friendly=personal?(m.action>=0&&m.action<8?Roadfolk.ALL[m.action].name()+"同行":"独自前往"):
            "随行 "+battle.own+" 人，上限 "+battle.cap()+" 人"+(battle.code==1013?"，水手 20 人":"");
        String foes=peaceful?"部队在外等候":(personal?"守卫约 ":"对方约 ")+battle.foes+" 人"+(battle.code==1421?"，另有援军":"");
        middle(g,fit(friendly+"    "+foes,w-28),mid,y+58,MUTED);
        for(int i=0;i<2;i++){
            int ty=y+79+i*16,color=i==0?GREEN:RED;
            Heraldries.shine(g,l+5,ty+4,3,color);
            text(g,personal?i==0?"成":"险":i==0?"胜":"败",l+14,ty,color);
            text(g,fit(i==0?battle.success():battle.defeat(),w-59),l+32,ty,INK);
        }
        String caution=personal?"按 "+ClientEvents.key('R')+" 交互，按 "+ClientEvents.key('M')+" 指向离场的蓝旗":battle.disloyal(c)?"与效忠国交战，忠诚降低 10 点，无军功":
            battle.peaceful(c)?"带足二十四人可免战":
            battle.mayCommand()?"可交由部下指挥，胜负与战损当场结算":"此战须亲自上阵";
        String blocked=cn.blockcrown.sim.ChapterBattle.blocked(c,battle.code);
        if(m.convalescent(c))blocked="伤退休养中";
        middle(g,fit(blocked.isEmpty()?caution:blocked,w-26),mid,y+113,
                battle.disloyal(c)||!blocked.isEmpty()?RED:MUTED);
        g.fill(l,y+129,r,y+130,0x77714b2e);
        int gap=5,cell=(r-l-gap)/2,serial=m.serial,type=m.type;
        if(blocked.isEmpty()){
            button(g,l,y+137,battle.mayCommand()?cell:r-l,20,personal?"亲自前往":"亲自上阵",true,
                (battle.errand()?"":"重伤可获救一次，")+"蓝旗旁长按 "+ClientEvents.key('R')+" 五秒撤离",()->Net.send("fight",serial,type));
            if(battle.mayCommand())button(g,l+cell+gap,y+137,r-l-cell-gap,20,"指挥作战",false,
                "按上阵兵种、装备、人数与士气结算",()->Net.send("direct",serial,type));
        }else middle(g,"暂时无法出战",mid,y+142,MUTED);
        button(g,l,y+162,cell,17,personal?"稍后前往":"暂不出战",false,"暂时离开，保留所选任务",()->Net.send("postpone",serial,type));
        button(g,l+cell+gap,y+162,r-l-cell-gap,17,"返回 MC",false,"下次打开舆图时重新确认",this::onClose);
        middle(g,personal?"确认前可取消，离场按现场进展结算":"确认前可取消，战中撤退按失败结算",mid,y+185,MUTED);
    }

    private Campaign assessed;
    private String warningFromWagon="";
    private void encounter(GuiGraphics g) {
        actions.clear();
        tip = null;
        Campaign.Party p = c.parties.get(c.encounter);
        g.fill(0, 0, width, height, 0xA516100B);
        if(c.mission.chapter!=null){decision(g);return;}
        if(brief.active(c)){
            int w=Math.min(width-12,536),h=Math.min(height-TOP-FOOT-6,298);
            panel=new Box((width-w)/2,TOP+(height-TOP-FOOT-h)/2,w,h);
            brief.draw(g,c,panel.x,panel.y,w,h);
            return;
        }
        if(people.inParley()&&c.relations.mayParley(c)){
            int w=Math.min(width-12,536),h=Math.min(height-TOP-FOOT-6,298);
            panel=new Box((width-w)/2,TOP+(height-TOP-FOOT-h)/2,w,h);
            people.drawEncounter(g,c,panel.x,panel.y,w,h);
            return;
        }
        // Terrain selection is identical to 临阵布置. It is not a render-time operation.
        if(c!=assessed){
            assessed=c;warningFromWagon=CampVoices.caution(c);
        }
        int art=warningFromWagon.isEmpty()?0:18;
        int w = Math.min(290, width - 18), x = (width - w) / 2, y = (height - 148 - art) / 2;
        frame(g, new Box(x, y, w, 148 + art), GOLD, PAPER);
        Heraldries.vellum(g,x+1,y+1,w-2,146+art);
        g.fill(x+1,y+1,x+w-1,y+22,RED);
        if(c.mission.active()){
            var mission=c.mission;
            if(mission.type==FieldMission.NAVAL){harbour.encounter(g,c,x,y,w,148);return;}
            middle(g,mission.title(),width/2,y+7,LIGHT);
            middle(g,fit(mission.goal(),w-18),width/2,y+31,INK);
            String field=(mission.type==FieldMission.NAVAL?"驶向":"")+c.sites.get(mission.site).name;
            middle(g,fit(field+ "，最多带 "+mission.allowed(c)+" 人"+(mission.seconds()>0? "，限时 "+mission.seconds()+" 秒":""),w-14),width/2,y+46,MUTED);
            button(g,x+10,y+63,w-20,19,"亲自上阵",true,mission.goal(),()->Net.send("fight",mission.serial,mission.type));
            button(g,x+10,y+87,w-20,17,mission.type==FieldMission.NAVAL?"撤回港口":"撤回营地",false,"放弃本次行动，按失败结算",()->Net.send("withdraw",mission.serial,mission.type));
            middle(g,"撤退将按失败结算",width/2,y+111,RED);
            button(g,x+10,y+125,w-20,16,"返回 MC",false,"保留本次行动",this::onClose);
            return;
        }
        boolean fort=p.kind==Dominion.GATE;
        boolean engine=fort&&c.sites.get(p.origin).town;
        boolean called=fort&&c.domain.marshal>=0;
        int home=c.defence();
        int watch=home<0?0:c.sites.get(home).guards();
        boolean village=home>=0&&!c.sites.get(home).town;
        var second=c.career.reinforcement(c);
        var hostileWing=c.enemyWing();
        String rival=p.name+(hostileWing!=null?"、"+hostileWing.name:"");
        String heading=home>=0?"守卫"+c.sites.get(home).name:called?"随军出征":fort?"强攻":p.expedition?"远征":Raid.title(c).isEmpty()?"野外遭遇":Raid.title(c);
        middle(g,fit(heading+"    "+rival,w-16),width/2,y+7,LIGHT);
        int aid=c.career.support(c);
        int quarter=w/4;
        String our="我军 "+(c.count()+1+aid+watch)+" 人"+(watch>0?"（含驻军 "+watch+" 人）":"");
        middle(g,fit(our,w/2-8),x+quarter,y+31,INK);
        middle(g,"敌军 "+c.opposition()+" 人",x+w-quarter,y+31,INK);
        if(aid>0||watch>0||hostileWing!=null){
            String detail="本队 "+(c.count()+1)+" 人（含你）"+(watch>0?"，驻军 "+watch+" 人":"");
            if(aid>0)detail+="，"+c.parties.get(c.career.attached).name+" "+c.career.vanguard(c)+" 人";
            if(second!=null)detail+="，"+second.name+" "+Math.min(8,second.count)+" 人";
            String rivals=p.name+" "+p.count+" 人"+(hostileWing==null?"":"，"+hostileWing.name+" "+hostileWing.count+" 人");
            info(x+8,y+28,w-16,14,detail,rivals);
            if(measure(rival)>w-100)info(x+8,y+5,w-16,14,rival);
        }
        middle(g,"士气 "+c.morale+"/100",x+w/6,y+46,MUTED);
        middle(g,"银币 "+c.gold,width/2,y+46,MUTED);
        middle(g,"口粮 "+c.foodDays()+" 天",x+w-w/6,y+46,MUTED);
        if(art!=0){
            g.fill(x+8,y+59,x+w-8,y+75,0x1b4f5339);
            middle(g,fit(warningFromWagon,w-24),width/2,y+62,INK);
            if(measure(warningFromWagon)>w-24)info(x+8,y+59,w-16,16,warningFromWagon);
            y+=art;
        }
        int half = (w - 24) / 2;
        if(c.mission.convalescent(c))middle(g,"伤退休养中，暂不能亲战",width/2,y+68,RED);
        else if(brief.available(c)){
            button(g,x+10,y+63,half,19,"亲自上阵",true,"按军伍常令进入战场",()->send("fight"));
            button(g,x+w-half-10,y+63,half,19,"临阵布置",false,"查看地形、敌我兵种和援军，另下本场军令",()->{brief.open(c);actions.clear();});
        }else button(g,x+10,y+63,w-20,19,village?"到村口迎敌":home>=0?"登上北门楼守城":called?"随主将上阵":engine?"亲率部下破门":"亲自上阵",true,"率领部下进入战场",()->send("fight"));
        button(g, x + 10, y + 87, half, 17, c.roll.tactic(c), false, "采用自动结算。"+c.roll.opening(c)+cn.blockcrown.sim.Career.columnEstimate(p), () -> send("auto"));
        button(g, x + w - half - 10, y + 87, half, 17, "撤离", false, village?"离开村口，村兵继续抵抗":home>=0?"离城撤退，驻军继续抵抗":called?"离开军团，忠诚下降 6 点":fort?"解除包围并放弃器械":(c.stories.partyRole(c,2)?"苔雁引路，":"")+"士气降低 "+c.escapeMorale()+" 点，花费 "+c.escapeCost()+" 银", () -> send("flee"));
        String warning = cn.blockcrown.sim.Deployment.warning(c.message) ? c.message :
            Raid.hint(c).isEmpty()?"败退将损失三成银币与部分货物":Raid.hint(c).replace("R ",ClientEvents.key('R')+" ");
        if(!c.relations.field.refusal().isBlank())warning=c.relations.field.refusal();
        if(engine)warning=c.domain.ram==2?"护送撞车破门，再占住地徽或扫清守军":"带兵靠近门扇，按 "+ClientEvents.key('R')+" 破门";
        if(called)warning=c.domain.control(c,p.origin);
        if(called&&measure(warning)>w-15)info(x+8,y+108,w-16,14,warning);
        if(home>=0)warning=village?"村兵在北路列阵，守住村口":"用弓压制敌军，撞车靠近木廊时按 "+ClientEvents.key('R')+" 投石";
        if(home>=0&&!c.relations.wall.refusal().isBlank())warning=c.relations.wall.refusal();
        middle(g, fit(warning, w - 15), width / 2, y + 111, RED);
        if(c.relations.mayParley(c)){
            button(g,x+10,y+125,half,16,home>=0?cn.blockcrown.sim.DefenceParley.title(c,home):"先说句话",true,home>=0?"与主将交涉，商量缓攻或撤军":"阵前交涉。谈不拢仍能出战或撤离",()->{
                int opening=c.relations.field.opening(c);
                if(opening>=0)Net.send("recognise",c.encounter,opening);
                people.openEncounter();actions.clear();
            });
            button(g,x+w-half-10,y+125,half,16,"返回 MC",false,"保留本次遭遇",this::onClose);
        }else button(g, x + 10, y + 125, w - 20, 16, "返回 MC", false, "保留本次遭遇", this::onClose);
    }

    /** The label stays visible even when the window is too small for the
     * crest. A wounded soldier occupies a place but cannot deploy. */
    private String[] statusTip(int kind){
        if(kind==0){
            int wages=c.wages(),salary=c.career.stipend(c);
            return new String[]{"持有 "+c.gold+" 银","全队每日发饷 "+wages+" 银",
                salary>0?"军职每日可领 "+salary+" 银":"今日没有军职俸禄",
                wages==0?"目前无需发饷":c.gold<wages?"现银不够发一次全饷":"只用现银，可付 "+c.gold/wages+" 天军饷"};
        }
        if(kind==1){
            int used=c.company.occupied(c),room=c.limit()-used;
            return new String[]{"可出战的部下 "+c.count()+" 人","养伤 "+c.company.injured(c)+" 人，仍占编制",
                "编制上限 "+c.limit()+" 人，已占 "+used+" 人",
                room<0?"超编 "+(-room)+" 人":room==0?"编制已满":"还可招募 "+room+" 人",
                "另有俘虏 "+c.company.prisoners+" 人，不占编制","按 B 查看士兵与装备"};
        }
        if(kind==2)return new String[]{"面包库存 "+c.cargo[0]+" 份","每天消耗 "+c.dailyFood()+" 份",
            c.foodDays()==0?"不够下一次发粮":"现有军粮可吃 "+c.foodDays()+" 天"};
        if(kind==3)return new String[]{"士气 "+c.morale+" 点，最高 100 点",
            "断粮时降低 15 点，欠饷时降低 10 点","低于 "+c.desertionThreshold()+" 点可能有人离队",
            "士气也影响行军速度和指挥作战"};
        int bonus=c.renown/10;
        return new String[]{"声望 "+c.renown+" 点","每 10 点声望可多带 1 人，部队最多 40 人",
            "当前声望可增加 "+bonus+" 个编制名额",
            c.limit()>=40?"部队编制已达上限":c.renown>=100?"声望已满":"再得 "+(10-c.renown%10)+" 点可多带 1 人"};
    }
    private void rationTip(){
        var info=new ArrayList<String>(java.util.Arrays.asList(statusTip(2)));
        var offer=supply();
        if(offer==null){
            info.add(c.domain.siege>=0?"围城期间不能离营":c.capacity()<=c.load()?"先腾出行囊空间":
                c.gold<1?"银币不足":"暂无可购军粮的市场");
            info.add("点击查阅各地行情");
        }else{
            info.add(c.sites.get(offer.site()).name+"可买 "+offer.quantity()+" 份，共 "+offer.cost()+" 银");
            info.add("点击查看市场，到达时价格和库存可能改变");
        }
        tip=info.toArray(String[]::new);
    }
    private void counters(GuiGraphics g,int start){
        int total=width-start-2,injured=c.company.injured(c);
        String[] large={"持有 "+c.gold+" 银","可战 "+c.count()+" 人"+(injured>0?"，负伤 "+injured+" 人":""),
            "军粮 "+c.foodDays()+" 天","士气 "+c.morale+" 点","声望 "+c.renown+" 点"};
        String[] shortLabel={c.gold+" 银","可战 "+c.count()+"人","军粮 "+c.foodDays()+"日","士气 "+c.morale+"点","声望 "+c.renown+"点"};
        int[] widths=new int[5];
        int used=0;
        for(int i=0;i<5;i++){widths[i]=measure(shortLabel[i])+4;used+=widths[i];}
        if(used>total){
            shortLabel=new String[]{c.gold+"银","可战"+c.count()+"人","军粮"+c.foodDays()+"日","士气"+c.morale+"点","声望"+c.renown+"点"};
            used=0;
            for(int i=0;i<5;i++){widths[i]=measure(shortLabel[i])+3;used+=widths[i];}
        }
        // Keep all five labels when the balance grows to six or more digits.
        int extra=Math.max(0,total-used),crest=extra>=90?16:extra>=70?12:0;
        for(int i=0;i<5;i++){
            int w=widths[i]+extra*(i+1)/5-extra*i/5,x=start;
            int labelRoom=w-(crest>0?crest+2:0);
            String words=measure(large[i])<=labelRoom-3?large[i]:shortLabel[i];
            int left=x+(labelRoom-measure(words))/2;
            if(i>0)g.fill(x,4,x+1,16,0x64876c45);
            if(crest>0){
                Heraldries.stamp(g,i,6,left+crest/2,10,crest);
                left+=crest+2;
            }
            boolean alert=i==2&&c.foodDays()<2||i==3&&c.morale<30||i==0&&c.gold<c.wages();
            text(g,words,left,5,alert?0xFFFF8964:i==0?GOLD:LIGHT);
            if(new Box(x,2,w,16).has(mx,my))tip=statusTip(i);
            if(i==2&&!battle()&&!c.mission.active()&&editor==null&&link(x,2,w,16,this::openSupply)){
                g.fill(x+3,17,x+w-3,18,BRASS);
                rationTip();
            }
            start+=w;
        }
    }

    private void header(GuiGraphics g) {
        Heraldries.wood(g,0,0,width,TOP);
        g.fill(0,0,width,1,0xffad8554);
        g.fill(0,19,width,20,0xff826341);
        g.fill(0,20,width,TOP,0x80130f0c);
        g.fill(0,TOP-1,width,TOP,BRASS);
        int x=6;
        if(width>=486){
            Heraldries.stamp(g,4,5,x+10,10,19);
            text(g,"方块与王冠",x+23,5,GOLD);
            x+=measure("方块与王冠")+41;
        }
        String date="第"+c.day()+"日"+(width<390?" ":"   ")+padded(c.hour())+":"+padded(c.minute());
        if(width-x-measure(date)<measure(c.gold+" 银 可战 "+c.count()+"人 军粮 "+c.foodDays()+"日 士气 "+c.morale+"点 声望 "+c.renown+"点")+34)
            date="第"+c.day()+"日";
        text(g,date,x,5,LIGHT);x+=measure(date)+8;
        if(link(4,1,x-8,18,this::toggleType)){
            g.fill(6,17,x-6,18,BRASS);
            tip=new String[]{"当前字体为"+CampaignType.current(),"点击或按 F7 换为"+CampaignType.other()+"，本次游戏内生效"};
        }
        counters(g,x);
        // The smallest supported screen still has a clickable way into relief.
        // A key bound to close the map can also be one of its letter shortcuts.
        int ctrl=width<354?92:width<564?125:159;
        int span=Math.min(77,(width-ctrl-8)/TABS.length);
        int[] symbol={45,49,40,46,47,53,44,55,56,57};
        int activeTab=tab==REALM&&court.showingService()?SERVICE:tab;
        x=5;
        for(int i=0;i<TABS.length;i++){
            int id=i;
            Box box=new Box(x,21,span-1,18);
            boolean active=activeTab==i,hover=box.has(mx,my);
            if(active||hover) {
                g.fillGradient(x,21,x+span-1,39,0x0019120F,active?0xAF96632D:0x8a644732);
                g.fill(x+2,38,x+span-3,39,active?GOLD:COPPER);
                if(active)Heraldries.shine(g,x+span/2,38,2,GOLD);
            }
            int ix=x+span/2;
            if(id==LOG&&c.spoils.pending(c)||id==REALM&&Council.stateAffairs(c)||id==SERVICE&&(c.career.story>0||c.roll.attention(c))||id==PEOPLE&&(c.stories.attention(c)||c.wagon.preferred(c)>=0||c.tales.active>=0||c.tales.waiting()>=0||c.here>=0&&c.tales.present(c,c.tales.preferred(c))))Heraldries.shine(g,x+span-(span>=34?6:3),24,2,0xffe69353);
            if(hover&&id==LOG)tip=c.spoils.pending(c)?new String[]{"本战清册有残械待分配",c.spoils.contents(c.fieldRecord),"第 "+c.spoils.expires(c.fieldRecord)+" 日结束前分配，下一战将替换本批"}:
                new String[]{"查看最近一战与行军札记"};
            if(hover&&id==ARMY)tip=new String[]{"按 B 查看军伍名册与装备","征兵、升级、换装、救治和调防"};
            if(hover&&id==SERVICE){
                String task=c.roll.tracker(c);
                tip=new String[]{"按 J 投军、查看军令与同袍",task.isBlank()?c.roll.requirement(c):"军旅簿里有"+task};
            }
            if(hover&&id==REALM)tip=new String[]{"按 K 查看领地，按 U 查看天下",String.join("、",Council.TABS)};
            if(hover&&id==PEOPLE)tip=new String[]{"按 P 查看旅伴、主将与国主",peopleHint()};
            if(hover&&id==ATLAS)tip=new String[]{"按 G 查看聚落、粮价和商路"};
            if(span>=44){
                Heraldries.stamp(g,symbol[i]%8,symbol[i]/8,ix-13,30,15);
                ix+=8;
            }
            middle(g,fit(TABS[i],span-2),ix,25,active?GOLD:hover?LIGHT:0xFFDDC9A5);
            actions.add(new Button(box,()->select(id)));
            x+=span;
        }
        int edge=width-5;
        button(g,edge-36,22,36,15,"返回",false,ClientEvents.key('M')+" 或 Esc 收起舆图",this::onClose);
        button(g,edge-74,22,35,15,"全图",false,"F 定位我军",()->{followShip=false;located=locatedParty=-1;zoom=1;project();});
        String view=raised?"平面":"沙盘";
        button(g,ctrl>=125?edge-111:edge-90,22,ctrl>=125?34:14,15,ctrl>=125?view:"V",raised,
            "切换至"+view+"，按 V 切换视角，Q / E 旋转",this::toggleView);
        if(ctrl>=159){
            button(g,edge-149,22,16,15,"−",false,"缩小",()->scale(.8,px(c.x,c.y),py(c.x,c.y)));
            button(g,edge-131,22,16,15,"＋",false,"放大",()->scale(1.25,px(c.x,c.y),py(c.x,c.y)));
        }
    }

    /** Reserve the call to muster and only fit complete casualty figures ahead of it. */
    private String fitReport(String report,int room){
        if(!report.endsWith(Campaign.FIRST_CALL)||measure(report)<=room)return fit(report,room);
        String suffix="。打开军旅故事，"+Campaign.FIRST_CALL;
        int cut=reportCut(report,room-measure(suffix));
        if(cut>0)return report.substring(0,cut)+suffix;
        suffix="。"+Campaign.FIRST_CALL;
        cut=reportCut(report,room-measure(suffix));
        return cut>0?report.substring(0,cut)+suffix:fit(Campaign.FIRST_CALL,room);
    }
    private int reportCut(String s,int room){
        int at=crop(s,Math.max(0,room)).length();
        // Legacy records used a different separator. Never truncate a loss figure.
        return Math.max(Math.max(s.lastIndexOf('。',at),s.lastIndexOf('，',at)),s.lastIndexOf(" · ",at));
    }

    private String journey(Campaign.Party company) {
        if(c.residing()){
            int hours=(c.stayEnd-c.time+Campaign.PER_HOUR-1)/Campaign.PER_HOUR;
            return "在家休整，还剩 "+(hours>=24?hours/24+" 天 ":"")+hours%24+" 小时，空格结束";
        }
        if(c.naval.sailing())return c.naval.status(c);
        if (c.waitUntil > c.time) {
            int left = (c.waitUntil - c.time) * 6;
            return (c.workSite >= 0 ? "短工" : "等待") + "还剩 " + left / 60 + " 时 " + left % 60 + " 分";
        }
        if(company!=null){
            String plan=Strategy.plan(c,company);
            if(company.camp>=0&&c.career.rank>=3&&!c.domain.underArms())plan+="，可在领地簿发起强攻";
            return "随"+company.name+"，"+plan+(c.paused?"    空格继续":"    空格暂停")+"    驻足离队";
        }
        if (c.path.isEmpty()) return c.message;
        double distance = 0, x = c.x, y = c.y;
        for (int tile : c.path) {
            int u = tile % Terrain.W, v = tile / Terrain.W;
            distance += Math.hypot(u - x, v - y) / c.groundRate(chart.cell(u, v),true);
            x = u;
            y = v;
        }
        int next = c.path.get(0);
        double baseSpeed = c.marchSpeed() / c.groundRate(chart.cell(next % Terrain.W, next / Terrain.W),true);
        double hours = distance / baseSpeed;
        int nights = (int)((c.hour() + c.minute() / 60.0 + Math.ceil(hours * 10) / 10) / 24);
        String travel=(c.paused?"已暂停，":c.tracking>=0?"追踪中，":"行军中，")+"约需 "+decimal(hours)+" 小时";
        if(nights==0)return travel+"，预计当天到达";
        return travel+"，途中发粮 "+nights*c.dailyFood()+" 份，发饷 "+nights*c.wages()+" 银";
    }

    private void footer(GuiGraphics g) {
        int y = height - FOOT;
        Heraldries.wood(g,0,y,width,FOOT);
        g.fill(0,y,width,y+17,0x871b140f);
        g.fill(0, y, width, y + 1, COPPER);
        String place = here() != null ? here().name : Terrain.name(chart.cell((int)Math.round(c.x), (int)Math.round(c.y)));
        int attached=c.career.attached;
        Campaign.Party company=attached>=0&&attached<c.parties.size()&&!battle()?c.parties.get(attached):null;
        // Party paths stay on the server. The marshal's orders and timer are in the snapshot.
        String formation=company==null?"":company.camp>=0?"随军驻营":
            company.readyAt>c.time||company.destination<0?"随军待命":"随军行进";
        int stateW = Math.min(103, Math.max(61, measure(place) + 40));
        if (here() != null) {
            button(g, 4, y + 2, stateW, 14, place + "市场", true, "打开当地市场", () -> select(TRADE));
            button(g, stateW + 6, y + 2, 47, 14, here().town ? "步行入城" : "步行进村", false,
                    "到" + place + "的街道上与居民交谈", () -> send("enter"));
            stateW += 49;
        } else {
            String terrain=place+" "+(company==null?decimal(c.naval.sailing()?c.naval.pace(c):c.marchSpeed())+"格/时":formation);
            stateW=Math.max(stateW,Math.min(108,measure(terrain)));
            text(g,fit(terrain,stateW),6,y+5,GOLD);
        }
        if(c.resumeX>=0&&c.paused&&!battle()){
            int rx=c.resumeX,ry=c.resumeY;
            String target=c.resumeCompany>=0&&c.resumeCompany<c.parties.size()?
                "继续与"+c.parties.get(c.resumeCompany).name+"会合":"继续前往 "+rx+", "+ry;
            button(g,stateW+6,y+2,47,14,"续行 R",true,target,()->Net.send("resume",rx,ry));
            stateW+=49;
        }
        boolean report=!c.residing()&&c.battleNotice();
        String note=report?c.message:journey(company);
        boolean homeReceipt=tab==REALM&&court.familyReceipt()&&!report;
        if(homeReceipt)note=Council.kinArchive();
        boolean localDesk=tab==QUEST&&petition!=null&&!report;
        if(localDesk)note=petition.deskHint();
        // A previous speaker's words are not ambient dialogue. Do not replay
        // a stale aside under the new scene. A live result, journey or job
        // still has precedence, especially when the player is under arms.
        if(tab==REALM&&court.repeating(note))note="按 B 看装备与志愿    按 J 看军功与军令";
        else if(!report&&!homeReceipt&&!localDesk&&company==null&&c.path.isEmpty()&&
            !c.residing()&&!c.naval.sailing()&&c.waitUntil<=c.time&&
            (tab==PEOPLE||tab==REALM&&court.readingRegister())&&note!=null&&note.equals(c.message)&&note.contains("“"))
            note="点击查看战报";
        if (note == null || note.isBlank()) note = "左键察看，右键行军    滚轮缩放    F 定位";
        int room=width-stateW-19;
        String road=tab==MAP&&company!=null&&!report&&!battle()?c.career.roadNotice(c):"";
        if(!road.isEmpty()){
            note=road+"    "+note;
            String controls=(c.paused?"    空格继续":"    空格暂停")+(room>252?"    驻足离队":"");
            text(g,fit(road,Math.max(1,room-measure(controls)))+controls,stateW+12,y+5,LIGHT);
        }else{
            // Keep the footer to one row. Full dialogue stays on its own
            // line in the hover card and in the scrollable journal.
            String first=note.indexOf('\n')<0?note:note.substring(0,note.indexOf('\n'));
            text(g,report?fitReport(first,room):fit(first,room),stateW+12,y+5,LIGHT);
        }
        if (new Box(stateW + 10, y, width - stateW - 10, 17).has(mx, my))
            tip=localDesk?new String[]{note,"返回差事簿"}:homeReceipt?new String[]{note,"查看" + Council.kinArchive()}:report&&company!=null?new String[]{note,journey(company),"点击查看战报"}:
                "点击查看战报".equals(note)?new String[]{note}:new String[]{note,"点击查看战报"};
        actions.add(new Button(new Box(stateW + 10, y, width - stateW - 10, 17), () -> {
            if(localDesk)desk();else if(homeReceipt)familyPage(734);else select(LOG);
        }));

        y += 19;
        int x = 4;
        if(c.residing()){
            button(g,x,y,72,16,"结束休整",false,"按空格结束本次休整",()->send("pause"));
            String home="每日军饷 "+c.wages()+" 银，每日口粮 "+c.dailyFood()+" 份面包";
            text(g,fit(home,width-x-84),x+80,y+4,LIGHT);
            return;
        }
        int w = Math.min(50, (width - 165) / 4);
        boolean idle = c.paused && c.path.isEmpty() && c.waitUntil < 0 && c.tracking < 0 && c.career.attached < 0;
        button(g, x, y, w, 16, !c.paused ? "暂停" : idle ? "休整" : "继续", c.paused,
                idle ? "空格 休整 6 小时" : "空格 暂停或继续", () -> send("pause"));
        x += w + 2;
        button(g, x, y, w, 16, "驻足", false, company==null?"取消行军路线":"离开"+company.name+"并驻足", () -> send("stop"));
        x += w + 5;
        for (int s : new int[]{1, 2, 4}) {
            button(g, x, y, 23, 16, s + "x", c.speed == s, "战役速度 " + s + " 倍", () -> send("speed", s));
            x += 25;
        }
        x += 4;
        text(g, "等待", x, y + 4, GOLD);
        x += 22;
        String wait=company!=null&&!c.domain.underArms()?"离开军团并原地等待 ":"原地等待 ";
        for (int hours : new int[]{1, 6, 24}) {
            int cell = Math.min(42, (width - x - 4) / (hours == 1 ? 3 : hours == 6 ? 2 : 1));
            button(g, x, y, cell - 2, 16, hours + "时", false, wait + hours + " 小时", () -> send("wait", hours));
            x += cell;
        }
        if(width-x>=56&&!battle()){
            button(g,x,y,51,16,"演武 L",tab==SCHOOL,"试刀、弓盾、骑枪，不计战损",()->select(SCHOOL));
            x+=54;
        }
        if (width - x > 97) {
            String status = c.paused ? "已暂停" : c.path.isEmpty() ? "驻留" : "行军中";
            String pace=fit(company==null?status+"  "+decimal(c.naval.sailing()?c.naval.pace(c):c.marchSpeed())+" 格/时":
                formation+(c.paused?"（已暂停）":""),width-x-10);
            text(g,pace,x+6,y+4,LIGHT);
            int hint=x+18+measure(pace);
            if(width-hint>=118)text(g,fit(c.naval.sailing()?(followShip?"跟随船队   拖动自由查看   空格停船":"F 跟随船队   左键查看海务   空格停船"):"左键实地察看   右键行军   F 定位   滚轮缩放",width-hint-4),hint,y+4,GOLD);
        }
    }
}
