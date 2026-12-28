package cn.blockcrown;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Refresh only occupied distant cells of the active road. At distance two
 * only the named chunk entity-ticks. A missed cleanup expires in three seconds. */
final class TrailTickets {
    private static final TicketType<Integer> ROAD=TicketType.create("blockcrown_trail",Integer::compare,60);
    private final ServerLevel level;
    private final int owner;
    private final Set<ChunkPos> live=new HashSet<>(),wanted=new HashSet<>();
    private ChunkPos centre;
    TrailTickets(ServerPlayer p,ServerLevel level){this.level=level;owner=p.getId();}
    void begin(ServerPlayer player){centre=player.chunkPosition();wanted.clear();}
    void keep(Vec3 p){
        var pos=new ChunkPos(((int)Math.floor(p.x))>>4,((int)Math.floor(p.z))>>4);
        if(centre.getChessboardDistance(pos)>2&&wanted.size()<24)wanted.add(pos);
    }
    void refresh(){
        var chunks=level.getChunkSource();
        for(var pos:live)if(!wanted.contains(pos))chunks.removeRegionTicket(ROAD,pos,2,owner);
        for(var pos:wanted)chunks.addRegionTicket(ROAD,pos,2,owner);
        live.clear();live.addAll(wanted);
    }
    void clear(){wanted.clear();refresh();}
}
