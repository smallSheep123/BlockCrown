package cn.blockcrown.sim;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Optional signed revisions layered over independently read original manuscripts.
 * Match Java runtime strings (including spaces and decoded escapes). Neither the
 * current game tables nor a private editorial workspace supply expected text. */
final class SignedEdition {
    record Change(int id,String tag,String original,String text){}
    private final Map<String,List<Change>> changes=new HashMap<>();
    private final Set<Integer> used=new HashSet<>(),ids=new HashSet<>();
    private final Set<String> owners;
    private final Path source;
    private Map<String,String> originals;
    private static final Pattern SLOT=Pattern.compile("\\\\.|\\{[^{}]*}|%[\\w.$]+|§.|\\d+(?:\\.\\d+)?",Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern MARK=Pattern.compile("审定\\|([A-Z][0-9]+)\\|([1-9][0-9]*)\\|[a-f0-9]{10}");
    private SignedEdition(Path index,String[] scope){
        owners=Set.of(scope);
        source=index.resolveSibling("../../claude/人物对白_定稿.tsv").normalize();
    }
    private static void check(boolean valid,String message){
        if(!valid)throw new AssertionError(message);
    }
    private static String plain(String line){
        return line.startsWith("\ufeff")?line.substring(1):line;
    }
    private static Map<String,String> signed(Path file,String volume)throws IOException{
        var words=new HashMap<String,String>();
        int count=0;
        for(String line:Files.readAllLines(file)){
            String body=plain(line).strip();
            if(body.isEmpty()||body.startsWith("~~~")||body.startsWith("```"))continue;
            check(count==0,"extra text after approval "+volume);
            var stamp=MARK.matcher(body);
            if(stamp.matches()){
                check(volume.equals(stamp.group(1)),"wrong approval "+volume);
                count=Integer.parseInt(stamp.group(2));
            }else if(!body.startsWith("注|")){
                int cut=body.indexOf('|');
                check(cut>0&&body.substring(0,cut).matches("[1-9][0-9]*")&&
                    words.put(body.substring(0,cut),body.substring(cut+1).strip())==null,"bad receipt "+volume);
            }
        }
        check(count>0&&count>=words.size(),"unsigned or truncated receipt "+volume);
        return words;
    }
    private static List<String> slots(String text){
        return SLOT.matcher(text).results().map(m->m.group()).sorted().toList();
    }
    /** sim_test.py may have been run from outside the checkout. */
    static SignedEdition read(String... owners){
        Path design=Path.of("design");
        if(Files.isDirectory(design.resolve("claude")))return read(design,owners);
        try{
            Path classes=Path.of(SignedEdition.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            for(Path p=classes;p!=null;p=p.getParent())
                if(Files.isDirectory(p.resolve("design/claude")))return read(p.resolve("design"),owners);
        }catch(URISyntaxException e){throw new AssertionError(e);}
        throw new AssertionError("Cannot locate design/claude; specify the original manuscript path");
    }
    /** Pass either an old manual under design/ or the public revision TSV. */
    static SignedEdition read(Path manuscript,String... owners){
        Path index=manuscript.toAbsolutePath().normalize();
        if(!index.endsWith("改稿.tsv")){
            while(index!=null&&!index.endsWith("design"))index=index.getParent();
            if(index==null)throw new AssertionError("No design directory for "+manuscript);
            index=index.resolve("agy/36/改稿.tsv");
        }
        var result=new SignedEdition(index,owners);
        try{
            if(!Files.notExists(index))result.load(index);
        }catch(IOException e){throw new UncheckedIOException(e);}
        return result;
    }
    private void load(Path index)throws IOException{
        var lines=Files.readAllLines(index);
        check(!lines.isEmpty()&&plain(lines.get(0)).equals("卷\t稿号\t文件\t位置\t原句\t定稿"),"bad revision header "+index);
        var receipts=new HashMap<String,Map<String,String>>();
        for(int i=1;i<lines.size();i++){
            String[] row=lines.get(i).split("\t",-1);
            check(row.length==6&&row[0].matches("[A-Z][0-9]+")&&row[1].matches("[1-9][0-9]*")&&
                  ids.add(Integer.parseInt(row[1])),"invalid or repeated revision at "+(i+1));
            if(!owners.isEmpty()&&!owners.contains(row[2]))continue;
            String code=row[0],id=row[1];
            check(!row[2].isBlank()&&!row[3].isBlank()&&!row[4].isBlank()&&!row[5].isBlank()&&
                !row[4].equals(row[5]),"wrong literal at "+code+"/"+id);
            var receipt=receipts.get(code);
            if(receipt==null){
                receipt=signed(index.resolveSibling("逐卷").resolve(code+".txt"),code);
                receipts.put(code,receipt);
            }
            // parse_verdict restores the original spacing on either side of a
            // reviewed fragment. The receipt alone does not include these joins.
            String before=row[4],approved=receipt.get(id);
            String prefix=before.substring(0,before.length()-before.stripLeading().length());
            String suffix=before.substring(before.stripTrailing().length());
            check(approved!=null&&row[5].equals(prefix+approved+suffix),"not in approved packet "+code+"/"+id);
            check(slots(row[4]).equals(slots(row[5])),"changed placeholder or quantity "+code+"/"+id);
            changes.computeIfAbsent(row[2],k->new ArrayList<>()).add(
                new Change(Integer.parseInt(id),row[3],row[4].translateEscapes(),row[5].translateEscapes()));
        }
        changes.replaceAll((key,rows)->List.copyOf(rows));
    }
    /** Inspect without consuming a revision. Supply bare Java class names. */
    List<Change> entries(String owner){
        check(owners.isEmpty()||owners.contains(owner),"outside audit scope: "+owner);
        return changes.getOrDefault(owner,List.of());
    }
    /** Historical tables are kept under design/claude/36, relative to the same source tree. */
    List<String> chapter(String title){
        check(!title.isBlank()&&!title.contains("/")&&!title.contains("\\"),"expected a manuscript title");
        try{return Files.readAllLines(source.resolveSibling("36").resolve(title+".md"));}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    /** The old numbered manuscript is independent of the generated concordance.
     * Callers needing a later timing or formatting correction apply it before text(). */
    String original(String owner,String key){
        check(owners.isEmpty()||owners.contains(owner),"outside audit scope: "+owner);
        if(originals==null){
            var rows=new HashMap<String,String>();
            try{
                var ids=new HashSet<String>();
                for(String line:Files.readAllLines(source)){
                    String[] fields=plain(line).split("\\t",-1);
                    check(fields.length==7&&ids.add(fields[0]),"bad or duplicate manuscript row "+fields[0]);
                    if(owners.isEmpty()||owners.contains(fields[1]))rows.put(fields[1]+"/"+fields[0],fields[6]);
                }
            }catch(IOException e){throw new UncheckedIOException(e);}
            originals=Map.copyOf(rows);
        }
        String value=originals.get(owner+"/"+key);
        check(value!=null&&!value.isBlank(),"no original for "+owner+"/"+key);
        return value;
    }
    String approved(String owner,String key){return text(owner,original(owner,key));}
    String text(String owner,String original){return text(owner,"string",original);}
    String text(String owner,String tag,String original){
        Change found=null;
        for(Change row:entries(owner))if(row.tag.equals(tag)&&row.original.equals(original)){
            check(found==null,"ambiguous "+owner+"/"+tag+": use a numbered slot");
            found=row;
        }
        if(found==null)return original;
        used.add(found.id);
        return found.text;
    }
    /** Repeated words may have different meanings at two numbered locations. */
    String slot(int id,String owner,String tag,String original){
        for(Change row:entries(owner))if(row.id==id){
            check(row.tag.equals(tag)&&row.original.equals(original),"wrong preceding text at "+owner+"/"+id);
            used.add(id);
            return row.text;
        }
        check(!ids.contains(id),"wrong owner for "+owner+"/"+id);
        return original;
    }
    void complete(String owner){
        for(Change row:entries(owner))
            check(used.contains(row.id),"unmatched "+owner+" revision "+row.id);
    }
}
