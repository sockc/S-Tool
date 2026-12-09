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
        int count(int uid){return counts.getOrDefault(uid,0);}
    }
    static Family parse(String listing) throws IOException {
        if(listing==null)throw new IOException("no rules");
        Family f=new Family();boolean policy=false,other=false;
        for(String raw:listing.split("\\r?\\n")){
            String s=raw.trim();if(s.isEmpty())continue;
            if(s.startsWith("-P OUTPUT ")){policy=true;continue;}
            if(!s.startsWith("-A OUTPUT "))throw new IOException("unexpected OUTPUT listing");
            Matcher m=OWN.matcher(s);
            if(m.matches()){
                int uid;
                try{uid=Integer.parseInt(m.group(1));if(m.group(2)!=null&&Integer.parseInt(m.group(2))!=uid)throw new IOException("UID range");}
                catch(NumberFormatException e){throw new IOException("invalid UID",e);}
                if(!safeUid(uid))throw new IOException("unsafe managed UID");
                f.counts.put(uid,f.count(uid)+1);if(!other)f.top.add(uid);
            }else{
                if(s.contains(TAG))throw new IOException("unrecognized managed rule; manual inspection required");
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
    static Snapshot read(Backend b)throws Exception{return new Snapshot(read(b,FAMILIES[0]),read(b,FAMILIES[1]));}
    private static void changeFamily(Backend b,String family,int uid,int current,int target)throws Exception{
        if(current>64||target>64)throw new IOException("too many managed duplicates");
        for(int i=current;i>target;i--)b.run(family,"-D OUTPUT "+rule(uid));
        for(int i=current;i<target;i++)b.run(family,"-I OUTPUT 1 "+rule(uid));
    }
    static Snapshot change(Backend b,int uid,boolean block)throws Exception{
        if(!safeUid(uid))throw new IllegalArgumentException("unsafe UID");
        Snapshot before=read(b);
        if(block&&before.blocked(uid)&&before.v4.count(uid)==1&&before.v6.count(uid)==1)return before;
        if(!block&&!before.any(uid))return before;
        try{
            // Reinsert existing entries so our rules precede other OUTPUT rules.
            for(int i=0;i<FAMILIES.length;i++){
                Family f=i==0?before.v4:before.v6;
                changeFamily(b,FAMILIES[i],uid,f.count(uid),0);
                if(block)changeFamily(b,FAMILIES[i],uid,0,1);
            }
            Snapshot after=read(b);
            if(block?(!after.blocked(uid)||after.v4.count(uid)!=1||after.v6.count(uid)!=1):after.any(uid))
                throw new IOException("verification failed");
            return after;
        }catch(Exception error){
            // Failed enable must not leave a newly blocked address family. Restore
            // the previous managed rule counts only, never the surrounding firewall.
            boolean rollback=true;
            for(int i=0;i<FAMILIES.length;i++)try{
                Family now=read(b,FAMILIES[i]),old=i==0?before.v4:before.v6;
                changeFamily(b,FAMILIES[i],uid,now.count(uid),old.count(uid));
                if(read(b,FAMILIES[i]).count(uid)!=old.count(uid))rollback=false;
            }catch(Exception e){rollback=false;}
            throw new IOException(rollback?"operation failed; managed rule counts restored":"operation failed; partial rules possible; use recovery",error);
        }
    }
    static void clear(Backend b)throws Exception{
        Exception failure=null;
        // Each family is recovered independently even if the other is unavailable.
        for(String family:FAMILIES)try{
            Family f=read(b,family);
            for(int uid:f.counts.keySet())changeFamily(b,family,uid,f.count(uid),0);
            if(!read(b,family).counts.isEmpty())throw new IOException("managed rules remain");
        }catch(Exception e){failure=e;}
        if(failure!=null)throw new IOException("recovery incomplete; check both address families",failure);
    }
}
