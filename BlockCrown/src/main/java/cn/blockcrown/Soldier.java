package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.ComradeLook;
import cn.blockcrown.sim.Exchange;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Raid;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.ServiceMarks;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Visage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import cn.blockcrown.sim.TroopKit;
import cn.blockcrown.sim.Audience;
import net.minecraft.world.level.Level;

public final class Soldier extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> STOOL =
        SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FRIEND =
        SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> OCCUPATION =
        SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> KIT =
        SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FACE =
        SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> ACTION =
        SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> VISAGE =
        SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.INT);
    Archery archery;
    Bladeplay.Hand hand;
    int role,nextStrike,file,repath,drawnAt,stage;
    int rosterId,experience,victories,drill;
    int motionStart=-100,impactAt=-1,combo,runThrough=-1;
    LivingEntity marked,opponent;
    int engaged,wheelUntil;
    net.minecraft.world.phys.Vec3 flank;
    net.minecraft.world.phys.Vec3 strikeLine,exit;
    /** Only a change of action goes over the wire. A toggle allows consecutive identical cuts. */
    // Direction rides on the high bit of the action byte. No extra per-tick packets.
    void stepAside(int side){motion(Motion.STEP|(side<0?128:0));}
    private int lastSide=1;
    public int stepSide(){return lastSide;}
    private int lastAction,previous,previousAge,shieldImpact=-1000,raised,priorLift;
    public int previousGesture(){return previous;}
    public int previousGestureAge(){return previousAge;}
    public int shieldImpactAge(){return tickCount-shieldImpact;}
    public float guardLift(float partial){
        return (priorLift+(raised-priorLift)*net.minecraft.util.Mth.clamp(partial,0,1))*.2f;
    }
    private Exchange.Impact incoming=Exchange.UNKNOWN;
    public Exchange.Impact incoming(){return incoming;}
    @Override public void handleDamageEvent(DamageSource cause){
        super.handleDamageEvent(cause);
        if(!level().isClientSide)return;
        // Use the same damage packet as vanilla. Cache numbers only: a
        // projectile may already be discarded by the first rendered frame.
        var direct=cause.getDirectEntity();
        boolean ranged=direct instanceof net.minecraft.world.entity.projectile.Projectile
            ||cause.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE);
        if(ranged&&direct!=null){
            var v=direct.getDeltaMovement();
            if(v.horizontalDistanceSqr()>.0001){
                incoming=Exchange.direction(-v.x,-v.z,yBodyRot,true);
                return;
            }
        }
        var source=cause.getSourcePosition();
        if(cause.getEntity()!=null&&(ranged||source==null))source=cause.getEntity().position();
        incoming=source==null?Exchange.UNKNOWN:
            Exchange.direction(source.x-getX(),source.z-getZ(),yBodyRot,ranged);
    }
    @Override public void handleEntityEvent(byte status){
        if(status==29)shieldImpact=tickCount;
        super.handleEntityEvent(status);
    }
    @Override public void tick(){
        super.tick();
        if(level().isClientSide){
            boolean using=isUsingItem()&&(getUsedItemHand()==net.minecraft.world.InteractionHand.OFF_HAND
                ||getUseItem().is(net.minecraft.world.item.Items.BOW));
            if(tickCount==1&&using)raised=5;
            priorLift=raised;
            raised=using?Math.min(5,raised+1):Math.max(0,raised-1);
            if(isPassenger()&&isNoAi()&&isNoGravity()&&unitClass()==3&&(occupation()==5||occupation()==0)&&
                    getVehicle() instanceof net.minecraft.world.entity.animal.horse.Horse horse&&
                    horse.isNoAi()&&horse.isNoGravity()&&horse.getFirstPassenger()==this){
                // Vanilla skips body turns on a stationary mob carrying a mob.
                // A projected column sends its heading but never takes a
                // walking step to drive the rider's torso round on this client.
                float heading=net.minecraft.util.Mth.approachDegrees(horse.yBodyRot,horse.getYRot(),15);
                horse.setYBodyRot(heading);
                setYBodyRot(heading);
            }
        }
    }
    void motion(int code){
        entityData.set(ACTION,Motion.stamp(entityData.get(ACTION),level().getGameTime(),code));
    }
    void voice(int code){
        entityData.set(ACTION,Motion.voicedStamp(entityData.get(ACTION),level().getGameTime(),code));
    }
    public boolean voicedGesture(){return Motion.voiced(entityData.get(ACTION));}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(FACE.equals(key)){
            float prev=worldYouth;
            worldYouth=((entityData.get(FACE)>>>8)&7)/7f;
            if(prev!=worldYouth)refreshDimensions();
        }
        if(ACTION.equals(key)){
            // A fresh client copy receives the last action even after it has ended.
            // Live actions begin on receipt and the server keeps its own contact timing.
            int offset=level().isClientSide&&tickCount<=1
                ?Motion.elapsedOnAttach(entityData.get(ACTION),level().getGameTime()):0;
            int age=tickCount-motionStart;
            previous=age>=0&&age<Motion.duration(lastAction)?lastAction:Motion.CALM;
            previousAge=previous==Motion.CALM?0:age;
            lastAction=gesture();
            if(lastAction==Motion.STEP)lastSide=(entityData.get(ACTION)&128)!=0?-1:1;
            motionStart=tickCount-offset;
        }
    }
    public int gesture(){return entityData.get(ACTION).intValue()&127;}
    public float gestureTime(float age){return Math.max(0,age-motionStart);}
    boolean auxiliary,parapet,inside,watchman;
    cn.blockcrown.sim.LanceRun lance;
    net.minecraft.world.phys.Vec3 station,lastAt;
    double lane;
    Soldier(EntityType<? extends Soldier> type, Level level) { super(type,level); }
    static AttributeSupplier.Builder stats() {
        return Mob.createMobAttributes().add(Attributes.ATTACK_DAMAGE,3)
            .add(Attributes.FOLLOW_RANGE,60).add(Attributes.MOVEMENT_SPEED,.27);
    }
    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(STOOL,false);
        entityData.define(FRIEND, false);
        entityData.define(OCCUPATION, 0);
        entityData.define(KIT,0);
        entityData.define(FACE,0);
        entityData.define(ACTION,0L);
        entityData.define(VISAGE,0);
    }
    @Override protected void registerGoals() { goalSelector.addGoal(0,new FloatGoal(this)); }
    /** The actor's position remains at ground level. A seat needs no extra mount. */
    public void seated(boolean value){entityData.set(STOOL,value);}
    public boolean seated(){return entityData.get(STOOL);}
    void friendly(boolean value) { entityData.set(FRIEND,value); }
    public boolean friendly() { return entityData.get(FRIEND); }
    void occupation(int page) {
        // Household dress, a street trade and an envoy pose are exclusive.
        // Reassigning a speaker must never reinterpret the old uniform.
        if(page!=occupation())entityData.set(KIT,ServiceMarks.apply(entityData.get(KIT)&~(15<<11),0));
        entityData.set(OCCUPATION,page);
    }
    public int occupation() { return entityData.get(OCCUPATION); }
    void uniform(int role,int side,boolean captain) {
        this.role=role;
        identity(Math.floorMod(getUUID().hashCode(),8));
        entityData.set(KIT,(role&7)|((side+1)<<3)|(captain?128:0));
    }
    // A change of ruler affects the town guard, never the face, trade or
    // current animation of an existing actor.
    void livery(int side){
        if(side==side())return;
        entityData.set(KIT,(entityData.get(KIT)&~(15<<3))|((side+1)<<3));
        if(getOffhandItem().is(Items.SHIELD))setItemSlot(EquipmentSlot.OFFHAND,Armoury.shield(side));
    }
    void identity(int face){
        // The gap is reserved for auxiliary portrait clocks, not a skin bank.
        entityData.set(FACE,isHousehold(face)?face:Math.max(0,Math.min(31,face)));
        if(face>=8)entityData.set(VISAGE,0);
    }
    public int face(){return entityData.get(FACE)&63;}
    // FACE keeps the existing 0..55 visual id in the low six bits. Only
    // civilian household members use the next two bits for the stable
    // family slot and three more for years to adult height (9..16).
    public int youngId(){return ((entityData.get(FACE)>>>6)&3)-1;}
    private float worldYouth;
    @Override public EntityDimensions getDimensions(Pose pose){
        EntityDimensions base=super.getDimensions(pose);
        return worldYouth==0?base:base.scale(1-.205f*worldYouth,1-.235f*worldYouth);
    }
    public static final int HOUSE_FACE=48,HOUSE_COUNT=8;
    public static boolean isHousehold(int face){return face>=HOUSE_FACE&&face<HOUSE_FACE+HOUSE_COUNT;}
    public int houseId(){int n=face();return isHousehold(n)?n-HOUSE_FACE:-1;}
    // Existing KIT bits 0..10 retain the same meaning. No extra synchronised
    // field on every unit and no additional packets during an animation.
    public int houseStyle(){return houseId()>=0?(entityData.get(KIT)>>>11)&15:0;}
    private boolean artisan(){return occupation()==4&&face()<8&&!captain()&&unitClass()==0;}
    /** Zero in KIT keeps the original unassigned apron. Only a worker may
     * use the six trade values; the watch and a named visitor always win. */
    public int craft(){
        if(!artisan())return -1;
        int code=entityData.get(KIT)>>>11&15;
        return code>0&&code<=6?code-1:-1;
    }
    void craft(int product){
        if(!artisan())return;
        int value=product>=0&&product<6?product+1:0;
        entityData.set(KIT,entityData.get(KIT)&~(15<<11)|value<<11);
    }
    public int houseDress(){return houseStyle()&3;}
    public static int houseStyle(Campaign c,int id){
        int dress=c.household.outfit(c,id)&3;
        return dress|(c.household.married(id)?4:0)|(dress==1&&c.household.redThread(c)?8:0);
    }
    /** The street and the detached conversation actor must agree on tone.
     * An anxious question keeps the same quiet delivery as a statement. */
    public static int speechMotion(int houseId,String words){
        return houseId>=0&&cn.blockcrown.sim.Household.serious(houseId,words)?Motion.COMFORT:speechMotion(words);
    }
    public static int speechMotion(String words){
        if(words==null||words.isBlank())return Motion.CALM;
        if(TroopKit.mourningLine(words)||Audience.solemnRecall(words))return Motion.COMFORT;
        if(words.contains("战死")||words.contains("死在")||words.contains("病死")||words.contains("阵亡")||
           words.contains("没回来")||words.contains("抱歉")||words.contains("对不起")||words.contains("伤着")||
           words.contains("受伤")||words.contains("伤员")||words.contains("我怕")||words.contains("别怕")||
           words.indexOf('血')>=0)return Motion.COMFORT;
        return words.indexOf('？')>=0?Motion.PONDER:Motion.GREET;
    }
    private static Item handTool(int id){
        return switch(id){
            case 0->Items.FEATHER;
            case 2->Items.LANTERN;
            case 3->Items.IRON_SWORD;
            case 4->Items.BOWL;
            case 5->Items.PAPER;
            case 6->Items.WOODEN_SHOVEL;
            case 7->Items.GOAT_HORN;
            default->Items.AIR;
        };
    }
    void household(int id,int side,int style){
        if(id<0||id>=HOUSE_COUNT)return;
        uniform(0,side,false);occupation(6);friendly(true);
        identity(HOUSE_FACE+id);
        entityData.set(KIT,entityData.get(KIT)|((style&15)<<11));
        setLeftHanded(false);
        Item prop=(style&1)==0?handTool(id):Items.AIR;
        setItemSlot(EquipmentSlot.MAINHAND,prop==Items.AIR?ItemStack.EMPTY:new ItemStack(prop));
        setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
    }
    public void previewHousehold(int id,int side,int style){
        if(!localPreview())return;
        household(id,side,style);
    }
    /** Detached client models can use the same clothes and action tracks as roadside speakers. */
    private boolean localPreview(){return level().isClientSide&&getId()<0&&!isAddedToWorld();}
    public void previewIdentity(int face,int side){
        if(isHousehold(face)){previewHousehold(face-HOUSE_FACE,side,0);return;}
        if(!localPreview()||face<8||face>31)return;
        boolean noble=face<24;
        friendly(side>=0);
        occupation(noble?5:6);
        uniform(noble?3:0,side,noble);
        identity(face);
    }
    public void previewComrade(Campaign c,int id){
        if(!localPreview()||id<0||id>=ComradeLook.COUNT)return;
        setNoAi(true);friendly(true);occupation(0);
        uniform(ComradeLook.role(c,id),c.gear.color,false);
        issue(ComradeLook.equipped(c,id));
        comrade(c.seed,id);
        previewMarks(c,null);
        setCustomName(null);setCustomNameVisible(false);
        setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
    }
    public static int inspectionSide(Campaign c,cn.blockcrown.sim.Roster.Man m){
        return m!=null&&m.status==cn.blockcrown.sim.Roster.POSTED&&m.post>=0&&m.post<c.sites.size()?
            c.sites.get(m.post).faction:c.gear.color;
    }
    /** The inspection model shares its formation, kit, head and held
     * items with a deployed unit. It is never added to the level. */
    public void inspection(Campaign c,cn.blockcrown.sim.Roster.Man entry,int arm,boolean kit){
        if(!localPreview()||arm<0||arm>3)return;
        setNoAi(true);friendly(true);occupation(0);
        uniform(arm,inspectionSide(c,entry),false);issue(kit);
        if(entry!=null){
            if(entry.member>=0)comrade(c.seed,entry.member);
            else{identity(entry.face(c));visage(entry.visage(c));}
            previewMarks(c,entry);
        }else{
            identity(Terrain.hash(c.seed,11,arm)%8);
            visage(Visage.soldier(c.seed,11,arm,0));
        }
        setCustomName(null);setCustomNameVisible(false);
        arms(arm,kit,false,true);
    }
    static Item blade(int arm,boolean kit){
        if(arm==3)return Armoury.LANCE.get();
        if(arm==1)return Items.IRON_SWORD;
        return kit?Items.STONE_SWORD:Items.WOODEN_SWORD;
    }
    /** Normal strike, before armour, effects and blocks. Archers draw a sidearm. */
    public static double armedAttack(int arm,boolean kit){
        return TroopKit.footAttack(arm)+((SwordItem)blade(arm,kit)).getDamage();
    }
    void arms(int arm,boolean kit,boolean teacher,boolean ally){
        var item=arm==2?Items.BOW:teacher&&arm!=3?Items.WOODEN_SWORD:blade(arm,kit);
        setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(item));
        setItemSlot(EquipmentSlot.OFFHAND,arm==1||arm==0&&ally?Armoury.shield(side()):ItemStack.EMPTY);
    }
    void envoy(Campaign c,boolean second){
        friendly(true);occupation(5);uniform(0,c.compact.decrees.effective(second?3:1),false);
        identity(second?6:3);visage(Visage.preset(second?18:27));
        // The delegate's mood is a fact of this encounter. Reuse the
        // occupation slot, rather than guessing it from a translated line.
        entityData.set(KIT,entityData.get(KIT)&~(15<<11)|(1+c.stories.tasks.posture())<<11);
        setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
    }
    public int envoyPosture(){
        if(occupation()!=5||captain()||face()>=8||unitClass()!=0)return -1;
        int value=(entityData.get(KIT)>>>11)&15;
        return value>=1&&value<=3?value-1:-1;
    }
    public void previewEnvoy(Campaign c,boolean second){
        if(localPreview()){setNoAi(true);envoy(c,second);}
    }
    public static final int KIN_PREVIEW=-16530;
    // This is a detached portrait property. Never put it in the entity
    // data manager, collision box, save or network equipment signature.
    private float kinYouth;
    public float kinYouth(){return worldYouth>0?worldYouth:kinYouth;}
    public boolean kinPreview(){
        return (getId()==KIN_PREVIEW||getId()==KIN_PREVIEW-1)&&localPreview();
    }
    /** A member of the household is an individual, never the generic
     * noble, soldier or industrial worker whose clothes the sitter wears. */
    public void previewKin(cn.blockcrown.sim.KinPortrait who,boolean court){
        if(!kinPreview()||who==null||getId()!=KIN_PREVIEW-who.index())return;
        kinYouth=who.youth();
        dressRelative(who,court);
    }
    void relative(cn.blockcrown.sim.KinPortrait who){
        if(level().isClientSide||who==null||who.index()<0||who.index()>1||who.age()<9)return;
        dressRelative(who,false);
        entityData.set(FACE,who.face()|((who.index()+1)<<6)|(Math.max(0,16-who.age())<<8));
        setCustomName(Component.literal(who.name()).withStyle(net.minecraft.ChatFormatting.GOLD));
        setCustomNameVisible(true);
    }
    private void dressRelative(cn.blockcrown.sim.KinPortrait who,boolean court){
        int craft=who.craft();
        friendly(true);
        uniform(craft==2?3:0,who.side(),false);
        occupation(court?5:craft==3?4:6);
        if(!court&&craft==3)craft(2);
        identity(who.face());
        visage(who.features());
        setLeftHanded(false);
        Item item=who.youth()>0?Items.AIR:court?Items.PAPER:craft==1?Items.FEATHER:craft==2?Items.LEAD:Items.AIR;
        setItemSlot(EquipmentSlot.MAINHAND,item==Items.AIR?ItemStack.EMPTY:new ItemStack(item));
        setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
    }
    public void previewGesture(int action,int elapsedTicks){
        if(!localPreview()||face()<8&&comrade()<0&&getId()!=-16500&&getId()!=-16501&&!kinPreview())return;
        if(gesture()!=action)motion(action);
        motionStart=tickCount-Math.max(0,elapsedTicks);
    }
    public int visage(){return face()>=8?0:entityData.get(VISAGE);}
    public void visage(int code){if(Visage.valid(code))entityData.set(VISAGE,face()>=8?0:code);}
    // KIT bits 9..10 have four states: ordinary, then the three roll entries.
    // The id travels with the uniform without any new packet or per-tick data.
    public int comrade(){return ((entityData.get(KIT)>>>9)&3)-1;}
    public int serviceMarks(){return ServiceMarks.read(entityData.get(KIT));}
    private void marks(Campaign c,Roster.Man man){
        entityData.set(KIT,ServiceMarks.apply(entityData.get(KIT),ServiceMarks.design(c,man,unitClass())));
    }
    /** Refresh the detached figure on a new ledger snapshot without
     * resetting its current gesture, appearance or outfit. */
    public void previewMarks(Campaign c,Roster.Man man){
        if(!localPreview()||occupation()!=0||captain())return;
        if(man==null&&comrade()>=0)man=c.roster.get(c,comrade()+1);
        marks(c,man);
    }
    private void comrade(long seed,int id){
        entityData.set(KIT,(entityData.get(KIT)&~(3<<9))|((id+1)<<9));
        identity(ComradeLook.face(seed,id));
        visage(ComradeLook.visage(seed,id));
    }
    void roster(Campaign c,ComradeLook.Slot slot){
        int id=slot.member();
        rosterId=slot.number();
        var entry=c.roster.get(c,rosterId);
        if(entry!=null){
            experience=entry.fights;drill=cn.blockcrown.sim.Discipline.code(entry);
            issue(entry.issued(c));marks(c,entry);
        }
        else issue(c.company.uses(slot.role()));
        if(id<0){
            if(entry==null){enlisted(c.seed,null,slot.number(),0);return;}
            identity(entry.face(c));visage(entry.visage(c));
            setCustomName(Component.literal("§b"+entry.name+"§7（"+Campaign.UNITS[slot.role()]+"）"));
            setCustomNameVisible(false);
            return;
        }
        comrade(c.seed,id);
        setCustomName(Component.literal("§b"+ComradeLook.name(id)+"§7（"+Campaign.UNITS[slot.role()]+"）"));
        setCustomNameVisible(true);
    }
    /** Roster slots survive a transition between the road and battle. Entity UUIDs do not. */
    void enlisted(long seed,Campaign.Party company,int seat,int file){
        int key=company==null?-1:company.hero>=0?company.hero:java.util.Objects.hashCode(company.name);
        // Small bands have a head count but no roster. Their scout on the road may fight as infantry.
        boolean band=company!=null&&company.hero<0;
        int section=band?0:role,number=band?file+1:seat;
        boolean outlaw=band&&company.kind==1&&company.faction==-1&&!company.expedition&&file>=0;
        identity(outlaw?Raid.outlawFace(seed,key,file):Terrain.hash(seed,key,section*256+number)%8);
        visage(Visage.soldier(seed,key,section,number));
    }
    public int unitClass(){return entityData.get(KIT)&7;}
    public int side(){return ((entityData.get(KIT)>>3)&15)-1;}
    void issue(boolean upgraded){entityData.set(KIT,(entityData.get(KIT)&~256)|(upgraded?256:0));}
    public boolean equipped(){return (entityData.get(KIT)&256)!=0;}
    public boolean captain(){return (entityData.get(KIT)&128)!=0;}
    // The humanoid mesh sits at the player's saddle height. Lower the rider on
    // both logical sides so the head, attack origin and hitbox move together.
    @Override public double getMyRidingOffset(){
        return getVehicle() instanceof net.minecraft.world.entity.animal.horse.AbstractHorse?-.35:super.getMyRidingOffset();
    }
    @Override public boolean isPushable(){return !isNoAi()&&super.isPushable();}
    @Override public boolean removeWhenFarAway(double distance) { return false; }
}
