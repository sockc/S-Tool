package com.sockc.unicomhook;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;

/** Only exact, tagged OUTPUT rules belonging to this feature may be changed. */
final class FirewallPolicy {
    static final String TAG="S_TOOL_APP_BLOCK_V1";
    static final String[] FAMILIES={"iptables","ip6tables"};
    private static final Pattern OWN=Pattern.compile(
            "^-A OUTPUT -m owner --uid-owner ([0-9]+)(?:-([0-9]+))? -m comment --comment (?:\""+TAG+"\"|"+TAG+") -j REJECT(?: --reject-with (?:icmp-port-unreachable|icmp6-port-unreachable|icmp6-adm-prohibited))?$");
    interface Backend { String run(String family,String args) throws Exception; }
    static boolean safeUid(int uid){int appId=uid%100000;return uid>=10000&&appId>=10000&&appId<=19999;}
    static boolean eligible(int uid,boolean system,boolean own,String pkg,String[] packages){
        return safeUid(uid)&&!system&&!own&&pkg!=null&&packages!=null&&packages.length==1&&pkg.equals(packages[0]);
    }
    static String rule(int uid){
        if(!safeUid(uid))throw new IllegalArgumentException("unsafe UID");
        return "-m owner --uid-owner "+uid+" -m comment --comment "+TAG+" -j REJECT";
    }
    static final class Family {
        final Map<Integer,Integer> counts=new TreeMap<>();
        final Set<Integer> top=new HashSet<>();
        final Map<Integer,List<String>> specs=new TreeMap<>();
        final List<String> ordered=new ArrayList<>();
        final List<Integer> owners=new ArrayList<>();
        String policy;
        int count(int uid){return counts.getOrDefault(uid,0);}
    }
    static Family parse(String listing) throws IOException {
        if(listing==null)throw new IOException("no rules");
        Family f=new Family();boolean policy=false,other=false;
        for(String raw:listing.split("\\r?\\n")){
            String s=raw.trim().replaceAll("[ \\t]+"," ");if(s.isEmpty())continue;
            if(s.matches("-P OUTPUT (ACCEPT|DROP)")){if(policy)throw new IOException("duplicate OUTPUT policy");policy=true;f.policy=s;continue;}
            if(!s.startsWith("-A OUTPUT "))throw new IOException("unexpected OUTPUT listing");
            Matcher m=OWN.matcher(s);
            if(m.matches()){
                int uid;
                try{uid=Integer.parseInt(m.group(1));if(m.group(2)!=null&&Integer.parseInt(m.group(2))!=uid)throw new IOException("UID range");}
                catch(NumberFormatException e){throw new IOException("invalid UID",e);}
                if(!safeUid(uid))throw new IOException("unsafe managed UID");
                f.ordered.add(s);f.owners.add(uid);
                f.counts.put(uid,f.count(uid)+1);if(!other)f.top.add(uid);
                // Only fully validated OWN tokens enter shell commands.
                f.specs.computeIfAbsent(uid,k->new ArrayList<>()).add(s.substring("-A OUTPUT ".length()));
            }else{
                if(s.contains(TAG))throw new IOException("unrecognized managed rule; manual inspection required");
                f.ordered.add(s);f.owners.add(-1);
                other=true;
            }
        }
        if(!policy)throw new IOException("OUTPUT policy missing");
        return f;
    }
    static final class Snapshot {
        final Family v4,v6;
        Snapshot(Family a,Family b){v4=a;v6=b;}
        boolean any(int uid){return v4.count(uid)>0||v6.count(uid)>0;}
        boolean blocked(int uid){return v4.count(uid)>0&&v6.count(uid)>0&&v4.top.contains(uid)&&v6.top.contains(uid);}
        Set<Integer> uids(){Set<Integer> s=new TreeSet<>(v4.counts.keySet());s.addAll(v6.counts.keySet());return s;}
    }
    static Family read(Backend b,String family)throws Exception{return parse(b.run(family,"-S OUTPUT"));}
    static final class Diagnosis {
        final Family v4,v6;
        final Exception error4,error6;
        Diagnosis(Family v4,Family v6,Exception error4,Exception error6){
            this.v4=v4;this.v6=v6;this.error4=error4;this.error6=error6;
        }
        boolean complete(){return v4!=null&&v6!=null;}
        Snapshot requireComplete()throws IOException{
            if(complete())return new Snapshot(v4,v6);
            IOException error=new InspectionFailure(this);
            if(error4!=null)error.addSuppressed(error4);
            if(error6!=null)error.addSuppressed(error6);
            throw error;
        }
        String summary(){return "IPv4："+(v4!=null?"已核验":describe(error4))+"；IPv6："+(v6!=null?"已核验":describe(error6));}
    }
    static final class InspectionFailure extends IOException {
        final Diagnosis diagnosis;
        InspectionFailure(Diagnosis d){super("防火墙核验未完成："+d.summary());diagnosis=d;}
    }
    private static String describe(Exception e){
        if(e==null)return "未知";
        String m=e.getMessage();
        if(m==null||m.isEmpty())m=e.getClass().getSimpleName();
        return m.substring(0,Math.min(m.length(),300));
    }
    static Diagnosis diagnose(Backend b){
        Family v4=null,v6=null;Exception error4=null,error6=null;
        try{v4=read(b,FAMILIES[0]);}catch(Exception e){error4=e;}
        try{v6=read(b,FAMILIES[1]);}catch(Exception e){error6=e;}
        return new Diagnosis(v4,v6,error4,error6);
    }
    static Snapshot read(Backend b)throws Exception{return diagnose(b).requireComplete();}
    private static void changeFamily(Backend b,String family,int uid,Family current,int target)throws Exception{
        int count=current.count(uid);
        if(count>64||target>64)throw new IOException("too many managed duplicates");
        for(int i=count;i>target;i--)b.run(family,"-D OUTPUT "+current.specs.get(uid).get(i-1));
        for(int i=count;i<target;i++)b.run(family,"-I OUTPUT 1 "+rule(uid));
    }
    private static List<String> withoutUid(Family f,int uid){
        List<String> result=new ArrayList<>();
        for(int i=0;i<f.ordered.size();i++)if(f.owners.get(i)!=uid)result.add(f.ordered.get(i));
        return result;
    }
    private static boolean restoreFamily(Backend b,String family,int uid,Family old)throws Exception{
        Family now=read(b,family);
        if(Objects.equals(now.policy,old.policy)&&now.ordered.equals(old.ordered))return true;
        // Never replay another tool's rules. If the surrounding chain changed,
        // do not guess positions; remove a newly introduced block if possible.
        if(!Objects.equals(now.policy,old.policy)||!withoutUid(now,uid).equals(withoutUid(old,uid))){
            if(old.count(uid)==0)changeFamily(b,family,uid,now,0);
            return false;
        }
        if(old.count(uid)>64||now.count(uid)>64)return false;
        changeFamily(b,family,uid,now,0);
        Family cleared=read(b,family);
        if(!Objects.equals(cleared.policy,old.policy)||!cleared.ordered.equals(withoutUid(old,uid)))return false;
        for(int i=0;i<old.ordered.size();i++)if(old.owners.get(i)==uid){
            // Only previously validated owned rule specifications are inserted.
            b.run(family,"-I OUTPUT "+(i+1)+" "+old.ordered.get(i).substring("-A OUTPUT ".length()));
        }
        Family verified=read(b,family);
        return Objects.equals(verified.policy,old.policy)&&verified.ordered.equals(old.ordered);
    }
    static Snapshot change(Backend b,int uid,boolean block)throws Exception{
        if(!safeUid(uid))throw new IllegalArgumentException("unsafe UID");
        Snapshot before=read(b);
        if(block&&before.blocked(uid)&&before.v4.count(uid)==1&&before.v6.count(uid)==1)return before;
        if(!block&&!before.any(uid))return before;
        if(!block){
            List<Exception> failures=new ArrayList<>();
            for(int i=0;i<FAMILIES.length;i++)try{
                changeFamily(b,FAMILIES[i],uid,i==0?before.v4:before.v6,0);
            }catch(Exception e){failures.add(new IOException((i==0?"IPv4":"IPv6")+"："+describe(e),e));}
            Diagnosis after=diagnose(b);
            if(failures.isEmpty()&&after.complete()&&!after.requireComplete().any(uid))return after.requireComplete();
            List<String> messages=new ArrayList<>();
            for(Exception e:failures)messages.add(describe(e));
            IOException error=new IOException("恢复联网未完成；已移除规则不会重新添加："+after.summary()+"；"+String.join("；",messages));
            for(Exception e:failures)error.addSuppressed(e);
            throw error;
        }
        try{
            // Reinsert existing entries so our rules precede other OUTPUT rules.
            for(int i=0;i<FAMILIES.length;i++){
                Family f=i==0?before.v4:before.v6;
                changeFamily(b,FAMILIES[i],uid,f,0);
                b.run(FAMILIES[i],"-I OUTPUT 1 "+rule(uid));
            }
            Snapshot after=read(b);
            if(!after.blocked(uid)||after.v4.count(uid)!=1||after.v6.count(uid)!=1)
                throw new IOException("verification failed");
            return after;
        }catch(Exception error){
            boolean rollback=true;
            IOException failure=new IOException("断网失败；请重新核验规则",error);
            for(int i=0;i<FAMILIES.length;i++)try{
                if(!restoreFamily(b,FAMILIES[i],uid,i==0?before.v4:before.v6))rollback=false;
            }catch(Exception e){rollback=false;failure.addSuppressed(e);}
            IOException result=new IOException(rollback?"断网失败；原规则及顺序已核验恢复":"断网失败；回滚未完整核验，请使用全部恢复",failure);
            throw result;
        }
    }
    static void clear(Backend b)throws Exception{
        List<String> failures=new ArrayList<>();
        List<Exception> causes=new ArrayList<>();
        for(int i=0;i<FAMILIES.length;i++){
            String family=FAMILIES[i],label=i==0?"IPv4":"IPv6";
            try{
                Family f=read(b,family);
                for(int uid:f.counts.keySet())try{
                    changeFamily(b,family,uid,f,0);
                }catch(Exception e){
                    failures.add(label+" UID "+uid+"："+describe(e));causes.add(e);
                }
                if(!read(b,family).counts.isEmpty())throw new IOException("仍有 S-Tool 规则残留");
            }catch(Exception e){failures.add(label+"："+describe(e));causes.add(e);}
        }
        if(!failures.isEmpty()){
            IOException error=new IOException("恢复未完成："+String.join("；",failures));
            for(Exception e:causes)error.addSuppressed(e);
            throw error;
        }
    }
}
