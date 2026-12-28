package cn.blockcrown;

import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.CaptionLimits;
import cn.blockcrown.sim.ChartWire;
import cn.blockcrown.sim.FieldSignals.Controls;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Commands are requests only. The integrated server owns every campaign mutation. */
public final class Net {
    // Dynamic person IDs must never be decoded as chapter or council pages.
    public static final int FORGE_PAGE=39,RECRUIT_PAGE=40;
    public static final int SOLDIER_PAGE=1_000_000;
    static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();
    // Clients interpolate party positions. Only the player's path is drawn on the chart.
    static final Gson SNAPSHOT=new GsonBuilder().disableHtmlEscaping()
        .addSerializationExclusionStrategy(new com.google.gson.ExclusionStrategy(){
            public boolean shouldSkipField(com.google.gson.FieldAttributes f){
                return f.getDeclaringClass()==Campaign.Party.class&&"path".equals(f.getName());
            }
            public boolean shouldSkipClass(Class<?> type){return false;}
        }).create();
    // v10 added field controls; v11 keeps the same encoding and lets replies
    // carry longer titles and text. Campaign saves do not carry this number.
    static final String PROTOCOL="12";
    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        BlockCrown.id("orders"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private record Request(String op, int a, int b) {}
    public record View(int mode,String json,int stayEnd){
        public Campaign campaign(){
            Campaign c=read(json);
            if(c!=null)c.stayEnd=stayEnd;
            return c;
        }
    } // 0=refresh, 1=open, 2=enter field
    // Messages 3 and 4 are transient and never included in a field report.
    public record Clash(int actorId,int kind,int ticks) {}
    public record Reply(int actorId,String name,String words) {
        void write(FriendlyByteBuf b){
            b.writeVarInt(actorId);
            b.writeUtf(name,CaptionLimits.TITLE);
            b.writeUtf(words,CaptionLimits.WORDS);
        }
        static Reply read(FriendlyByteBuf b){
            return new Reply(b.readVarInt(),b.readUtf(CaptionLimits.TITLE),b.readUtf(CaptionLimits.WORDS));
        }
        // Never split a line into competing overlays or send a second copy on
        // cancellation. A blank actor name on a walk is a keyed cancellation.
        void route(Consumer<Reply> packet,Consumer<String> chat){
            boolean cancel=actorId!=0&&name.isEmpty();
            if(CaptionLimits.fits(name,words)&&(cancel||!name.isBlank()))packet.accept(this);
            else if(!cancel)CaptionLimits.transcript(name,words,chat);
        }
    }
    /** Small read-only tactical report. No campaign JSON while the player walks or fights. */
    public record Field(int mode,String place,int colors,int allies,int enemies,int clock,
                        String unit,String order,String task,int gauge,long daylight,Controls controls) {
        public static final int SCOUT=0,WALK=1,FIELD=2,STORM=3,HOLD=4,CHAPTER=5;
        public Field(int mode,String place,int colors,int allies,int enemies,int clock,
                     String unit,String order,String task,int gauge,long daylight){
            this(mode,place,colors,allies,enemies,clock,unit,order,task,gauge,daylight,Controls.NONE);
        }
        void write(FriendlyByteBuf b){
            b.writeByte(mode);b.writeUtf(place,48);b.writeByte(colors);
            b.writeVarInt(allies);b.writeVarInt(enemies);b.writeVarInt(clock);
            b.writeUtf(unit,24);b.writeUtf(order,24);b.writeUtf(task,100);
            b.writeByte(gauge);b.writeVarLong(daylight);b.writeVarInt(controls.bits());
        }
        static Field read(FriendlyByteBuf b){
            return new Field(b.readUnsignedByte(),b.readUtf(48),b.readByte(),b.readVarInt(),
                b.readVarInt(),b.readVarInt(),b.readUtf(24),b.readUtf(24),b.readUtf(100),
                b.readByte(),b.readVarLong(),new Controls(b.readVarInt()));
        }
    }
    static void register() {
        CHANNEL.messageBuilder(Request.class, 0, NetworkDirection.PLAY_TO_SERVER)
            .encoder((r, b) -> { b.writeUtf(r.op, 24); b.writeInt(r.a); b.writeInt(r.b); })
            .decoder(b -> new Request(b.readUtf(24), b.readInt(), b.readInt()))
            .consumerMainThread((r, c) -> {
                ServerPlayer p = c.get().getSender();
                if (p != null) CampaignServer.command(p, r.op, r.a, r.b);
            }).add();
        CHANNEL.messageBuilder(View.class, 1, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((v, b) -> { b.writeVarInt(v.mode); b.writeVarInt(v.stayEnd); b.writeByteArray(ChartWire.pack(v.json)); })
            .decoder(b -> {
                int mode=b.readVarInt(),until=b.readVarInt();
                return new View(mode,ChartWire.unpack(b.readByteArray(ChartWire.PACKET_LIMIT)),until);
            })
            .consumerMainThread((v, c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientEvents.view(v))).add();
        CHANNEL.messageBuilder(Field.class, 2, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(Field::write)
            .decoder(Field::read)
            .consumerMainThread((v,ctx)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientEvents.field(v))).add();
        CHANNEL.messageBuilder(Reply.class,3,NetworkDirection.PLAY_TO_CLIENT)
            .encoder(Reply::write)
            .decoder(Reply::read)
            .consumerMainThread((r,ctx)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientEvents.reply(r))).add();
        CHANNEL.messageBuilder(Clash.class,4,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((r,b)->{b.writeVarInt(r.actorId);b.writeByte(r.kind);b.writeByte(r.ticks);})
            .decoder(b->new Clash(b.readVarInt(),b.readUnsignedByte(),b.readUnsignedByte()))
            .consumerMainThread((r,ctx)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientEvents.clash(r))).add();
    }
    public static void send(String op, int a, int b) { CHANNEL.sendToServer(new Request(op, a, b)); }
    static void field(ServerPlayer p,Field f){CHANNEL.send(PacketDistributor.PLAYER.with(()->p),f);}
    static void clash(ServerPlayer p,int actor,int kind,int ticks){
        CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new Clash(actor,kind,ticks));
    }
    private static void deliver(ServerPlayer p,Reply line){
        line.route(r->CHANNEL.send(PacketDistributor.PLAYER.with(()->p),r),
            text->p.displayClientMessage(Component.literal(text),false));
    }
    static void caption(ServerPlayer p,String title,String words){
        deliver(p,new Reply(0,title,words));
    }
    static void reply(ServerPlayer p,Soldier who,String name,String words){
        String title=net.minecraft.ChatFormatting.stripFormatting(name);
        if(title==null||title.isBlank()||words.isBlank())return;
        deliver(p,new Reply(who.getId(),title,words));
    }
    /** An empty signature recalls only this actor's previous line on a walk. */
    static void interruptReply(ServerPlayer p,Soldier who,String words){
        deliver(p,new Reply(who.getId(),"",words));
    }
    static void sendView(ServerPlayer p, Campaign c, int mode) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new View(mode,c==null?"":SNAPSHOT.toJson(c),c==null?0:c.stayEnd));
    }
    public static Campaign read(String json) { return JSON.fromJson(json, Campaign.class); }
}
