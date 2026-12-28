import java.io.IOException;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import static org.objectweb.asm.Opcodes.*;

/** Read-only symbol check for the reobfuscated jar. Run with the target Forge client
 * first, then its matching SRG, universal and FML libraries on the classpath.
 * Does not launch the game or initialize any Minecraft class. */
public final class CheckRuntime {
    record Target(String owner,String key) {}
    static final Set<Target> referenced=new HashSet<>();
    static final Map<String,Symbols> cache=new HashMap<>();
    static final class Symbols extends ClassVisitor {
        final Set<String> own=new HashSet<>();
        final List<String> bases=new ArrayList<>();
        Symbols(){super(ASM9);}
        @Override public void visit(int version,int access,String name,String signature,String base,String[] interfaces){
            if(base!=null)bases.add(base);
            bases.addAll(Arrays.asList(interfaces));
        }
        @Override public FieldVisitor visitField(int flags,String name,String desc,String sig,Object value){
            own.add(name+":"+desc);return null;
        }
        @Override public MethodVisitor visitMethod(int flags,String name,String desc,String sig,String[] thrown){
            own.add(name+desc);return null;
        }
    }
    static Symbols load(String name){
        var symbols=new Symbols();
        try(var in=ClassLoader.getSystemResourceAsStream(name+".class")){
            if(in!=null)new ClassReader(in).accept(symbols,ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
        }catch(IOException ex){throw new IllegalStateException(name,ex);}
        return symbols;
    }
    static boolean resolve(String owner,String key,Set<String> seen){
        if(!seen.add(owner))return false;
        Symbols cls=cache.computeIfAbsent(owner,CheckRuntime::load);
        if(cls.own.contains(key))return true;
        if(key.startsWith("<init>("))return false;
        for(var base:cls.bases)if(resolve(base,key,seen))return true;
        return false;
    }
    static void note(String owner,String key){
        if(owner.startsWith("net/minecraft/")||owner.startsWith("net/minecraftforge/")||
                owner.startsWith("com/mojang/blaze3d/")||owner.startsWith("cn/blockcrown/"))
            referenced.add(new Target(owner,key));
    }
    public static void main(String[] args)throws Exception{
        var scanner=new ClassVisitor(ASM9){
            @Override public MethodVisitor visitMethod(int flags,String name,String desc,String sig,String[] thrown){
                return new MethodVisitor(ASM9){
                    @Override public void visitFieldInsn(int op,String cls,String name,String desc){note(cls,name+":"+desc);}
                    @Override public void visitMethodInsn(int op,String cls,String name,String desc,boolean itf){note(cls,name+desc);}
                    @Override public void visitInvokeDynamicInsn(String name,String desc,Handle impl,Object... arguments){
                        for(Object a:arguments)if(a instanceof Handle h)
                            note(h.getOwner(),h.getName()+(h.getTag()<=H_PUTSTATIC?":":"")+h.getDesc());
                    }
                };
            }
        };
        try(var mod=new JarFile(args[0])){
            for(var entry:Collections.list(mod.entries()))if(entry.getName().endsWith(".class")){
                try(var stream=mod.getInputStream(entry)){new ClassReader(stream).accept(scanner,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);}
            }
        }
        var errors=new TreeSet<String>();
        for(var ref:referenced)if(!resolve(ref.owner,ref.key,new HashSet<>()))errors.add(ref.toString());
        System.out.printf("Unique references %d, visited types %d, unresolved %d%n",referenced.size(),cache.size(),errors.size());
        if(!errors.isEmpty()){
            errors.forEach(System.err::println);
            throw new IllegalStateException("Missing runtime symbols");
        }
    }
}
