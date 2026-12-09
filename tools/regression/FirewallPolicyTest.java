package com.sockc.unicomhook;

import java.io.IOException;
import java.util.*;

public final class FirewallPolicyTest {
    static int checks;
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);checks++;}
    static void fails(Throwing t,String msg)throws Exception{boolean failed=false;try{t.run();}catch(Exception e){failed=true;}check(failed,msg);}
    interface Throwing {void run()throws Exception;}
    static final String FOREIGN="-A OUTPUT -j existing_proxy";
    static final int UID=10341, OTHER=10425;
    static final class Fake implements FirewallPolicy.Backend {
        final Map<String,List<String>> rules=new HashMap<>();
        boolean fail6Insert,fail6Read,fail4Delete;
        int writes;
        Fake(){for(String f:FirewallPolicy.FAMILIES)rules.put(f,new ArrayList<>(Arrays.asList(FOREIGN)));}
        public String run(String family,String args)throws Exception{
            List<String> r=rules.get(family);boolean v6=family.equals("ip6tables");
            if(args.equals("-S OUTPUT")){
                if(v6&&fail6Read)throw new IOException("unsupported");
                return "-P OUTPUT ACCEPT\n"+String.join("\n",r);
            }
            writes++;
            if(args.startsWith("-I OUTPUT 1 ")){
                if(v6&&fail6Insert)throw new IOException("no owner support");
                r.add(0,"-A OUTPUT "+args.substring("-I OUTPUT 1 ".length()));return "";
            }
            if(args.startsWith("-D OUTPUT ")){
                if(!v6&&fail4Delete)throw new IOException("delete failed");
                if(!r.remove("-A OUTPUT "+args.substring("-D OUTPUT ".length())))throw new IOException("missing");
                return "";
            }
            throw new AssertionError("unexpected "+args);
        }
    }
    public static void main(String[] args)throws Exception{
        check(FirewallPolicy.safeUid(10000),"first application uid");
        check(FirewallPolicy.safeUid(110341),"secondary user application uid");
        check(!FirewallPolicy.safeUid(0)&&!FirewallPolicy.safeUid(1000)&&!FirewallPolicy.safeUid(99001),"root system isolated uid");
        check(FirewallPolicy.eligible(UID,false,false,"a",new String[]{"a"}),"unique app");
        check(!FirewallPolicy.eligible(UID,true,false,"a",new String[]{"a"}),"system app");
        check(!FirewallPolicy.eligible(UID,false,true,"a",new String[]{"a"}),"module protected");
        check(!FirewallPolicy.eligible(UID,false,false,"a",new String[]{"a","b"}),"shared uid");
        check(!FirewallPolicy.eligible(UID,false,false,"a",new String[]{"b"}),"wrong package");
        check(!FirewallPolicy.eligible(UID,false,false,"a",null),"unverified uid");
        fails(()->FirewallPolicy.rule(1000),"reject unsafe uid");
        String rule=FirewallPolicy.rule(UID);
        FirewallPolicy.Family parsed=FirewallPolicy.parse("-P OUTPUT ACCEPT\n-A OUTPUT "+rule.replace(FirewallPolicy.TAG,"\""+FirewallPolicy.TAG+"\"")+" --reject-with icmp-port-unreachable\n"+FOREIGN);
        check(parsed.count(UID)==1&&parsed.top.contains(UID),"quoted rule");
        parsed=FirewallPolicy.parse("-P OUTPUT ACCEPT\n"+FOREIGN+"\n-A OUTPUT "+rule+" --reject-with icmp6-port-unreachable");
        check(parsed.count(UID)==1&&!parsed.top.contains(UID),"reordered rule");
        fails(()->FirewallPolicy.parse("-P OUTPUT ACCEPT\n-A OUTPUT -m comment --comment "+FirewallPolicy.TAG+" -j ACCEPT"),"unknown tagged rule");
        fails(()->FirewallPolicy.parse("-A OUTPUT "+rule),"missing policy");
        fails(()->FirewallPolicy.parse("-P OUTPUT ACCEPT\n-A OUTPUT "+rule.replace("--uid-owner "+UID,"--uid-owner "+UID+"-"+OTHER)),"uid range");
        Fake b=new Fake();
        check(!FirewallPolicy.read(b).any(UID),"initial");
        check(FirewallPolicy.change(b,UID,true).blocked(UID),"dual stack block");
        int n=b.writes;
        check(FirewallPolicy.change(b,UID,true).blocked(UID)&&b.writes==n,"idempotent");
        check(FirewallPolicy.change(b,OTHER,true).blocked(UID),"preserve other block");
        check(!FirewallPolicy.change(b,UID,false).any(UID)&&FirewallPolicy.read(b).blocked(OTHER),"single unblock");
        FirewallPolicy.clear(b);
        check(FirewallPolicy.read(b).uids().isEmpty(),"clear");
        check(b.rules.get("iptables").equals(Arrays.asList(FOREIGN))&&b.rules.get("ip6tables").equals(Arrays.asList(FOREIGN)),"preserve foreign rules");
        Fake f=new Fake();f.fail6Insert=true;
        fails(()->FirewallPolicy.change(f,UID,true),"ipv6 insert failure");
        check(!FirewallPolicy.read(f).any(UID),"rollback first family");
        Fake unsupported=new Fake();unsupported.fail6Read=true;
        fails(()->FirewallPolicy.change(unsupported,UID,true),"missing ipv6");
        check(unsupported.writes==0,"preflight before writes");
        Fake reorder=new Fake();reorder.rules.get("iptables").add("-A OUTPUT "+rule);reorder.rules.get("ip6tables").add("-A OUTPUT "+rule);
        check(!FirewallPolicy.read(reorder).blocked(UID),"not falsely report block");
        check(FirewallPolicy.change(reorder,UID,true).blocked(UID),"restore top priority");
        reorder.rules.get("iptables").add(0,"-A OUTPUT "+rule);
        check(FirewallPolicy.change(reorder,UID,true).v4.count(UID)==1,"deduplicate");
        reorder.fail6Read=true;
        fails(()->FirewallPolicy.clear(reorder),"partial recovery reported");
        check(reorder.rules.get("iptables").equals(Arrays.asList(FOREIGN)),"recover reachable family independently");
        System.out.println("PASS "+checks+" firewall policy cases");
    }
}
