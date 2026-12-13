package com.sockc.unicomhook;
import java.util.*;

public final class FreezePolicyTest {
    private static int count;
    private static final String P="com.eg.android.AlipayGphone";
    private static final String ROW="    User 0: ceDataInode=32496 installed=true hidden=false suspended=false stopped=true enabled=1";
    private static void check(boolean ok){if(!ok)throw new AssertionError("freeze case "+(count+1));count++;}
    private static void reject(Runnable r){try{r.run();throw new AssertionError("expected rejection");}catch(IllegalArgumentException e){count++;}}
    private static boolean eligible(int uid,int user,boolean system,boolean own,boolean launch,boolean role,String[] pkgs){
        return FreezePolicy.eligible(P,uid,user,system,own,launch,role,pkgs);
    }
    public static void main(String[] args){
        String[] single={P};
        check(eligible(10234,0,false,false,true,false,single));
        check(eligible(1010234,10,false,false,true,false,single));
        check(!eligible(1010234,0,false,false,true,false,single));
        check(!eligible(1000,0,false,false,true,false,single));
        check(!eligible(10234,0,true,false,true,false,single));
        check(!eligible(10234,0,false,true,true,false,single));
        check(!eligible(10234,0,false,false,false,false,single));
        check(!eligible(10234,0,false,false,true,true,single));
        check(!eligible(10234,0,false,false,true,false,new String[]{P,"com.example.other"}));
        check(!eligible(10234,0,false,false,true,false,null));
        check(FreezePolicy.stopCommand(P,0).equals("/system/bin/am force-stop --user 0 "+P));
        check(FreezePolicy.stopCommand(P,10).contains("--user 10 "));
        reject(()->FreezePolicy.stopCommand("com.example;id",0));
        reject(()->FreezePolicy.stopCommand("com.sockc.unicomhook",0));
        reject(()->FreezePolicy.stopCommand(P,-1));
        reject(()->FreezePolicy.inspectCommand("com.example | id",0));
        check(FreezePolicy.parse(ROW,0)==FreezePolicy.State.STOPPED);
        check(FreezePolicy.parse(ROW.replace("stopped=true","stopped=false"),0)==FreezePolicy.State.NOT_STOPPED);
        check(FreezePolicy.parse(ROW.replace("suspended=false","suspended=true"),0)==FreezePolicy.State.SUSPENDED);
        check(FreezePolicy.parse(ROW.replace("installed=true","installed=false"),0)==FreezePolicy.State.UNAVAILABLE);
        check(FreezePolicy.parse(ROW.replace("hidden=false","hidden=true"),0)==FreezePolicy.State.UNAVAILABLE);
        check(FreezePolicy.parse(ROW.replace("enabled=1","enabled=3"),0)==FreezePolicy.State.UNAVAILABLE);
        check(FreezePolicy.parse(ROW.replace("enabled=1","enabled=0"),0)==FreezePolicy.State.STOPPED);
        check(FreezePolicy.parse(ROW,10)==FreezePolicy.State.UNKNOWN);
        check(FreezePolicy.parse(ROW+"\n"+ROW,0)==FreezePolicy.State.UNKNOWN);
        check(FreezePolicy.parse(ROW+"\n    User 0:\n    User 10: unrelated",0)==FreezePolicy.State.STOPPED);
        check(FreezePolicy.parse(ROW.replace("stopped=true",""),0)==FreezePolicy.State.UNKNOWN);
        check(FreezePolicy.parse(ROW+" stopped=false",0)==FreezePolicy.State.UNKNOWN);
        check(FreezePolicy.parse(null,0)==FreezePolicy.State.UNKNOWN);
        check(FreezePolicy.parse("error: package missing",0)==FreezePolicy.State.UNKNOWN);
        for(FreezePolicy.State state:FreezePolicy.State.values())
            check(FreezePolicy.canStop(state)==(state==FreezePolicy.State.NOT_STOPPED));
        System.out.println("PASS "+count+" freeze target, command and package state cases");
    }
}
