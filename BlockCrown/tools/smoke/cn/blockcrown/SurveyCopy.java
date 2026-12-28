package cn.blockcrown;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Exact expected strings for controls with no public action/title model.
 * No matching by fragments, neighbouring controls, or text taken from the screen.
 * The launcher may pin the checkout via -Dblockcrown.signedRoot=... for release runs.
 */
final class SurveyCopy {
    private SurveyCopy(){}
    private record Key(String owner,String original){}
    private record Revision(Key key,String line){}
    private static final Pattern STAMP=Pattern.compile("审定\\|([A-Z][0-9]+)\\|([1-9][0-9]*)\\|[a-f0-9]{10}");
    private record Edition(Map<Integer,Revision> slots,Map<Key,Set<String>> changes){}
    private static final class Book {
        static final Edition data=load();
    }
    static String text(String owner,String original){
        var choices=Book.data.changes().get(new Key(owner,original));
        if(choices==null)return original;
        if(choices.size()!=1)throw new AssertionError("ambiguous signed label "+owner+" / "+original);
        return choices.iterator().next();
    }
    // Some numbers and phrases appear verbatim in different events. In those
    // cases identify both the occurrence and the expected original script.
    static String text(int number,String owner,String original){
        Revision r=Book.data.slots().get(number);
        if(r==null)return original;
        require(r.key().equals(new Key(owner,original)),"different script at "+number);
        return r.line();
    }
    private static void require(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
    }
    private static boolean checkout(Path path){
        return Files.isRegularFile(path.resolve("tools/smoke/cn/blockcrown/Survey.java"))
            &&Files.isRegularFile(path.resolve("src/main/java/cn/blockcrown/BlockCrown.java"));
    }
    private static Path root(String explicit)throws IOException{
        var path=Path.of(explicit==null?"":explicit).toRealPath();
        if(explicit==null)while(path!=null&&!checkout(path))path=path.getParent();
        require(path!=null&&checkout(path),"set blockcrown.signedRoot to the source checkout");
        return path;
    }
    private static List<String> read(Path root,Path file)throws IOException{
        Path real=file.toRealPath();
        require(real.startsWith(root),"script index outside the project");
        var lines=Files.readAllLines(real);
        if(!lines.isEmpty()&&lines.get(0).startsWith("\ufeff"))lines.set(0,lines.get(0).substring(1));
        return lines;
    }
    private static Map<String,String> receipt(String volume,List<String> rows){
        var revised=new HashMap<String,String>();
        int size=0;
        for(String row:rows){
            String s=row.strip();
            if(s.isEmpty()||s.startsWith("~~~")||s.startsWith("```"))continue;
            require(size==0,"text after approval "+volume);
            var mark=STAMP.matcher(s);
            if(mark.matches()){
                require(volume.equals(mark.group(1)),"different volume "+volume);
                size=Integer.parseInt(mark.group(2));
            }else if(!s.startsWith("注|")){
                int sep=s.indexOf('|');
                require(sep>0&&s.substring(0,sep).matches("[1-9][0-9]*")&&
                    revised.put(s.substring(0,sep),s.substring(sep+1).strip())==null,"bad receipt "+volume);
            }
        }
        require(size>0&&size>=revised.size(),"no matching approval "+volume);
        return revised;
    }
    private static Edition load(){
        try{
            String explicit=System.getProperty("blockcrown.signedRoot");
            Path base=root(explicit),folder=base.resolve("design/agy/36"),index=folder.resolve("改稿.tsv");
            if(explicit==null&&Files.notExists(index))return new Edition(Map.of(),Map.of());
            var input=read(base,index);
            require(!input.isEmpty()&&input.get(0).equals("卷\t稿号\t文件\t位置\t原句\t定稿"),"invalid revision index");
            var receipts=new HashMap<String,Map<String,String>>();
            var copy=new HashMap<Key,Set<String>>();
            var slots=new HashMap<Integer,Revision>();
            for(int i=1;i<input.size();i++){
                String[] r=input.get(i).split("\t",-1);
                require(r.length==6&&r[0].matches("[A-Z][0-9]+")&&r[1].matches("[1-9][0-9]*")
                    &&!r[2].isBlank()&&!r[3].isBlank()&&!r[4].isBlank()&&!r[5].isBlank()&&!r[4].equals(r[5]),
                    "invalid revision at row "+(i+1));
                if(!receipts.containsKey(r[0]))
                    receipts.put(r[0],receipt(r[0],read(base,folder.resolve("逐卷").resolve(r[0]+".txt"))));
                String signed=receipts.get(r[0]).get(r[1]);
                String prefix=r[4].substring(0,r[4].length()-r[4].stripLeading().length());
                String suffix=r[4].substring(r[4].stripTrailing().length());
                require(signed!=null&&r[5].equals(prefix+signed+suffix),"edition mismatch at "+r[0]+"/"+r[1]);
                var change=new Revision(new Key(r[2],r[4].translateEscapes()),r[5].translateEscapes());
                require(slots.put(Integer.valueOf(r[1]),change)==null,"duplicate revision "+r[1]);
                copy.computeIfAbsent(change.key(),k->new HashSet<>()).add(change.line());
            }
            return new Edition(slots,copy);
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    /** Standalone preflight, no client or world required. */
    public static void main(String[] args){
        long conflicts=Book.data.changes().values().stream().filter(items->items.size()>1).count();
        System.out.println("SURVEY_COPY_OK rows="+Book.data.slots().size()+" keys="+Book.data.changes().size()+" multi="+conflicts);
    }
}
