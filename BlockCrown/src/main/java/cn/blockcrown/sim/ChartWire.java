package cn.blockcrown.sim;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Server-to-client map snapshot. The first four bytes give the exact UTF-8 size
 * after inflation, or zero for a short literal. Saves keep their original JSON.
 * The client checks both bounds before allocating. It never inflates a partial
 * packet into a valid-looking campaign with default records.
 */
public final class ChartWire {
    private ChartWire(){}
    static final int LIMIT=768*1024;
    public static final int PACKET_LIMIT=LIMIT+4;
    public static byte[] pack(String text){
        byte[] raw=text.getBytes(StandardCharsets.UTF_8);
        if(raw.length>LIMIT)throw new IllegalArgumentException("Campaign view exceeds limit");
        byte[] packet=new byte[raw.length+4];
        if(raw.length>1024){
            Deflater zip=new Deflater(Deflater.BEST_SPEED);
            try{
                zip.setInput(raw);zip.finish();
                int size=zip.deflate(packet,4,raw.length);
                if(zip.finished()&&size<raw.length){
                    ByteBuffer.wrap(packet).putInt(raw.length);
                    return Arrays.copyOf(packet,size+4);
                }
            }finally{zip.end();}
        }
        System.arraycopy(raw,0,packet,4,raw.length);
        return packet;
    }
    public static String unpack(byte[] packet){
        if(packet.length<4||packet.length>PACKET_LIMIT)
            throw new IllegalArgumentException("Invalid map packet size");
        ByteBuffer bytes=ByteBuffer.wrap(packet);
        int size=bytes.getInt();
        if(size<0||size>LIMIT)throw new IllegalArgumentException("Invalid map length");
        try{
            if(size>0){
                Inflater zip=new Inflater();
                try{
                    zip.setInput(packet,4,packet.length-4);
                    byte[] data=new byte[size];
                    int written=zip.inflate(data);
                    if(written!=size||!zip.finished()||zip.getRemaining()!=0)
                        throw new IllegalArgumentException("Map packet length mismatch");
                    bytes=ByteBuffer.wrap(data);
                }finally{zip.end();}
            }
            return StandardCharsets.UTF_8.newDecoder().decode(bytes).toString();
        }catch(DataFormatException|CharacterCodingException ex){
            throw new IllegalArgumentException("Invalid map snapshot",ex);
        }
    }
}
